package com.example.smsbot.manager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import java.io.IOException
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * 系统诊断管理器
 * 提供一键式系统健康检查和诊断功能
 */
class SystemDiagnosticManager(
    private val context: Context,
    private val settingsManager: SettingsManager
) {
    
    companion object {
        private const val TAG = "SystemDiagnosticManager"
        private const val NETWORK_TIMEOUT = 5000L
        private const val DNS_TIMEOUT = 3000L
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(NETWORK_TIMEOUT, TimeUnit.MILLISECONDS)
        .readTimeout(NETWORK_TIMEOUT, TimeUnit.MILLISECONDS)
        .build()
    
    // 诊断状态
    private val _diagnosticState = MutableStateFlow(DiagnosticState.IDLE)
    val diagnosticState: StateFlow<DiagnosticState> = _diagnosticState.asStateFlow()
    
    private val _diagnosticResult = MutableStateFlow<DiagnosticResult?>(null)
    val diagnosticResult: StateFlow<DiagnosticResult?> = _diagnosticResult.asStateFlow()
    
    /**
     * 诊断状态枚举
     */
    enum class DiagnosticState {
        IDLE,           // 空闲
        RUNNING,        // 运行中
        COMPLETED,      // 已完成
        FAILED          // 失败
    }
    
    /**
     * 诊断结果数据类
     */
    data class DiagnosticResult(
        val timestamp: Long = System.currentTimeMillis(),
        val overallHealth: HealthStatus,
        val networkDiagnostic: NetworkDiagnostic,
        val permissionCheck: PermissionCheck,
        val serviceStatus: ServiceStatus,
        val performanceMetrics: PerformanceMetrics,
        val deviceCompatibility: DeviceCompatibility
    ) {
        val healthScore: Int
            get() = listOf(
                networkDiagnostic.healthScore,
                permissionCheck.healthScore,
                serviceStatus.healthScore,
                performanceMetrics.healthScore,
                deviceCompatibility.healthScore
            ).average().toInt()
    }
    
    /**
     * 健康状态枚举
     */
    enum class HealthStatus(val displayName: String, val score: Int) {
        EXCELLENT("优秀", 95),
        GOOD("良好", 80),
        FAIR("一般", 60),
        POOR("较差", 40),
        CRITICAL("严重", 20)
    }
    
    /**
     * 网络诊断结果
     */
    data class NetworkDiagnostic(
        val internetConnectivity: ConnectivityResult,
        val serverReachability: ServerReachabilityResult,
        val dnsResolution: DnsResult,
        val networkType: String,
        val signalStrength: SignalStrengthResult
    ) {
        val healthScore: Int
            get() = listOf(
                internetConnectivity.score,
                serverReachability.score,
                dnsResolution.score,
                signalStrength.score
            ).average().toInt()
    }
    
    data class ConnectivityResult(
        val isConnected: Boolean,
        val networkType: String,
        val capabilities: List<String>,
        val score: Int = if (isConnected) 100 else 0
    )
    
    data class ServerReachabilityResult(
        val serverUrl: String,
        val isReachable: Boolean,
        val responseTime: Long,
        val httpStatusCode: Int?,
        val errorMessage: String?
    ) {
        val score: Int
            get() = when {
                !isReachable -> 0
                responseTime < 1000 -> 100
                responseTime < 3000 -> 80
                responseTime < 5000 -> 60
                else -> 40
            }
    }
    
    data class DnsResult(
        val hostname: String,
        val isResolvable: Boolean,
        val resolvedIps: List<String>,
        val resolutionTime: Long,
        val errorMessage: String?
    ) {
        val score: Int
            get() = when {
                !isResolvable -> 0
                resolutionTime < 500 -> 100
                resolutionTime < 1500 -> 80
                resolutionTime < 3000 -> 60
                else -> 40
            }
    }
    
    data class SignalStrengthResult(
        val signalStrength: Int, // dBm
        val signalLevel: Int,    // 0-4
        val networkType: String,
        val carrierName: String?
    ) {
        val score: Int
            get() = when {
                signalLevel >= 4 -> 100
                signalLevel >= 3 -> 80
                signalLevel >= 2 -> 60
                signalLevel >= 1 -> 40
                else -> 20
            }
    }
    
    /**
     * 权限检查结果
     */
    data class PermissionCheck(
        val requiredPermissions: List<PermissionStatus>,
        val grantedCount: Int,
        val totalCount: Int
    ) {
        val healthScore: Int
            get() = (grantedCount * 100) / totalCount
            
        val isAllGranted: Boolean
            get() = grantedCount == totalCount
    }
    
    data class PermissionStatus(
        val permission: String,
        val displayName: String,
        val isGranted: Boolean,
        val isRequired: Boolean,
        val description: String
    )
    
    /**
     * 服务状态检查
     */
    data class ServiceStatus(
        val backendServiceRunning: Boolean,
        val foregroundServiceRunning: Boolean,
        val websocketConnected: Boolean,
        val keepAliveSystemActive: Boolean,
        val batteryOptimizationDisabled: Boolean
    ) {
        val healthScore: Int
            get() {
                val checks = listOf(
                    backendServiceRunning,
                    websocketConnected,
                    keepAliveSystemActive,
                    batteryOptimizationDisabled
                )
                return (checks.count { it } * 100) / checks.size
            }
    }
    
    /**
     * 性能指标
     */
    data class PerformanceMetrics(
        val memoryUsage: MemoryUsage,
        val batteryLevel: Int,
        val storageSpace: StorageSpace,
        val cpuUsage: Double = 0.0 // 简化版本，实际CPU使用率较难获取
    ) {
        val healthScore: Int
            get() = listOf(
                memoryUsage.score,
                if (batteryLevel > 20) 100 else (batteryLevel * 5),
                storageSpace.score
            ).average().toInt()
    }
    
    data class MemoryUsage(
        val totalMemory: Long,
        val usedMemory: Long,
        val freeMemory: Long,
        val usagePercentage: Double
    ) {
        val score: Int
            get() = when {
                usagePercentage < 50 -> 100
                usagePercentage < 70 -> 80
                usagePercentage < 85 -> 60
                usagePercentage < 95 -> 40
                else -> 20
            }
    }
    
    data class StorageSpace(
        val totalSpace: Long,
        val freeSpace: Long,
        val usedSpace: Long,
        val usagePercentage: Double
    ) {
        val score: Int
            get() = when {
                usagePercentage < 70 -> 100
                usagePercentage < 85 -> 80
                usagePercentage < 95 -> 60
                else -> 40
            }
    }
    
    /**
     * 设备兼容性检查
     */
    data class DeviceCompatibility(
        val androidVersion: String,
        val apiLevel: Int,
        val manufacturer: String,
        val model: String,
        val supportLevel: SupportLevel,
        val knownIssues: List<String>,
        val recommendations: List<String>
    ) {
        val healthScore: Int
            get() = when (supportLevel) {
                SupportLevel.FULLY_SUPPORTED -> 100
                SupportLevel.MOSTLY_SUPPORTED -> 80
                SupportLevel.LIMITED_SUPPORT -> 60
                SupportLevel.COMPATIBILITY_ISSUES -> 40
                SupportLevel.NOT_SUPPORTED -> 20
            }
    }
    
    enum class SupportLevel(val displayName: String) {
        FULLY_SUPPORTED("完全支持"),
        MOSTLY_SUPPORTED("大部分支持"),
        LIMITED_SUPPORT("有限支持"),
        COMPATIBILITY_ISSUES("兼容性问题"),
        NOT_SUPPORTED("不支持")
    }
    
    /**
     * 开始全面系统诊断
     */
    fun startComprehensiveDiagnostic() {
        if (_diagnosticState.value == DiagnosticState.RUNNING) {
            Log.w(TAG, "诊断正在进行中，跳过重复请求")
            return
        }
        
        scope.launch {
            try {
                _diagnosticState.value = DiagnosticState.RUNNING
                Log.i(TAG, "开始系统综合诊断")
                
                // 并行执行各项检查以提高效率
                val networkDiagnosticDeferred = async { performNetworkDiagnostic() }
                val permissionCheckDeferred = async { performPermissionCheck() }
                val serviceStatusDeferred = async { checkServiceStatus() }
                val performanceMetricsDeferred = async { collectPerformanceMetrics() }
                val deviceCompatibilityDeferred = async { checkDeviceCompatibility() }
                
                // 等待所有检查完成
                val networkDiagnostic = networkDiagnosticDeferred.await()
                val permissionCheck = permissionCheckDeferred.await()
                val serviceStatus = serviceStatusDeferred.await()
                val performanceMetrics = performanceMetricsDeferred.await()
                val deviceCompatibility = deviceCompatibilityDeferred.await()
                
                // 计算整体健康状态
                val overallScore = listOf(
                    networkDiagnostic.healthScore,
                    permissionCheck.healthScore,
                    serviceStatus.healthScore,
                    performanceMetrics.healthScore,
                    deviceCompatibility.healthScore
                ).average()
                
                val overallHealth = when {
                    overallScore >= 90 -> HealthStatus.EXCELLENT
                    overallScore >= 75 -> HealthStatus.GOOD
                    overallScore >= 60 -> HealthStatus.FAIR
                    overallScore >= 40 -> HealthStatus.POOR
                    else -> HealthStatus.CRITICAL
                }
                
                val result = DiagnosticResult(
                    overallHealth = overallHealth,
                    networkDiagnostic = networkDiagnostic,
                    permissionCheck = permissionCheck,
                    serviceStatus = serviceStatus,
                    performanceMetrics = performanceMetrics,
                    deviceCompatibility = deviceCompatibility
                )
                
                _diagnosticResult.value = result
                _diagnosticState.value = DiagnosticState.COMPLETED
                
                Log.i(TAG, "系统诊断完成，整体评分: ${result.healthScore}")
                
            } catch (e: Exception) {
                Log.e(TAG, "系统诊断失败: ${e.message}", e)
                _diagnosticState.value = DiagnosticState.FAILED
            }
        }
    }
    
    /**
     * 网络诊断
     */
    private suspend fun performNetworkDiagnostic(): NetworkDiagnostic {
        // 检查网络连接状态
        val connectivity = checkInternetConnectivity()
        
        // 检查服务器可达性
        val serverUrl = settingsManager.getServerUrl() 
            ?: "ws://192.168.198.247:8080/resource/websocket/device"
        val serverReachability = checkServerReachability(serverUrl)
        
        // DNS解析测试
        val dnsResult = performDnsResolution(extractHostname(serverUrl))
        
        // 获取网络类型
        val networkType = getCurrentNetworkType()
        
        // 信号强度检查
        val signalStrength = checkSignalStrength()
        
        return NetworkDiagnostic(
            internetConnectivity = connectivity,
            serverReachability = serverReachability,
            dnsResolution = dnsResult,
            networkType = networkType,
            signalStrength = signalStrength
        )
    }
    
    private fun checkInternetConnectivity(): ConnectivityResult {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            
            if (capabilities == null) {
                return ConnectivityResult(false, "无网络", emptyList())
            }
            
            val networkType = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "移动数据"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
                else -> "其他"
            }
            
            val capabilitiesList = mutableListOf<String>()
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                capabilitiesList.add("Internet")
            }
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                capabilitiesList.add("已验证")
            }
            
            return ConnectivityResult(true, networkType, capabilitiesList)
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo
            return ConnectivityResult(
                isConnected = networkInfo?.isConnected == true,
                networkType = networkInfo?.typeName ?: "未知",
                capabilities = emptyList()
            )
        }
    }
    
    private suspend fun checkServerReachability(serverUrl: String): ServerReachabilityResult {
        return withContext(Dispatchers.IO) {
            try {
                val httpUrl = convertWebSocketToHttp(serverUrl)
                val request = Request.Builder()
                    .url(httpUrl)
                    .build()
                    
                val startTime = System.currentTimeMillis()
                
                httpClient.newCall(request).execute().use { response ->
                    val responseTime = System.currentTimeMillis() - startTime
                    
                    ServerReachabilityResult(
                        serverUrl = serverUrl,
                        isReachable = true,
                        responseTime = responseTime,
                        httpStatusCode = response.code,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                ServerReachabilityResult(
                    serverUrl = serverUrl,
                    isReachable = false,
                    responseTime = -1,
                    httpStatusCode = null,
                    errorMessage = e.message
                )
            }
        }
    }
    
    private suspend fun performDnsResolution(hostname: String): DnsResult {
        return withContext(Dispatchers.IO) {
            try {
                val startTime = System.currentTimeMillis()
                val addresses = InetAddress.getAllByName(hostname)
                val resolutionTime = System.currentTimeMillis() - startTime
                
                DnsResult(
                    hostname = hostname,
                    isResolvable = true,
                    resolvedIps = addresses.map { it.hostAddress },
                    resolutionTime = resolutionTime,
                    errorMessage = null
                )
            } catch (e: Exception) {
                DnsResult(
                    hostname = hostname,
                    isResolvable = false,
                    resolvedIps = emptyList(),
                    resolutionTime = -1,
                    errorMessage = e.message
                )
            }
        }
    }
    
    private fun getCurrentNetworkType(): String {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            
            return when {
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "WiFi"
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "移动数据"
                capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "以太网"
                else -> "未知"
            }
        } else {
            @Suppress("DEPRECATION")
            return connectivityManager.activeNetworkInfo?.typeName ?: "未知"
        }
    }
    
    private fun checkSignalStrength(): SignalStrengthResult {
        // 简化版本的信号强度检查
        // 在实际应用中，需要监听TelephonyManager的信号强度变化
        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        
        return try {
            val carrierName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                telephonyManager.simCarrierIdName?.toString()
            } else {
                telephonyManager.networkOperatorName
            }
            
            // 模拟信号强度数据
            SignalStrengthResult(
                signalStrength = -75, // 模拟值
                signalLevel = 3,      // 模拟值
                networkType = getCurrentNetworkType(),
                carrierName = carrierName
            )
        } catch (e: Exception) {
            SignalStrengthResult(
                signalStrength = -999,
                signalLevel = 0,
                networkType = "未知",
                carrierName = null
            )
        }
    }
    
    /**
     * 权限检查
     */
    private fun performPermissionCheck(): PermissionCheck {
        val requiredPermissions = listOf(
            PermissionStatus(
                permission = Manifest.permission.SEND_SMS,
                displayName = "发送短信",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来发送短信"
            ),
            PermissionStatus(
                permission = Manifest.permission.READ_PHONE_STATE,
                displayName = "读取电话状态",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来检测SIM卡和网络状态"
            ),
            PermissionStatus(
                permission = Manifest.permission.ACCESS_NETWORK_STATE,
                displayName = "访问网络状态",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_NETWORK_STATE) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来监控网络连接"
            ),
            PermissionStatus(
                permission = Manifest.permission.INTERNET,
                displayName = "网络访问",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来连接服务器"
            ),
            PermissionStatus(
                permission = Manifest.permission.WAKE_LOCK,
                displayName = "保持唤醒",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.WAKE_LOCK) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来保持后台运行"
            ),
            PermissionStatus(
                permission = Manifest.permission.FOREGROUND_SERVICE,
                displayName = "前台服务",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.FOREGROUND_SERVICE) == PackageManager.PERMISSION_GRANTED,
                isRequired = true,
                description = "应用需要此权限来运行前台服务"
            )
        )
        
        val grantedCount = requiredPermissions.count { it.isGranted }
        
        return PermissionCheck(
            requiredPermissions = requiredPermissions,
            grantedCount = grantedCount,
            totalCount = requiredPermissions.size
        )
    }
    
    /**
     * 服务状态检查
     */
    private fun checkServiceStatus(): ServiceStatus {
        // 这里需要从实际的服务管理器获取状态
        // 当前返回模拟数据
        return ServiceStatus(
            backendServiceRunning = true, // 需要从实际服务获取
            foregroundServiceRunning = true, // 需要从实际服务获取
            websocketConnected = false, // 需要从WebSocketManager获取
            keepAliveSystemActive = true, // 需要从KeepAliveManager获取
            batteryOptimizationDisabled = false // 需要实际检查
        )
    }
    
    /**
     * 性能指标收集
     */
    private fun collectPerformanceMetrics(): PerformanceMetrics {
        val runtime = Runtime.getRuntime()
        val totalMemory = runtime.totalMemory()
        val freeMemory = runtime.freeMemory()
        val usedMemory = totalMemory - freeMemory
        val usagePercentage = (usedMemory.toDouble() / totalMemory.toDouble()) * 100
        
        val memoryUsage = MemoryUsage(
            totalMemory = totalMemory,
            usedMemory = usedMemory,
            freeMemory = freeMemory,
            usagePercentage = usagePercentage
        )
        
        // 存储空间检查
        val internalStorage = context.filesDir
        val totalSpace = internalStorage.totalSpace
        val freeSpace = internalStorage.freeSpace
        val usedSpace = totalSpace - freeSpace
        val storageUsagePercentage = (usedSpace.toDouble() / totalSpace.toDouble()) * 100
        
        val storageSpace = StorageSpace(
            totalSpace = totalSpace,
            freeSpace = freeSpace,
            usedSpace = usedSpace,
            usagePercentage = storageUsagePercentage
        )
        
        // 电池电量（简化版本）
        val batteryLevel = 85 // 模拟值，实际需要从BatteryManager获取
        
        return PerformanceMetrics(
            memoryUsage = memoryUsage,
            batteryLevel = batteryLevel,
            storageSpace = storageSpace,
            cpuUsage = 0.0
        )
    }
    
    /**
     * 设备兼容性检查
     */
    private fun checkDeviceCompatibility(): DeviceCompatibility {
        val manufacturer = Build.MANUFACTURER
        val model = Build.MODEL
        val androidVersion = Build.VERSION.RELEASE
        val apiLevel = Build.VERSION.SDK_INT
        
        // 基于制造商和API等级判断支持级别
        val supportLevel = when {
            apiLevel < 23 -> SupportLevel.NOT_SUPPORTED
            manufacturer.lowercase() in listOf("xiaomi", "huawei", "oppo", "vivo", "oneplus") && apiLevel >= 26 -> 
                SupportLevel.LIMITED_SUPPORT
            manufacturer.lowercase() in listOf("samsung", "google", "sony") -> 
                SupportLevel.FULLY_SUPPORTED
            apiLevel >= 29 -> SupportLevel.MOSTLY_SUPPORTED
            else -> SupportLevel.LIMITED_SUPPORT
        }
        
        // 已知问题和建议
        val knownIssues = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        
        when (manufacturer.lowercase()) {
            "xiaomi" -> {
                knownIssues.add("MIUI可能会限制后台应用")
                knownIssues.add("需要手动添加到自启动白名单")
                recommendations.add("在设置中关闭MIUI优化")
                recommendations.add("将应用添加到自启动管理白名单")
            }
            "huawei" -> {
                knownIssues.add("华为设备电池优化较为激进")
                recommendations.add("在电池设置中将应用设为不优化")
            }
            "oppo", "oneplus" -> {
                knownIssues.add("ColorOS可能限制后台运行")
                recommendations.add("在应用管理中允许后台运行")
            }
            "vivo" -> {
                knownIssues.add("Funtouch OS后台管理严格")
                recommendations.add("在i管家中设置应用为白名单")
            }
        }
        
        if (apiLevel < 26) {
            knownIssues.add("Android版本过低，部分功能可能不稳定")
            recommendations.add("建议升级Android版本至8.0以上")
        }
        
        return DeviceCompatibility(
            androidVersion = androidVersion,
            apiLevel = apiLevel,
            manufacturer = manufacturer,
            model = model,
            supportLevel = supportLevel,
            knownIssues = knownIssues,
            recommendations = recommendations
        )
    }
    
    // 辅助方法
    private fun extractHostname(url: String): String {
        return try {
            val cleanUrl = url.replace("ws://", "http://").replace("wss://", "https://")
            URL(cleanUrl).host
        } catch (e: Exception) {
            "localhost"
        }
    }
    
    private fun convertWebSocketToHttp(wsUrl: String): String {
        return wsUrl.replace("ws://", "http://").replace("wss://", "https://")
            .replace("/resource/websocket/device", "")
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        scope.cancel()
        httpClient.dispatcher.executorService.shutdown()
    }
}