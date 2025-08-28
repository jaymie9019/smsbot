package com.example.smsbot.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.smsbot.manager.KeepAliveManager
import com.example.smsbot.manager.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 保活任务服务
 * 作为前台服务的备份保活机制，通过JobScheduler定期执行保活任务
 * 适用于Android 5.0+系统
 */
@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
class KeepAliveJobService : JobService() {

    companion object {
        private const val TAG = "KeepAliveJobService"
        private const val JOB_ID = 2001
        private const val JOB_INTERVAL_POWER_SUFFICIENT = 10 * 60 * 1000L // 电量充足时10分钟间隔
        private const val JOB_INTERVAL_NORMAL = 15 * 60 * 1000L // 正常15分钟间隔
        private const val JOB_FLEX_TIME = 3 * 60 * 1000L // 3分钟灵活时间

        /**
         * 调度保活任务
         * 根据电量状态调整任务间隔
         */
        fun scheduleJob(context: Context, powerSufficient: Boolean = true): Boolean {
            return try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                val componentName = ComponentName(context, KeepAliveJobService::class.java)
                
                // 根据电量状态选择间隔
                val interval = if (powerSufficient) JOB_INTERVAL_POWER_SUFFICIENT else JOB_INTERVAL_NORMAL
                
                val jobInfo = JobInfo.Builder(JOB_ID, componentName).apply {
                    // 基本配置
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        setPeriodic(interval, JOB_FLEX_TIME) // 周期性任务，带灵活时间
                    } else {
                        setPeriodic(interval) // 简单周期性任务
                    }
                    
                    // 网络条件
                    setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE) // 不需要特定网络
                    
                    // 设备条件
                    setRequiresCharging(false) // 不需要充电
                    setRequiresDeviceIdle(false) // 不需要设备空闲
                    
                    // 持久化配置
                    setPersisted(true) // 重启后保持
                    
                    // Android 8.0+ 配置
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRequiresBatteryNotLow(!powerSufficient) // 电量充足时不检查电量
                        setRequiresStorageNotLow(false) // 不需要存储空间充足
                    }
                    
