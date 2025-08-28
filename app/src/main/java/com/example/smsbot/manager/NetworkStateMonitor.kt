package com.example.smsbot.manager

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 网络状态监听器
 * 监控网络连接状态变化，为保活策略和服务提供网络状态信息
 */
class NetworkStateMonitor(private val context: Context) {

    companion object {
        private const val TAG = "NetworkStateMonitor"
    }

    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // 网络状态
    private val _networkState = MutableStateFlow(NetworkState())
    val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    // 网络变化事件
    private val _networkEvents = MutableStateFlow<NetworkEvent?>(null)
    val networkEvents: StateFlow<NetworkEvent?> = _networkEvents.asStateFlow()

    // 监听状态
    private var isMonitoring = false

    /**
     * 开始监听网络状态
     */
    fun startMonitoring() {
        if (isMonitoring) {
            Log.w(TAG, "网络状态监听器已在运行")
            return
        }

        try {
            Log.i(TAG, "启动网络状态监听")

            // 初始化当前网络状态
            updateCurrentNetworkState()

            // 注册网络状态变化监听器
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                registerNetworkCallback()
            } else {
                // 对于较老的Android版本，使用轮询方式
                startPollingNetworkState()
            }

            isMonitoring = true
            Log.i(TAG, "网络状态监听已启动")

        } catch (e: Exception) {
            Log.e(TAG, "启动网络状态监听失败: ${e.message}", e)
        }
    }

    /**
     * 停止监听网络状态
     */
    fun stopMonitoring() {
        if (!isMonitoring) {
            Log.w(TAG, "网络状态监听器未在运行")
            return
        }

        try {
            Log.i(TAG, "停止网络状态监听")

            // 注销网络回调
            networkCallback?.let { callback ->
                connectivityManager.unregisterNetworkCallback(callback)
            }
            networkCallback = null

            scope.cancel()
            isMonitoring = false

            Log.i(TAG, "网络状态监听已停止")

        } catch (e: Exception) {
            Log.e(TAG, "停止网络状态监听失败: ${e.message}", e)
        }
    }

    /**
     * 注册网络状态变化回调 (Android N+)
     */
    private fun registerNetworkCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            networkCallback = object : ConnectivityManager.NetworkCallback() {

                override fun onAvailable(network: Network) {
                    super.onAvailable(network)
                    Log.d(TAG, "网络可用: $network")

                    scope.launch {
                        updateNetworkState(network, true)
                        _networkEvents.value = NetworkEvent.NETWORK_AVAILABLE
                    }
                }

                override fun onLost(network: Network) {
                    super.onLost(network)
                    Log.d(TAG, "网络丢失: $network")

                    scope.launch {
                        updateNetworkState(network, false)
                        _networkEvents.value = NetworkEvent.NETWORK_LOST
                    }
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    super.onCapabilitiesChanged(network, networkCapabilities)
                    Log.d(TAG, "网络能力变化: $network")

                    scope.launch {
                        updateNetworkCapabilities(network, networkCapabilities)
                        _networkEvents.value = NetworkEvent.CAPABILITIES_CHANGED
                    }
                }

                override fun onUnavailable() {
                    super.onUnavailable()
                    Log.d(TAG, "网络不可用")

                    scope.launch {
                        _networkState.value = _networkState.value.copy(
                            isConnected = false,
                            networkType = NetworkType.NONE,
                            isValidated = false
                        )
                        _networkEvents.value = NetworkEvent.NETWORK_UNAVAILABLE
                    }
                }
            }

            // 创建网络请求
            val networkRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            // 注册回调
            connectivityManager.registerNetworkCallback(networkRequest, networkCallback!!)
        }
    }

    /**
     * 轮询网络状态 (Android M及以下)
     */
    private fun startPollingNetworkState() {
        scope.launch {
            while (isActive && isMonitoring) {
                try {
                    val currentState = getCurrentNetworkState()
                    val previousState = _networkState.value

                    if (currentState != previousState) {
                        _networkState.value = currentState
                        
                        // 发送网络变化事件
                        when {
                            !previousState.isConnected && currentState.isConnected -> {
                                _networkEvents.value = NetworkEvent.NETWORK_AVAILABLE
                            }
                            previousState.isConnected && !currentState.isConnected -> {
                                _networkEvents.value = NetworkEvent.NETWORK_LOST
                            }
                            previousState.networkType != currentState.networkType -> {
                                _networkEvents.value = NetworkEvent.CAPABILITIES_CHANGED
                            }
                        }
                        
                        Log.d(TAG, "网络状态轮询更新: $currentState")
                    }

                    delay(5000) // 每5秒检查一次

                } catch (e: Exception) {
                    Log.w(TAG, "网络状态轮询异常: ${e.message}")
                    delay(10000) // 出错时延长间隔
                }
            }
        }
    }

    /**
     * 更新当前网络状态
     */
    private fun updateCurrentNetworkState() {
        _networkState.value = getCurrentNetworkState()
        Log.d(TAG, "当前网络状态: ${_networkState.value}")
    }

    /**
     * 获取当前网络状态
     */
    private fun getCurrentNetworkState(): NetworkState {
        return try {
            val activeNetwork = connectivityManager.activeNetwork
            if (activeNetwork == null) {
                NetworkState(
                    isConnected = false,
                    networkType = NetworkType.NONE,
                    isValidated = false,
                    linkSpeed = 0,
                    signalStrength = -1,
                    lastUpdateTime = System.currentTimeMillis()
                )
            } else {
                val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                createNetworkState(activeNetwork, capabilities, true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "获取网络状态失败: ${e.message}")
            NetworkState(
                isConnected = false,
                networkType = NetworkType.NONE,
                isValidated = false,
                lastUpdateTime = System.currentTimeMillis()
            )
        }
    }

    /**
     * 更新指定网络的状态
     */
    private fun updateNetworkState(network: Network, isConnected: Boolean) {
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        _networkState.value = createNetworkState(network, capabilities, isConnected)
        Log.d(TAG, "网络状态更新: ${_networkState.value}")
    }

    /**
     * 更新网络能力
     */
    private fun updateNetworkCapabilities(network: Network, capabilities: NetworkCapabilities) {
        _networkState.value = createNetworkState(network, capabilities, true)
        Log.d(TAG, "网络能力更新: ${_networkState.value}")
    }

    /**
     * 根据网络和能力创建网络状态
     */
    private fun createNetworkState(
        network: Network,
        capabilities: NetworkCapabilities?,
        isConnected: Boolean
    ): NetworkState {
        if (capabilities == null) {
            return NetworkState(
                isConnected = false,
                networkType = NetworkType.NONE,
                isValidated = false,
                lastUpdateTime = System.currentTimeMillis()
            )
        }

        val networkType = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkType.VPN
            else -> NetworkType.UNKNOWN
        }

        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        val linkSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            capabilities.linkDownstreamBandwidthKbps
        } else 0

        val signalStrength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            capabilities.signalStrength
        } else -1

        return NetworkState(
            isConnected = isConnected && hasInternet,
            networkType = networkType,
            isValidated = isValidated,
            isMetered = isMetered,
            linkSpeed = linkSpeed,
            signalStrength = signalStrength,
            lastUpdateTime = System.currentTimeMillis()
        )
    }

    /**
     * 获取网络状态统计信息
     */
    fun getNetworkStats(): NetworkStats {
        val currentState = _networkState.value
        
        return NetworkStats(
            isMonitoring = isMonitoring,
            currentNetworkType = currentState.networkType,
            isConnected = currentState.isConnected,
            isValidated = currentState.isValidated,
            isMetered = currentState.isMetered,
            linkSpeed = currentState.linkSpeed,
            signalStrength = currentState.signalStrength,
            lastUpdateTime = currentState.lastUpdateTime,
            monitoringDuration = if (isMonitoring) {
                System.currentTimeMillis() - currentState.lastUpdateTime
            } else 0L
        )
    }

    /**
     * 清理资源
     */
    fun cleanup() {
        stopMonitoring()
        Log.i(TAG, "NetworkStateMonitor已清理")
    }

    // ==================== 数据类和枚举定义 ====================

    /**
     * 网络类型
     */
    enum class NetworkType {
        NONE,       // 无网络
        WIFI,       // WiFi网络
        CELLULAR,   // 蜂窝网络
        ETHERNET,   // 以太网
        VPN,        // VPN网络
        UNKNOWN     // 未知网络类型
    }

    /**
     * 网络事件
     */
    enum class NetworkEvent {
        NETWORK_AVAILABLE,      // 网络可用
        NETWORK_LOST,           // 网络丢失
        NETWORK_UNAVAILABLE,    // 网络不可用
        CAPABILITIES_CHANGED    // 网络能力变化
    }

    /**
     * 网络状态信息
     */
    data class NetworkState(
        val isConnected: Boolean = false,
        val networkType: NetworkType = NetworkType.NONE,
        val isValidated: Boolean = false,
        val isMetered: Boolean = false,
        val linkSpeed: Int = 0, // 链接速度 (kbps)
        val signalStrength: Int = -1, // 信号强度
        val lastUpdateTime: Long = System.currentTimeMillis()
    )

    /**
     * 网络监听统计信息
     */
    data class NetworkStats(
        val isMonitoring: Boolean,
        val currentNetworkType: NetworkType,
        val isConnected: Boolean,
        val isValidated: Boolean,
        val isMetered: Boolean,
        val linkSpeed: Int,
        val signalStrength: Int,
        val lastUpdateTime: Long,
        val monitoringDuration: Long
    )
}