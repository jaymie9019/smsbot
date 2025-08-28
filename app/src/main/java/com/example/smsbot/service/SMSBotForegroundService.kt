package com.example.smsbot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.smsbot.MainActivity
import com.example.smsbot.R
import com.example.smsbot.manager.KeepAliveManager
import com.example.smsbot.manager.SettingsManager
import com.example.smsbot.manager.SmartWakeLockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.*

/**
 * SMS Bot 前台服务
 * 确保应用在后台时能够持续运行WebSocket连接
 */
class SMSBotForegroundService : Service() {
    
    companion object {
        private const val TAG = "SMSBotForegroundService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "smsbot_service_channel"
        private const val CHANNEL_NAME = "SMS Bot 服务"
        
        const val ACTION_START_SERVICE = "START_SERVICE"
        const val ACTION_STOP_SERVICE = "STOP_SERVICE"
        
        /**
         * 启动前台服务
         */
        fun startService(context: Context) {
            val intent = Intent(context, SMSBotForegroundService::class.java).apply {
                action = ACTION_START_SERVICE
        }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        
        /**
         * 停止前台服务
         */
        fun stopService(context: Context) {
            val intent = Intent(context, SMSBotForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
    
    private var backendService: BackendService? = null
    private var settingsManager: SettingsManager? = null
    private var smartWakeLockManager: SmartWakeLockManager? = null
    private var keepAliveManager: KeepAliveManager? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var serviceMonitorTimer: Timer? = null
    
    // 服务状态统计
    private var startTime = 0L
    private var restartCount = 0
    private var lastBatteryLevel = -1
    
    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "前台服务创建")
        
        // 创建通知渠道
        createNotificationChannel()
        
        // 初始化设置管理器
        settingsManager = SettingsManager(this)
        
        // 初始化后端服务
        backendService = BackendService(this, settingsManager)
        
        // 初始化智能WakeLock管理器
        smartWakeLockManager = SmartWakeLockManager(this)
        
        // 初始化保活管理器
        keepAliveManager = KeepAliveManager(this)
        
        // 启动系统状态监控
        startSystemMonitoring()
        
        startTime = System.currentTimeMillis()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "前台服务启动命令: ${intent?.action}")
        
        when (intent?.action) {
            ACTION_START_SERVICE -> {
                startForegroundService()
                startBackendService()
                startKeepAliveStrategies()
            }
            ACTION_STOP_SERVICE -> {
                stopKeepAliveStrategies()
                stopBackendService()
                stopSelf()
            }
        }
        
        // 如果是重启，增加重启计数
        if (intent?.action == ACTION_START_SERVICE && startTime > 0) {
            restartCount++
            Log.i(TAG, "服务重启，重启次数: $restartCount")
        }
        
        // 返回START_STICKY确保服务被杀死后会重启，并增加重试机制
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
    
    override fun onDestroy() {
        Log.i(TAG, "前台服务销毁")
        
        scope.cancel()
        serviceMonitorTimer?.cancel()
        
        stopKeepAliveStrategies()
        stopBackendService()
        
        smartWakeLockManager?.cleanup()
        keepAliveManager?.cleanup()
        
        val runTime = System.currentTimeMillis() - startTime
        Log.i(TAG, "前台服务运行时长: ${runTime / 1000}秒，重启次数: $restartCount")
        
        super.onDestroy()
    }
    
    /**
     * 启动前台服务
     */
    private fun startForegroundService() {
        val notification = createNotification()
        startForeground(NOTIFICATION_ID, notification)
        Log.i(TAG, "前台服务已启动")
    }
    
    /**
     * 启动后端服务
     */
    private fun startBackendService() {
        try {
            backendService?.let { service ->
                val serverUrl = settingsManager?.getServerUrl() ?: "ws://192.168.120.98:8080/resource/websocket/device"
                
                // 使用智能WakeLock确保启动过程不被中断
                smartWakeLockManager?.acquireWakeLock(
                    SmartWakeLockManager.WakeLockPriority.HIGH,
                    "StartBackendService",
                    30000L
                )
                
                service.initialize(serverUrl)
                service.start()
                Log.i(TAG, "后端服务已在前台服务中启动")
                
                // 启动成功后释放WakeLock
                scope.launch {
                    delay(5000) // 等待5秒确保连接稳定
                    smartWakeLockManager?.releaseWakeLock()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "启动后端服务失败: ${e.message}", e)
            smartWakeLockManager?.releaseWakeLock()
        }
    }
    
    /**
     * 停止后端服务
     */
    private fun stopBackendService() {
        try {
            backendService?.cleanup()
            Log.i(TAG, "后端服务已停止")
        } catch (e: Exception) {
            Log.e(TAG, "停止后端服务失败: ${e.message}", e)
        }
    }
    
    /**
     * 启动保活策略
     */
    private fun startKeepAliveStrategies() {
        try {
            Log.i(TAG, "启动保活策略")
            
            // 启动保活管理器
            keepAliveManager?.let { manager ->
                manager.initialize()
                manager.startKeepAlive()
            }
            
            Log.i(TAG, "保活策略已启动")
        } catch (e: Exception) {
            Log.e(TAG, "启动保活策略失败: ${e.message}", e)
        }
    }
    
    /**
     * 停止保活策略
     */
    private fun stopKeepAliveStrategies() {
        try {
            Log.i(TAG, "停止保活策略")
            keepAliveManager?.stopKeepAlive()
            smartWakeLockManager?.releaseWakeLock()
            Log.i(TAG, "保活策略已停止")
        } catch (e: Exception) {
            Log.e(TAG, "停止保活策略失败: ${e.message}", e)
        }
    }
    
    /**
     * 创建通知渠道
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "SMS Bot 后台服务通知"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    /**
     * 创建通知
     */
    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val deviceName = settingsManager?.getDeviceName() ?: "SMS Bot"
        val serverUrl = settingsManager?.getServerUrl() ?: "未配置"
        
        // 获取服务状态信息
        val runTime = if (startTime > 0) {
            val seconds = (System.currentTimeMillis() - startTime) / 1000
            when {
                seconds < 60 -> "${seconds}秒"
                seconds < 3600 -> "${seconds / 60}分钟"
                else -> "${seconds / 3600}小时${(seconds % 3600) / 60}分钟"
            }
        } else "启动中"
        
        val batteryLevel = getBatteryLevel()
        val batteryText = if (batteryLevel > 0) "电量: ${batteryLevel}%" else "电量: 未知"
        
        val keepAliveStatus = keepAliveManager?.keepAliveStats?.value?.activeStrategies ?: 0
        val statusText = "保活策略: ${keepAliveStatus}个活跃 | $batteryText"
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("$deviceName 运行中 ($runTime)")
            .setContentText(statusText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("WebSocket: $serverUrl\n$statusText\n重启次数: $restartCount")
            )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true) // 不可滑动删除
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
    
    /**
     * 启动系统状态监控
     */
    private fun startSystemMonitoring() {
        serviceMonitorTimer?.cancel()
        serviceMonitorTimer = Timer("ServiceMonitor", true)
        
        serviceMonitorTimer?.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                scope.launch {
                    try {
                        monitorSystemState()
                        updateNotification()
                        
                        // 每次监控时检查后端服务状态
                        checkBackendServiceHealth()
                        
                    } catch (e: Exception) {
                        Log.w(TAG, "系统状态监控异常: ${e.message}")
                    }
                }
            }
        }, 5000, 20000) // 5秒后开始，每20秒执行一次（增加频率）
    }
    
    /**
     * 检查后端服务健康状态
     */
    private fun checkBackendServiceHealth() {
        try {
            backendService?.let { service ->
                val status = service.serviceState.value
                
                // 如果后端服务停止或错误，尝试重启
                when (status) {
                    BackendService.ServiceState.STOPPED -> {
                        Log.w(TAG, "检测到后端服务已停止，尝试重启")
                        scope.launch {
                            delay(1000)
                            service.start()
                        }
                    }
                    BackendService.ServiceState.ERROR -> {
                        Log.w(TAG, "检测到后端服务错误，尝试重启")
                        scope.launch {
                            delay(2000)
                            service.restart()
                        }
                    }
                    else -> {
                        // 服务正常运行
                        Log.d(TAG, "后端服务状态正常: $status")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查后端服务健康状态失败: ${e.message}", e)
        }
    }
    
    /**
     * 监控系统状态
     */
    private suspend fun monitorSystemState() {
        try {
            val batteryLevel = getBatteryLevel()
            val isCharging = isDeviceCharging()
            val isDozeMode = isDeviceInDozeMode()
            
            // 更新智能WakeLock管理器的系统状态
            smartWakeLockManager?.updateSystemState(batteryLevel, isCharging, isDozeMode)
            
            // 记录状态变化
            if (batteryLevel != lastBatteryLevel && lastBatteryLevel != -1) {
                Log.d(TAG, "电池电量变化: ${lastBatteryLevel}% -> ${batteryLevel}%")
            }
            lastBatteryLevel = batteryLevel
            
            // 在低电量时请求智能WakeLock以保持连接稳定性
            if (batteryLevel <= 20 && isCharging) {
                smartWakeLockManager?.acquireWakeLock(
                    SmartWakeLockManager.WakeLockPriority.MEDIUM,
                    "LowBatteryKeepAlive",
                    60000L // 1分钟
                )
            }
            
        } catch (e: Exception) {
            Log.w(TAG, "监控系统状态失败: ${e.message}")
        }
    }
    
    /**
     * 更新通知显示
     */
    private fun updateNotification() {
        try {
            val notification = createNotification()
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "更新通知失败: ${e.message}")
        }
    }
    
    /**
     * 获取电池电量
     */
    private fun getBatteryLevel(): Int {
        return try {
            val batteryManager = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        } catch (e: Exception) {
            -1
        }
    }
    
    /**
     * 检查设备是否正在充电
     */
    private fun isDeviceCharging(): Boolean {
        return try {
            val batteryManager = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val status = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ?: -1
            status == BatteryManager.BATTERY_STATUS_CHARGING || 
            status == BatteryManager.BATTERY_STATUS_FULL
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * 检查设备是否处于Doze模式
     */
    private fun isDeviceInDozeMode(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                powerManager.isDeviceIdleMode
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * 获取服务统计信息
     */
    fun getServiceStats(): ServiceStats {
        val runTime = if (startTime > 0) {
            System.currentTimeMillis() - startTime
        } else 0L
        
        return ServiceStats(
            runTime = runTime,
            restartCount = restartCount,
            batteryLevel = getBatteryLevel(),
            isCharging = isDeviceCharging(),
            isDozeMode = isDeviceInDozeMode(),
            wakeLockStats = smartWakeLockManager?.getStatistics(),
            keepAliveStats = keepAliveManager?.keepAliveStats?.value,
            activeStrategiesCount = keepAliveManager?.keepAliveStats?.value?.activeStrategies ?: 0
        )
    }
    
    /**
     * 服务统计信息
     */
    data class ServiceStats(
        val runTime: Long, // 运行时长（毫秒）
        val restartCount: Int, // 重启次数
        val batteryLevel: Int, // 电池电量
        val isCharging: Boolean, // 是否充电中
        val isDozeMode: Boolean, // 是否处于Doze模式
        val wakeLockStats: SmartWakeLockManager.WakeLockStats?, // WakeLock统计
        val keepAliveStats: KeepAliveManager.KeepAliveStats?, // 保活统计
        val activeStrategiesCount: Int // 活跃保活策略数量
    )
}
