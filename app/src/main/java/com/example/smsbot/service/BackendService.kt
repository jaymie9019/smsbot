package com.example.smsbot.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import com.example.smsbot.manager.DeviceRegistrationManager
import com.example.smsbot.manager.TaskManager
import com.example.smsbot.manager.ScreenStateManager
import com.example.smsbot.manager.DozeOptimizationManager
import com.example.smsbot.network.HealthCheckManager
import com.example.smsbot.network.WebSocketManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * 后端服务集成管理器
 * 统一管理与Dragon ESport后端服务的所有交互
 */
class BackendService(
    private val context: Context,
    private val settingsManager: com.example.smsbot.manager.SettingsManager? = null
) : DefaultLifecycleObserver {
    
    companion object {
        private const val TAG = "BackendService"
        private const val DEFAULT_SERVER_URL = "ws://192.168.120.98:8080/resource/websocket/device" // RuoYi-Vue-Plus设备WebSocket地址
        private const val CONNECTION_CHECK_INTERVAL = 10000L // 10秒检查连接状态
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    // 核心组件  
    private val webSocketManager = WebSocketManager(context, settingsManager ?: com.example.smsbot.manager.SettingsManager(context))
    private val healthCheckManager = HealthCheckManager()
    private lateinit var deviceRegistrationManager: DeviceRegistrationManager
    private lateinit var taskManager: TaskManager
    private lateinit var screenStateManager: ScreenStateManager
    private lateinit var dozeOptimizationManager: DozeOptimizationManager
    
    // 服务配置
    private var serverUrl: String = DEFAULT_SERVER_URL
    private var isInitialized = false
    
    // 服务状态
    private val _serviceState = MutableStateFlow(ServiceState.STOPPED)
    val serviceState: StateFlow<ServiceState> = _serviceState.asStateFlow()
    
    // 健康检查结果
    private val _healthCheckResult = MutableStateFlow<HealthCheckManager.HealthCheckResult?>(null)
    val healthCheckResult: StateFlow<HealthCheckManager.HealthCheckResult?> = _healthCheckResult.asStateFlow()
    
    // 连接监控任务
    private var connectionMonitorJob: Job? = null
    
    // 电池状态监听
    private var batteryReceiver: BroadcastReceiver? = null
    
    /**
     * 服务状态枚举
     */
    enum class ServiceState {
        STOPPED,        // 已停止
        HEALTH_CHECKING, // 健康检查中
        STARTING,       // 启动中
        RUNNING,        // 运行中
        STOPPING,       // 停止中
        ERROR           // 错误状态
    }
    
    /**
     * 初始化后端服务
     */
    fun initialize(serverUrl: String = DEFAULT_SERVER_URL, forceReinitialize: Boolean = false) {
        if (isInitialized && !forceReinitialize) {
            Log.w(TAG, "后端服务已初始化，跳过重复初始化")
            return
        }
        
        if (forceReinitialize) {
            Log.i(TAG, "强制重新初始化后端服务")
            // 清理现有资源
            if (::taskManager.isInitialized) {
                taskManager.cleanup()
            }
            webSocketManager.cleanup()
        }
        
        this.serverUrl = serverUrl
        Log.i(TAG, "初始化后端服务, 服务器地址: $serverUrl")
        
        try {
            // 初始化WebSocket管理器
            val deviceId = com.example.smsbot.manager.DeviceInfoManager(context, settingsManager).getDeviceId()
            webSocketManager.initialize(serverUrl, deviceId)

            // 初始化设备注册管理器
            deviceRegistrationManager = DeviceRegistrationManager(context, webSocketManager, settingsManager)
            deviceRegistrationManager.initialize()
            
            // 初始化任务管理器
            taskManager = TaskManager(context, webSocketManager)
            taskManager.initialize()
            
            // 初始化屏幕状态管理器
            screenStateManager = ScreenStateManager(context, webSocketManager)
            
            // 初始化Doze优化管理器
            dozeOptimizationManager = DozeOptimizationManager(context, webSocketManager)
            
            // 注册生命周期观察者
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
            
            isInitialized = true
            Log.i(TAG, "后端服务初始化完成")
            
        } catch (e: Exception) {
            Log.e(TAG, "后端服务初始化失败: ${e.message}", e)
            _serviceState.value = ServiceState.ERROR
            throw e
        }
    }
    
    /**
     * 启动后端服务
     */
    fun start() {
        if (!isInitialized) {
            Log.e(TAG, "服务未初始化，无法启动")
            _serviceState.value = ServiceState.ERROR
            return
        }
        
        if (_serviceState.value == ServiceState.RUNNING || 
            _serviceState.value == ServiceState.STARTING ||
            _serviceState.value == ServiceState.HEALTH_CHECKING) {
            Log.w(TAG, "服务已在运行中或正在启动，跳过启动请求")
            return
        }
        
        scope.launch {
            try {
                // 1. 先进行健康检查
                _serviceState.value = ServiceState.HEALTH_CHECKING
                Log.i(TAG, "开始健康检查服务器: $serverUrl")
                
                val healthResult = healthCheckManager.checkHealth(serverUrl)
                _healthCheckResult.value = healthResult
                
                if (!healthResult.isHealthy) {
                    Log.e(TAG, "服务器健康检查失败: ${healthResult.errorMessage}")
                    Log.i(TAG, "服务器响应时间: ${healthResult.responseTime}ms")
                    _serviceState.value = ServiceState.ERROR
                    return@launch
                }
                
                Log.i(TAG, "服务器健康检查通过，响应时间: ${healthResult.responseTime}ms")
                healthResult.serverInfo?.let { info ->
                    Log.i(TAG, "服务器信息: ${info.name} v${info.version} (${info.environment})")
                }
                
                // 2. 健康检查通过后启动WebSocket连接
                _serviceState.value = ServiceState.STARTING
                Log.i(TAG, "启动后端服务")
                
                // 启动电池状态监听
                startBatteryMonitoring()
                
                // 启动屏幕状态监听
                if (::screenStateManager.isInitialized) {
                    screenStateManager.startMonitoring()
                }
                
                // 启动Doze模式监控
                if (::dozeOptimizationManager.isInitialized) {
                    dozeOptimizationManager.startMonitoring()
                }
                
                // 连接到WebSocket服务器
                webSocketManager.connect()
                
                // 启动连接状态监控
                startConnectionMonitor()
                
                _serviceState.value = ServiceState.RUNNING
                Log.i(TAG, "后端服务已启动")
                
            } catch (e: Exception) {
                Log.e(TAG, "后端服务启动失败: ${e.message}", e)
                _serviceState.value = ServiceState.ERROR
            }
        }
    }
    
    /**
     * 停止后端服务
     */
    fun stop() {
        if (_serviceState.value == ServiceState.STOPPED || _serviceState.value == ServiceState.STOPPING) {
            Log.w(TAG, "服务已停止或正在停止，跳过停止请求")
            return
        }
        
        _serviceState.value = ServiceState.STOPPING
        Log.i(TAG, "停止后端服务")
        
        try {
            // 停止电池监听
            batteryReceiver?.let { receiver ->
                try {
                    context.unregisterReceiver(receiver)
                    Log.i(TAG, "电池监听已停止")
                } catch (e: Exception) {
                    Log.e(TAG, "停止电池监听失败: ${e.message}", e)
                }
            }
            
            // 停止屏幕状态监听
            if (::screenStateManager.isInitialized) {
                screenStateManager.stopMonitoring()
            }
            
            // 停止Doze模式监控
            if (::dozeOptimizationManager.isInitialized) {
                dozeOptimizationManager.stopMonitoring()
            }
            
            // 停止连接监控
            connectionMonitorJob?.cancel()
            
            // 断开WebSocket连接
            webSocketManager.disconnect()
            
            // 清理任务管理器
            if (::taskManager.isInitialized) {
                taskManager.cleanup()
            }
            
            _serviceState.value = ServiceState.STOPPED
            Log.i(TAG, "后端服务已停止")
            
        } catch (e: Exception) {
            Log.e(TAG, "后端服务停止失败: ${e.message}", e)
            _serviceState.value = ServiceState.ERROR
        }
    }
    
    /**
     * 重启后端服务
     */
    fun restart() {
        Log.i(TAG, "重启后端服务")
        stop()
        
        // 等待停止完成后再启动
        scope.launch {
            delay(1000) // 等待1秒确保资源清理完成
            start()
        }
    }
    
    /**
     * 启动电池状态监听
     * 根据电池状态动态调整WebSocket连接策略
     */
    private fun startBatteryMonitoring() {
        batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        
                        val batteryLevel = if (level >= 0 && scale > 0) {
                            (level * 100 / scale)
                        } else 100
                        
                        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                       status == BatteryManager.BATTERY_STATUS_FULL
                        
                        Log.d(TAG, "电池状态更新: ${batteryLevel}%, 充电: $isCharging")
                        webSocketManager.updateBatteryStatus(batteryLevel, isCharging)
                    }
                }
            }
        }
        
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        
        try {
            context.registerReceiver(batteryReceiver, filter)
            Log.i(TAG, "电池状态监听已启动")
        } catch (e: Exception) {
            Log.e(TAG, "启动电池监听失败: ${e.message}", e)
        }
    }
    
    /**
     * 启动连接状态监控
     */
    private fun startConnectionMonitor() {
        connectionMonitorJob?.cancel()
        connectionMonitorJob = scope.launch {
            // 监控WebSocket连接状态
            webSocketManager.connectionState.collect { connectionState ->
                Log.d(TAG, "WebSocket连接状态: $connectionState")
                
                when (connectionState) {
                    WebSocketManager.ConnectionState.CONNECTED -> {
                        // 连接成功后自动注册设备
                        if (::deviceRegistrationManager.isInitialized) {
                            delay(1000) // 等待1秒确保连接稳定
                            deviceRegistrationManager.registerDevice()
                        }
                    }
                    WebSocketManager.ConnectionState.FAILED -> {
                        Log.w(TAG, "WebSocket连接失败，服务可能需要重启")
                        // 可以在这里添加自动重连逻辑
                    }
                    else -> {
                        // 其他状态暂不处理
                    }
                }
            }
        }
    }
    
    /**
     * 获取服务详细状态
     */
    fun getDetailedStatus(): ServiceStatus {
        return ServiceStatus(
            serviceState = _serviceState.value,
            connectionState = webSocketManager.connectionState.value,
            registrationState = if (::deviceRegistrationManager.isInitialized) {
                deviceRegistrationManager.registrationState.value
            } else {
                DeviceRegistrationManager.RegistrationState.NOT_REGISTERED
            },
            taskStats = if (::taskManager.isInitialized) {
                taskManager.taskStats.value
            } else {
                TaskManager.TaskStats()
            },
            serverUrl = serverUrl,
            deviceId = if (::deviceRegistrationManager.isInitialized) {
                deviceRegistrationManager.getDeviceId()
            } else null,
            healthCheckResult = _healthCheckResult.value
        )
    }
    
    /**
     * 更新服务器地址
     */
    fun updateServerUrl(newUrl: String) {
        if (newUrl != serverUrl) {
            Log.i(TAG, "更新服务器地址: $newUrl (当前: $serverUrl)")
            val oldUrl = serverUrl
            serverUrl = newUrl
            
            // 如果服务正在运行，需要重启以应用新地址
            if (_serviceState.value == ServiceState.RUNNING) {
                Log.i(TAG, "服务正在运行，执行热切换: $oldUrl -> $newUrl")
                scope.launch {
                    try {
                        _serviceState.value = ServiceState.STOPPING
                        
                        // 1. 停止现有连接
                        Log.d(TAG, "停止现有WebSocket连接")
                        connectionMonitorJob?.cancel()
                        webSocketManager.disconnect()
                        
                        // 等待断开完成
                        Log.d(TAG, "等待连接断开完成...")
                        delay(1000)
                        
                        // 2. 强制重新初始化WebSocket管理器
                        Log.d(TAG, "重新初始化WebSocket管理器: $newUrl")
                        val deviceId = com.example.smsbot.manager.DeviceInfoManager(context, settingsManager).getDeviceId()
                        webSocketManager.initialize(newUrl, deviceId)
                        
                        // 3. 重新初始化相关管理器
                        if (::deviceRegistrationManager.isInitialized) {
                            deviceRegistrationManager = DeviceRegistrationManager(context, webSocketManager, settingsManager)
                            deviceRegistrationManager.initialize()
                        }
                        
                        if (::taskManager.isInitialized) {
                            taskManager.cleanup()
                            taskManager = TaskManager(context, webSocketManager)
                            taskManager.initialize()
                        }
                        
                        // 4. 重新启动服务
                        Log.d(TAG, "重新启动WebSocket连接")
                        _serviceState.value = ServiceState.STARTING
                        webSocketManager.connect()
                        startConnectionMonitor()
                        _serviceState.value = ServiceState.RUNNING
                        
                        Log.i(TAG, "服务器地址切换完成: $newUrl")
                        
                    } catch (e: Exception) {
                        Log.e(TAG, "切换服务器地址失败: ${e.message}", e)
                        _serviceState.value = ServiceState.ERROR
                    }
                }
            } else {
                Log.i(TAG, "服务未运行，仅更新地址配置")
            }
        } else {
            Log.d(TAG, "服务器地址未变化，跳过更新: $newUrl")
        }
    }
    
    /**
     * 获取任务管理器（用于UI显示）
     */
    fun getTaskManager(): TaskManager? {
        return if (::taskManager.isInitialized) taskManager else null
    }
    
    /**
     * 获取设备注册管理器（用于UI显示）
     */
    fun getDeviceRegistrationManager(): DeviceRegistrationManager? {
        return if (::deviceRegistrationManager.isInitialized) deviceRegistrationManager else null
    }

    /**
     * 获取WebSocket管理器（用于手动重连）
     */
    fun getWebSocketManager(): WebSocketManager? {
        return try {
            webSocketManager
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * 生命周期回调 - 应用进入前台
     */
    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        Log.i(TAG, "应用进入前台")
        webSocketManager.setForegroundState(true)
    }
    
    /**
     * 生命周期回调 - 应用进入后台
     */
    override fun onStop(owner: LifecycleOwner) {
        super.onStop(owner)
        Log.i(TAG, "应用进入后台")
        webSocketManager.setForegroundState(false)
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理后端服务资源")
        
        // 注销生命周期观察者
        try {
            ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        } catch (e: Exception) {
            Log.w(TAG, "注销生命周期观察者失败: ${e.message}")
        }
        
        stop()
        scope.cancel()
        webSocketManager.cleanup()
        healthCheckManager.cleanup()
        
        // 清理屏幕状态管理器
        if (::screenStateManager.isInitialized) {
            screenStateManager.cleanup()
        }
        
        // 清理Doze优化管理器
        if (::dozeOptimizationManager.isInitialized) {
            dozeOptimizationManager.cleanup()
        }
        
        isInitialized = false
    }
    
    /**
     * 服务状态数据类
     */
    data class ServiceStatus(
        val serviceState: ServiceState,
        val connectionState: WebSocketManager.ConnectionState,
        val registrationState: DeviceRegistrationManager.RegistrationState,
        val taskStats: TaskManager.TaskStats,
        val serverUrl: String,
        val deviceId: String?,
        val healthCheckResult: HealthCheckManager.HealthCheckResult?
    )
}