                    // Android 9.0+ 配置
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        setEstimatedNetworkBytes(1024, 1024) // 预估网络使用量很小
                        // setImportantWhileForeground 已废弃，移除调用
                    }
                }.build()

                val result = jobScheduler.schedule(jobInfo)
                if (result == JobScheduler.RESULT_SUCCESS) {
                    Log.i(TAG, "保活任务调度成功 (电量充足模式: $powerSufficient, 间隔: ${interval}ms)")
                    true
                } else {
                    Log.w(TAG, "保活任务调度失败")
                    false
                }
            } catch (e: Exception) {
                Log.e(TAG, "调度保活任务失败: ${e.message}", e)
                false
            }
        }

        /**
         * 取消保活任务
         */
        fun cancelJob(context: Context) {
            try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                jobScheduler.cancel(JOB_ID)
                Log.i(TAG, "保活任务已取消")
            } catch (e: Exception) {
                Log.e(TAG, "取消保活任务失败: ${e.message}", e)
            }
        }

        /**
         * 检查任务是否已调度
         */
        fun isJobScheduled(context: Context): Boolean {
            return try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                val pendingJobs = jobScheduler.allPendingJobs
                pendingJobs.any { it.id == JOB_ID }
            } catch (e: Exception) {
                Log.e(TAG, "检查任务状态失败: ${e.message}", e)
                false
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var keepAliveManager: KeepAliveManager? = null
    private var settingsManager: SettingsManager? = null
    
    // 任务统计
    private var jobExecutionCount = 0
    private var jobSuccessCount = 0
    private var jobFailureCount = 0
    private var lastExecutionTime = 0L

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "KeepAliveJobService创建")
        
        try {
            settingsManager = SettingsManager(this)
            keepAliveManager = KeepAliveManager(this)
            
            Log.i(TAG, "KeepAliveJobService初始化完成")
        } catch (e: Exception) {
            Log.e(TAG, "KeepAliveJobService初始化失败: ${e.message}", e)
        }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        Log.i(TAG, "保活任务开始执行")
        
        jobExecutionCount++
        lastExecutionTime = System.currentTimeMillis()
        
        // 在协程中执行任务
        scope.launch {
            try {
                val success = executeKeepAliveTask()
                
                if (success) {
                    jobSuccessCount++
                } else {
                    jobFailureCount++
                }
                
                Log.i(TAG, "保活任务执行完成, 成功: $success")
                
                // 通知系统任务完成
                jobFinished(params, false) // false表示不需要重新调度
                
            } catch (e: Exception) {
                jobFailureCount++
                Log.e(TAG, "保活任务执行异常: ${e.message}", e)
                
                // 发生异常时请求重新调度
                jobFinished(params, true)
            }
        }
        
        // 返回true表示任务需要在后台继续执行
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        Log.i(TAG, "保活任务被停止")
        
        // 取消正在执行的协程
        scope.cancel()
        
        // 返回true表示需要重新调度任务
        return true
    }

    override fun onDestroy() {
        Log.i(TAG, "KeepAliveJobService销毁")
        
        scope.cancel()
        keepAliveManager?.cleanup()
        
        val successRate = if (jobExecutionCount > 0) {
            (jobSuccessCount.toDouble() / jobExecutionCount * 100).toInt()
        } else 0
        
        Log.i(TAG, "任务统计: 执行${jobExecutionCount}次, 成功${jobSuccessCount}次, " +
                   "失败${jobFailureCount}次, 成功率${successRate}%")
        
        super.onDestroy()
    }

    /**
     * 执行保活任务
     */
    private suspend fun executeKeepAliveTask(): Boolean {
        return try {
            Log.d(TAG, "开始执行保活任务")
            
            // 1. 检查前台服务状态
            val foregroundServiceStatus = checkForegroundServiceStatus()
            
            // 2. 如果前台服务未运行，尝试启动
            if (!foregroundServiceStatus) {
                Log.w(TAG, "前台服务未运行，尝试启动")
                startForegroundService()
            }
            
            // 3. 执行轻量级保活操作
            performLightweightKeepAlive()
            
            // 4. 检查WebSocket连接状态（如果有需要）
            checkWebSocketConnection()
            
            // 5. 更新统计信息
            updateJobStatistics()
            
            Log.d(TAG, "保活任务执行完成")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "执行保活任务失败: ${e.message}", e)
            false
        }
    }

    /**
     * 检查前台服务状态
     */
    private fun checkForegroundServiceStatus(): Boolean {
        return try {
            val prefs = getSharedPreferences("smsbot_settings", Context.MODE_PRIVATE)
            val isServiceRunning = prefs.getBoolean("foreground_service_running", false)
            
            Log.d(TAG, "前台服务状态检查: $isServiceRunning")
            isServiceRunning
            
        } catch (e: Exception) {
            Log.w(TAG, "检查前台服务状态失败: ${e.message}")
            false
        }
    }

    /**
     * 启动前台服务
     */
    private fun startForegroundService() {
        try {
            Log.i(TAG, "从JobService启动前台服务")
            SMSBotForegroundService.startService(this)
            
            // 标记服务已启动
            val prefs = getSharedPreferences("smsbot_settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("foreground_service_running", true).apply()
            
        } catch (e: Exception) {
            Log.e(TAG, "启动前台服务失败: ${e.message}", e)
        }
    }

    /**
     * 执行轻量级保活操作
     */
    private suspend fun performLightweightKeepAlive() {
        try {
            Log.d(TAG, "执行轻量级保活操作")
            
            // 初始化并启动保活管理器（如果需要）
            keepAliveManager?.let { manager ->
                if (!manager.isActive.value) {
                    manager.initialize()
                    manager.startKeepAlive()
                    Log.d(TAG, "保活管理器已启动")
                }
            }
            
            // 可以在这里添加其他轻量级的保活操作
            // 例如：写入日志文件、更新SharedPreferences等
            
        } catch (e: Exception) {
            Log.e(TAG, "执行轻量级保活操作失败: ${e.message}", e)
        }
    }

    /**
     * 检查WebSocket连接状态
     */
    private fun checkWebSocketConnection() {
        try {
            // 这里可以检查WebSocket连接状态
            // 如果连接断开，可以尝试重连或通知前台服务
            
            Log.d(TAG, "检查WebSocket连接状态")
            
            // 简单实现：检查最后一次连接时间
            val prefs = getSharedPreferences("smsbot_settings", Context.MODE_PRIVATE)
            val lastConnectionTime = prefs.getLong("last_websocket_connection", 0L)
            val currentTime = System.currentTimeMillis()
            val timeSinceLastConnection = currentTime - lastConnectionTime
            
            if (timeSinceLastConnection > 30 * 60 * 1000L) { // 30分钟未连接
                Log.w(TAG, "WebSocket长时间未连接，可能需要重启服务")
                // 这里可以发送广播或其他方式通知需要重连
            }
            
        } catch (e: Exception) {
            Log.w(TAG, "检查WebSocket连接状态失败: ${e.message}")
        }
    }

    /**
     * 更新任务统计信息
     */
    private fun updateJobStatistics() {
        try {
            val prefs = getSharedPreferences("smsbot_settings", Context.MODE_PRIVATE)
            prefs.edit().apply {
                putInt("job_execution_count", jobExecutionCount)
                putInt("job_success_count", jobSuccessCount)
                putInt("job_failure_count", jobFailureCount)
                putLong("last_job_execution_time", lastExecutionTime)
                apply()
            }
        } catch (e: Exception) {
            Log.w(TAG, "更新任务统计信息失败: ${e.message}")
        }
    }

    /**
     * 获取任务统计信息
     */
    fun getJobStatistics(): JobStatistics {
        return JobStatistics(
            jobExecutionCount = jobExecutionCount,
            jobSuccessCount = jobSuccessCount,
            jobFailureCount = jobFailureCount,
            successRate = if (jobExecutionCount > 0) {
                (jobSuccessCount.toDouble() / jobExecutionCount * 100).toInt()
            } else 0,
            lastExecutionTime = lastExecutionTime,
            isScheduled = isJobScheduled(this)
        )
    }

    /**
     * 任务统计信息
     */
    data class JobStatistics(
        val jobExecutionCount: Int,
        val jobSuccessCount: Int,
        val jobFailureCount: Int,
        val successRate: Int, // 成功率百分比
        val lastExecutionTime: Long,
        val isScheduled: Boolean // 是否已调度
    )
}