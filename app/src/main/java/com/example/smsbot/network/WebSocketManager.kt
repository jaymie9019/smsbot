package com.example.smsbot.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.example.smsbot.data.*
import com.example.smsbot.manager.DeviceInfoManager
import com.example.smsbot.manager.SettingsManager
import com.example.smsbot.manager.SIMCardManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * WebSocket 连接管理器
 * 负责与后端服务的 WebSocket 通信
 * 支持锁屏状态感知和电量感知的连接保活策略
 */
class WebSocketManager(
    private val context: Context,
    private val settingsManager: SettingsManager
) {

    companion object {
        private const val TAG = "WebSocketManager"
        private const val HEARTBEAT_INTERVAL_POWER_SUFFICIENT = 20_000L // 电量充足时20秒心跳间隔
        private const val HEARTBEAT_INTERVAL_NORMAL = 30_000L // 正常30秒心跳间隔
        private const val HEARTBEAT_INTERVAL_SCREEN_OFF = 45_000L // 锁屏时45秒心跳间隔
        private const val INITIAL_RECONNECT_INTERVAL = 1_000L // 初始重连间隔1秒
        private const val MAX_RECONNECT_INTERVAL = 60_000L // 最大重连间隔60秒
        private const val SHORT_TERM_MAX_ATTEMPTS_POWER_SUFFICIENT = 15 // 电量充足时15次重连
        private const val SHORT_TERM_MAX_ATTEMPTS_NORMAL = 10 // 正常10次重连
        private const val LONG_TERM_RECONNECT_INTERVAL_POWER_SUFFICIENT = 180_000L // 电量充足时3分钟长期重连间隔
        private const val LONG_TERM_RECONNECT_INTERVAL_NORMAL = 300_000L // 正常5分钟长期重连间隔
        private const val POWER_SUFFICIENT_THRESHOLD = 50 // 电量充足阈值
        private const val WATCHDOG_TIMEOUT = 180_000L // 3分钟看门狗超时
    }

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 设备信息管理器
    private val deviceInfoManager = DeviceInfoManager(context, settingsManager)
    private val simCardManager = SIMCardManager(context)

    private var client: OkHttpClient? = null
    private var webSocket: WebSocket? = null
    private var serverUrl: String = "ws://localhost:3000/ws"

    // 连接状态管理
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    // 僵尸连接看门狗
    @Volatile private var lastMsgAt: Long = System.currentTimeMillis()
    private var watchdogJob: Job? = null

    // 重连管理
    private var shortTermReconnectAttempts = 0
    private var lastDisconnectTime = 0L
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var longTermReconnectJob: Job? = null

    // 事件监听器列表
    private val messageListeners = mutableListOf<(WebSocketMessage) -> Unit>()
    private var deviceId: String? = null

    // 电量和充电状态监控
    private var batteryLevel = 100
    private var isCharging = false
    
    // 网络状态监听
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var isInForeground = true
    private var lastNetworkType: String? = null
    private var connectionQuality = ConnectionQuality.GOOD
    private var lastScreenState = ScreenState.ON
    
    enum class ConnectionQuality {
        POOR, FAIR, GOOD, EXCELLENT
    }
    
    enum class ScreenState {
        ON, OFF, LOCKED
    }

    /**
     * 连接状态枚举
     */
    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        RECONNECTING,
        FAILED
    }

    /**
     * 更新电池状态
     * 根据电量充足情况动态调整连接策略
     */
    fun updateBatteryStatus(level: Int, charging: Boolean) {
        val oldPowerSufficient = isPowerSufficient()
        batteryLevel = level
        isCharging = charging
        val newPowerSufficient = isPowerSufficient()

        if (oldPowerSufficient != newPowerSufficient) {
            Log.i(TAG, "电源状态变化: ${if (newPowerSufficient) "充足" else "不足"} (电量: $level%, 充电: $charging)")

            // 如果正在运行心跳，重启以应用新间隔
            if (_connectionState.value == ConnectionState.CONNECTED) {
                startHeartbeat()
            }
        } else {
            Log.d(TAG, "电池状态更新: $level%, 充电: $charging")
        }
    }

    /**
     * 判断电量是否充足
     */
    private fun isPowerSufficient(): Boolean {
        return batteryLevel >= POWER_SUFFICIENT_THRESHOLD || isCharging
    }

    /**
     * 获取当前心跳间隔
     * 综合考虑电量状态和屏幕状态
     */
    private fun getCurrentHeartbeatInterval(): Long {
        return when {
            lastScreenState == ScreenState.OFF || lastScreenState == ScreenState.LOCKED -> {
                // 锁屏时使用更长的间隔
                HEARTBEAT_INTERVAL_SCREEN_OFF
            }
            isPowerSufficient() -> {
                HEARTBEAT_INTERVAL_POWER_SUFFICIENT
            }
            else -> {
                HEARTBEAT_INTERVAL_NORMAL
            }
        }
    }

    /**
     * 获取最大重连次数
     */
    private fun getMaxReconnectAttempts(): Int {
        return if (isPowerSufficient()) {
            SHORT_TERM_MAX_ATTEMPTS_POWER_SUFFICIENT
        } else {
            SHORT_TERM_MAX_ATTEMPTS_NORMAL
        }
    }

    /**
     * 获取长期重连间隔
     */
    private fun getLongTermReconnectInterval(): Long {
        return if (isPowerSufficient()) {
            LONG_TERM_RECONNECT_INTERVAL_POWER_SUFFICIENT
        } else {
            LONG_TERM_RECONNECT_INTERVAL_NORMAL
        }
    }

    /**
     * 初始化 WebSocket 管理器
     */
    fun initialize(serverUrl: String, deviceId: String) {
        this.serverUrl = serverUrl
        this.deviceId = deviceId

        client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS) // WebSocket 不设置读取超时
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS) // 使用原生WebSocket PING 进行保活
            .build()

        // 初始化网络监听
        initializeNetworkMonitoring()

        Log.i(TAG, "WebSocket管理器已初始化: $serverUrl")
    }

    /**
     * 连接到服务器
     */
    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTING ||
            _connectionState.value == ConnectionState.CONNECTED) {
            Log.w(TAG, "WebSocket已在连接中或已连接，跳过连接请求")
            return
        }

        if (client == null) {
            Log.e(TAG, "WebSocket管理器未初始化，请先调用initialize()方法")
            _connectionState.value = ConnectionState.FAILED
            return
        }

        _connectionState.value = ConnectionState.CONNECTING
        Log.i(TAG, "正在连接到WebSocket服务器: $serverUrl")

        val request = Request.Builder()
            .url(serverUrl)
            .build()

        webSocket = client!!.newWebSocket(request, createWebSocketListener())
    }

    /**
     * 断开连接
     */
    fun disconnect() {
        Log.i(TAG, "正在断开WebSocket连接")

        // 停止心跳和重连任务
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        longTermReconnectJob?.cancel()
        stopWatchdog()

        // 关闭WebSocket连接
        webSocket?.close(1000, "正常关闭")
        webSocket = null

        _connectionState.value = ConnectionState.DISCONNECTED
        shortTermReconnectAttempts = 0
    }

    /**
     * 发送消息
     */
    fun sendMessage(message: WebSocketMessage): Boolean {
        if (_connectionState.value != ConnectionState.CONNECTED) {
            Log.w(TAG, "WebSocket未连接，无法发送消息: ${message.type}")
            return false
        }

        return try {
            val json = gson.toJson(message)
            Log.d(TAG, "发送JSON消息: $json")
            val success = webSocket?.send(json) ?: false
            Log.d(TAG, "发送消息: ${message.type}, 成功: $success")
            success
        } catch (e: Exception) {
            Log.e(TAG, "发送消息失败: ${e.message}", e)
            false
        }
    }

    /**
     * 添加消息监听器
     */
    fun addMessageListener(listener: (WebSocketMessage) -> Unit) {
        messageListeners.add(listener)
    }

    /**
     * 移除消息监听器
     */
    fun removeMessageListener(listener: (WebSocketMessage) -> Unit) {
        messageListeners.remove(listener)
    }

    /**
     * 设置消息监听器（保持向后兼容）
     */
    @Deprecated("使用 addMessageListener 代替")
    fun setMessageListener(listener: (WebSocketMessage) -> Unit) {
        messageListeners.clear()
        messageListeners.add(listener)
    }

    /**
     * 创建 WebSocket 监听器
     */
    private fun createWebSocketListener() = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            Log.i(TAG, "WebSocket连接已建立")
            _connectionState.value = ConnectionState.CONNECTED

            // 重置重连计数器
            shortTermReconnectAttempts = 0
            longTermReconnectJob?.cancel()

            // 启动心跳与看门狗
            startHeartbeat()
            startWatchdogInternal()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Log.d(TAG, "收到消息: $text")
            lastMsgAt = System.currentTimeMillis()
            try {
                val message = gson.fromJson<WebSocketMessage>(text, object : TypeToken<WebSocketMessage>() {}.type)
                Log.d(TAG, "解析后的消息: type=${message.type}, data=${message.data}")
                Log.d(TAG, "当前有 ${messageListeners.size} 个消息监听器")
                messageListeners.forEachIndexed { index, listener ->
                    try {
                        listener.invoke(message)
                    } catch (e: Exception) {
                        Log.e(TAG, "消息监听器 $index 处理失败: ${e.message}", e)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "解析消息失败: ${e.message}", e)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            Log.i(TAG, "WebSocket正在关闭: code=$code, reason=$reason")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            Log.i(TAG, "WebSocket已关闭: code=$code, reason=$reason")
            _connectionState.value = ConnectionState.DISCONNECTED

            // 停止心跳
            heartbeatJob?.cancel()

            // 如果不是正常关闭，尝试重连
            if (code != 1000) {
                lastDisconnectTime = System.currentTimeMillis()
                scheduleReconnect()
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket连接失败: ${t.message}", t)
            _connectionState.value = ConnectionState.FAILED

            // 停止心跳与看门狗
            heartbeatJob?.cancel()
            stopWatchdog()

            // 记录断线时间并尝试重连
            lastDisconnectTime = System.currentTimeMillis()
            scheduleReconnect()
        }
    }

    /**
     * 启动心跳机制
     * 根据电量状态和屏幕状态动态调整心跳间隔
     */
    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (_connectionState.value == ConnectionState.CONNECTED) {
                val interval = getCurrentHeartbeatInterval()
                delay(interval)

                deviceId?.let { id ->
                    try {
                        // 收集完整的设备信息和SIM卡信息
                        val deviceInfo = deviceInfoManager.getDeviceInfo()
                        val simCards = simCardManager.getAllSIMCards()
                        val networkSimCards = deviceInfoManager.convertSIMCardsToNetworkFormat(simCards)

                        Log.d(TAG, "心跳发送设备信息: 设备名称='${deviceInfo.deviceName}', 制造商=${deviceInfo.manufacturer}, 型号=${deviceInfo.model}")

                        val heartbeat = WebSocketMessage(
                            type = MessageType.HEARTBEAT,
                            data = HeartbeatData(
                                deviceId = id,
                                status = "online",
                                deviceInfo = deviceInfo,
                                simCards = networkSimCards
                            )
                        )

                        if (!sendMessage(heartbeat)) {
                            Log.w(TAG, "心跳发送失败，连接可能已断开")
                            return@launch
                        } else {
                            Log.d(TAG, "心跳发送成功 (${interval}ms间隔, 电量: $batteryLevel%, 充电: $isCharging, 屏幕: $lastScreenState)")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "收集心跳数据失败: ${e.message}", e)
                    }
                }
            }
        }
    }

    /**
     * 启动内部看门狗机制
     * 长时间无消息则强制断开以触发自愈
     */
    private fun startWatchdogInternal() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (_connectionState.value == ConnectionState.CONNECTED) {
                delay(60_000) // 每分钟检查一次
                val idle = System.currentTimeMillis() - lastMsgAt
                if (idle > WATCHDOG_TIMEOUT) {
                    Log.w(TAG, "检测到连接空闲(${idle}ms)，强制取消以触发重连")
                    webSocket?.cancel()
                    break
                }
            }
        }
    }
    
    /**
     * 停止看门狗
     */
    private fun stopWatchdog() {
        watchdogJob?.cancel()
    }

    /**
     * 安排重连
     * 根据电量状态决定重连策略
     */
    private fun scheduleReconnect() {
        // 根据电量状态决定重连策略
        if (shortTermReconnectAttempts < getMaxReconnectAttempts()) {
            scheduleShortTermReconnect()
        } else {
            // 短期重连失败，启动长期重连策略
            scheduleLongTermReconnect()
        }
    }

    /**
     * 短期重连策略（指数退避）
     */
    private fun scheduleShortTermReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            _connectionState.value = ConnectionState.RECONNECTING
            shortTermReconnectAttempts++

            // 指数退避：1s, 2s, 4s, 8s, 16s, 32s, 60s...
            val delay = minOf(
                INITIAL_RECONNECT_INTERVAL * (1L shl (shortTermReconnectAttempts - 1)),
                MAX_RECONNECT_INTERVAL
            )

            Log.i(TAG, "等待 ${delay}ms 后进行第 $shortTermReconnectAttempts 次短期重连 (电量充足: ${isPowerSufficient()}, 电量: $batteryLevel%, 充电: $isCharging)")
            delay(delay)

            if (_connectionState.value == ConnectionState.RECONNECTING) {
                Log.i(TAG, "执行第 $shortTermReconnectAttempts 次短期重连")
                connect()
            }
        }
    }

    /**
     * 长期重连策略（定期尝试）
     * 根据电量状态调整重连间隔
     */
    private fun scheduleLongTermReconnect() {
        val interval = getLongTermReconnectInterval()

        Log.w(TAG, "短期重连失败，启动长期重连策略（每${interval / 1000}秒尝试一次，电量充足: ${isPowerSufficient()}）")
        _connectionState.value = ConnectionState.FAILED

        longTermReconnectJob?.cancel()
        longTermReconnectJob = scope.launch {
            while (true) {
                delay(interval)

                if (_connectionState.value == ConnectionState.FAILED) {
                    Log.i(TAG, "执行长期重连尝试 (电量充足: ${isPowerSufficient()}, 电量: $batteryLevel%, 充电: $isCharging)")
                    _connectionState.value = ConnectionState.RECONNECTING

                    // 重置短期重连计数器，给短期重连策略一个新的机会
                    shortTermReconnectAttempts = 0
                    connect()

                    // 等待连接结果
                    delay(10_000L) // 等待10秒看连接是否成功

                    // 如果连接成功，退出长期重连循环
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        Log.i(TAG, "长期重连成功，退出长期重连循环")
                        break
                    }
                }
            }
        }
    }

    /**
     * 手动重连（重置所有计数器）
     */
    fun manualReconnect() {
        Log.i(TAG, "手动重连，重置所有重连状态")

        // 取消所有重连任务
        reconnectJob?.cancel()
        longTermReconnectJob?.cancel()

        // 重置计数器
        shortTermReconnectAttempts = 0
        lastDisconnectTime = System.currentTimeMillis()

        // 断开当前连接
        webSocket?.close(1000, "手动重连")

        // 立即尝试连接
        _connectionState.value = ConnectionState.CONNECTING
        connect()
    }

    /**
     * 设置应用前后台状态
     */
    fun setForegroundState(isInForeground: Boolean) {
        if (this.isInForeground != isInForeground) {
            this.isInForeground = isInForeground
            Log.i(TAG, "应用状态变化: ${if (isInForeground) "前台" else "后台"}")
            
            // 后台时适当延长心跳间隔，前台时恢复正常
            if (_connectionState.value == ConnectionState.CONNECTED) {
                startHeartbeat()
            }
        }
    }
    
    /**
     * 设置屏幕状态
     * 这是解决锁屏断连的核心方法
     */
    fun setScreenState(screenState: ScreenState) {
        if (this.lastScreenState != screenState) {
            val previousState = this.lastScreenState
            this.lastScreenState = screenState
            
            Log.i(TAG, "屏幕状态变化: $previousState -> $screenState")
            
            when (screenState) {
                ScreenState.OFF, ScreenState.LOCKED -> {
                    // 锁屏时采用更保守的策略
                    Log.i(TAG, "锁屏检测，切换到保守模式")
                    // 立即发送一次心跳确保连接状态
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        sendImmediateHeartbeat()
                        // 重启心跳以应用新的间隔
                        startHeartbeat()
                    }
                }
                ScreenState.ON -> {
                    // 解锁时恢复正常模式
                    Log.i(TAG, "解锁检测，恢复正常模式")
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        startHeartbeat()
                    } else if (_connectionState.value == ConnectionState.FAILED) {
                        // 解锁后尝试重连
                        Log.i(TAG, "解锁后检测到连接失败，尝试重连")
                        manualReconnect()
                    }
                }
            }
        }
    }
    
    /**
     * 发送立即心跳
     */
    private fun sendImmediateHeartbeat() {
        deviceId?.let { id ->
            scope.launch {
                try {
                    val deviceInfo = deviceInfoManager.getDeviceInfo()
                    val simCards = simCardManager.getAllSIMCards()
                    val networkSimCards = deviceInfoManager.convertSIMCardsToNetworkFormat(simCards)
                    
                    val heartbeat = WebSocketMessage(
                        type = MessageType.HEARTBEAT,
                        data = HeartbeatData(
                            deviceId = id,
                            status = "online",
                            deviceInfo = deviceInfo,
                            simCards = networkSimCards
                        )
                    )
                    
                    if (sendMessage(heartbeat)) {
                        Log.d(TAG, "立即心跳发送成功")
                    } else {
                        Log.w(TAG, "立即心跳发送失败")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "发送立即心跳失败: ${e.message}", e)
                }
            }
        }
    }
    
    /**
     * 初始化网络监听
     */
    private fun initializeNetworkMonitoring() {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.i(TAG, "网络连接可用: $network")
                handleNetworkChange()
            }
            
            override fun onLost(network: Network) {
                Log.w(TAG, "网络连接丢失: $network")
                handleNetworkLoss()
            }
            
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                Log.d(TAG, "网络能力变化: $network")
                updateConnectionQuality(networkCapabilities)
                handleNetworkChange()
            }
        }
        
        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
            
        try {
            connectivityManager.registerNetworkCallback(networkRequest, networkCallback!!)
            Log.i(TAG, "网络状态监听已启动")
        } catch (e: Exception) {
            Log.e(TAG, "启动网络监听失败: ${e.message}", e)
        }
    }
    
    /**
     * 处理网络变化
     */
    private fun handleNetworkChange() {
        val currentNetworkType = getCurrentNetworkType()
        
        if (currentNetworkType != lastNetworkType && lastNetworkType != null) {
            Log.i(TAG, "网络类型变化: $lastNetworkType -> $currentNetworkType")
            
            // 如果已连接，等待一段时间后重连以适应新网络
            if (_connectionState.value == ConnectionState.CONNECTED) {
                scope.launch {
                    delay(2000) // 网络变化后等待2秒
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        Log.i(TAG, "网络变化后重连WebSocket")
                        manualReconnect()
                    }
                }
            } else if (_connectionState.value == ConnectionState.FAILED) {
                // 如果之前连接失败，立即尝试重连
                Log.i(TAG, "网络恢复，尝试重连")
                manualReconnect()
            }
        }
        
        lastNetworkType = currentNetworkType
    }
    
    /**
     * 处理网络丢失
     */
    private fun handleNetworkLoss() {
        Log.w(TAG, "网络连接丢失")
        // 网络丢失时，主动关闭连接避免无效重连
        if (_connectionState.value == ConnectionState.CONNECTED) {
            webSocket?.close(1001, "网络连接丢失")
        }
    }
    
    /**
     * 获取当前网络类型
     */
    private fun getCurrentNetworkType(): String {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork ?: return "none"
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return "unknown"
        
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }
    
    /**
     * 更新连接质量
     */
    private fun updateConnectionQuality(capabilities: NetworkCapabilities) {
        val linkDownstreamBandwidthKbps = capabilities.linkDownstreamBandwidthKbps
        
        connectionQuality = when {
            linkDownstreamBandwidthKbps >= 5000 -> ConnectionQuality.EXCELLENT // 5Mbps+
            linkDownstreamBandwidthKbps >= 1500 -> ConnectionQuality.GOOD      // 1.5Mbps+
            linkDownstreamBandwidthKbps >= 500 -> ConnectionQuality.FAIR       // 500Kbps+
            else -> ConnectionQuality.POOR
        }
        
        Log.d(TAG, "连接质量评估: $connectionQuality (带宽: ${linkDownstreamBandwidthKbps}Kbps)")
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理WebSocket管理器资源")
        
        // 注销网络监听
        networkCallback?.let { callback ->
            try {
                val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                connectivityManager.unregisterNetworkCallback(callback)
                Log.i(TAG, "网络监听已注销")
            } catch (e: Exception) {
                Log.e(TAG, "注销网络监听失败: ${e.message}", e)
            }
        }
        
        disconnect()
        scope.cancel()
        client = null
    }
}