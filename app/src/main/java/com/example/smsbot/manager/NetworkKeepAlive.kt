package com.example.smsbot.manager

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.*

/**
 * 网络保活策略
 * 通过定期网络连接检查和轻量级网络请求来保持应用活跃状态
 */
class NetworkKeepAlive(private val context: Context) : KeepAliveManager.KeepAliveStrategy {
    
    companion object {
        private const val TAG = "NetworkKeepAlive"
        private const val CHECK_INTERVAL = 6 * 60 * 1000L // 6分钟间隔
        private const val PING_TIMEOUT = 5000 // 5秒超时
        private val PING_URLS = listOf(
            "http://www.baidu.com",
            "http://www.qq.com", 
            "http://www.163.com"
        )
    }
    
    override val name: String = "Network"
    override val isLowPower: Boolean = false // 网络请求有一定耗电
    
    private var timer: Timer? = null
    private var isRunning = false
    private var lastActiveTime = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // 网络管理器
    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    
    // 网络状态统计
    private var networkCheckCount = 0
    private var pingSuccessCount = 0
    private var pingFailCount = 0
    
    override fun start(): Boolean {
        if (isRunning) {
            Log.w(TAG, "网络保活策略已在运行")
            return true
        }
        
        try {
            Log.i(TAG, "启动网络保活策略")
            
            timer = Timer("NetworkKeepAlive", true)
            timer?.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    performNetworkCheck()
                }
            }, 2000, CHECK_INTERVAL) // 2秒后开始，每6分钟执行一次
            
            isRunning = true
            lastActiveTime = System.currentTimeMillis()
            
            Log.i(TAG, "网络保活策略已启动，检查间隔: ${CHECK_INTERVAL / 1000}秒")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "启动网络保活策略失败: ${e.message}", e)
            return false
        }
    }
    
    override fun stop() {
        if (!isRunning) {
            Log.w(TAG, "网络保活策略未在运行")
            return
        }
        
        Log.i(TAG, "停止网络保活策略")
        
        try {
            timer?.cancel()
            timer = null
            scope.cancel()
            isRunning = false
            
            Log.i(TAG, "网络保活策略已停止，统计: 检查${networkCheckCount}次, 成功${pingSuccessCount}次, 失败${pingFailCount}次")
        } catch (e: Exception) {
            Log.e(TAG, "停止网络保活策略失败: ${e.message}", e)
        }
    }
    
    override fun isActive(): Boolean {
        return isRunning && timer != null
    }
    
    override fun getLastActiveTime(): Long {
        return lastActiveTime
    }
    
    /**
     * 执行网络检查
     */
    private fun performNetworkCheck() {
        scope.launch {
            try {
                val startTime = System.currentTimeMillis()
                networkCheckCount++
                
                // 1. 检查网络连接状态
                val networkState = checkNetworkConnectivity()
                
                // 2. 如果网络可用，执行ping检查
                if (networkState.isConnected) {
                    val pingResult = performPingCheck()
                    
                    if (pingResult.success) {
                        pingSuccessCount++
                    } else {
                        pingFailCount++
                    }
                    
                    Log.d(TAG, "网络检查完成 - 连接: ${networkState.type}, Ping: ${pingResult.url} (${pingResult.responseTime}ms)")
                } else {
                    Log.d(TAG, "网络检查完成 - 无网络连接")
                    pingFailCount++
                }
                
                val checkTime = System.currentTimeMillis() - startTime
                lastActiveTime = System.currentTimeMillis()
                
                Log.v(TAG, "网络保活检查完成，耗时: ${checkTime}ms")
                
            } catch (e: Exception) {
                Log.e(TAG, "执行网络检查失败: ${e.message}", e)
                pingFailCount++
            }
        }
    }
    
    /**
     * 检查网络连接状态
     */
    private fun checkNetworkConnectivity(): NetworkState {
        return try {
            val activeNetwork = connectivityManager.activeNetwork
            
            if (activeNetwork == null) {
                NetworkState(false, "None", false, 0)
            } else {
                val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false
                val hasValidated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: false
                
                val networkType = when {
                    capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "WiFi"
                    capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular"
                    capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
                    else -> "Unknown"
                }
                
                val linkSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    capabilities?.linkDownstreamBandwidthKbps ?: 0
                } else {
                    0
                }
                
                NetworkState(hasInternet, networkType, hasValidated, linkSpeed)
            }
        } catch (e: Exception) {
            Log.w(TAG, "检查网络连接状态失败: ${e.message}")
            NetworkState(false, "Error", false, 0)
        }
    }
    
    /**
     * 执行ping检查
     */
    private suspend fun performPingCheck(): PingResult = withContext(Dispatchers.IO) {
        // 随机选择一个URL进行ping
        val pingUrl = PING_URLS.random()
        
        return@withContext try {
            val startTime = System.currentTimeMillis()
            
            val connection = URL(pingUrl).openConnection() as HttpURLConnection
            connection.apply {
                connectTimeout = PING_TIMEOUT
                readTimeout = PING_TIMEOUT
                requestMethod = "HEAD" // 只获取头部，减少流量
                instanceFollowRedirects = false
            }
            
            val responseCode = connection.responseCode
            val responseTime = System.currentTimeMillis() - startTime
            
            connection.disconnect()
            
            val success = responseCode in 200..399
            PingResult(success, pingUrl, responseCode, responseTime)
            
        } catch (e: Exception) {
            val responseTime = System.currentTimeMillis() - System.currentTimeMillis()
            Log.w(TAG, "Ping失败: $pingUrl, ${e.message}")
            PingResult(false, pingUrl, -1, responseTime, e.message)
        }
    }
    
    /**
     * 获取网络保活统计信息
     */
    fun getStatistics(): NetworkKeepAliveStats {
        return NetworkKeepAliveStats(
            networkCheckCount = networkCheckCount,
            pingSuccessCount = pingSuccessCount,
            pingFailCount = pingFailCount,
            successRate = if (networkCheckCount > 0) {
                (pingSuccessCount.toDouble() / networkCheckCount * 100).toInt()
            } else 0,
            isActive = isActive(),
            lastActiveTime = lastActiveTime
        )
    }
    
    // ==================== 数据类定义 ====================
    
    /**
     * 网络状态信息
     */
    data class NetworkState(
        val isConnected: Boolean,
        val type: String, // WiFi, Cellular, Ethernet, None, Unknown
        val isValidated: Boolean, // 是否已验证Internet连接
        val linkSpeed: Int // 链接速度 (kbps)
    )
    
    /**
     * Ping结果信息
     */
    data class PingResult(
        val success: Boolean,
        val url: String,
        val responseCode: Int,
        val responseTime: Long,
        val errorMessage: String? = null
    )
    
    /**
     * 网络保活统计信息
     */
    data class NetworkKeepAliveStats(
        val networkCheckCount: Int,
        val pingSuccessCount: Int,
        val pingFailCount: Int,
        val successRate: Int, // 成功率百分比
        val isActive: Boolean,
        val lastActiveTime: Long
    )
}