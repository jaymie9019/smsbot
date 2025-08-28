package com.example.smsbot.manager

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import java.util.*

/**
 * 系统API保活策略
 * 通过定期调用系统服务API来保持应用活跃状态
 */
class SystemApiKeepAlive(private val context: Context) : KeepAliveManager.KeepAliveStrategy {
    
    companion object {
        private const val TAG = "SystemApiKeepAlive"
        private const val CHECK_INTERVAL = 7 * 60 * 1000L // 7分钟间隔
    }
    
    override val name: String = "SystemAPI"
    override val isLowPower: Boolean = true // 系统API调用耗电较低
    
    private var timer: Timer? = null
    private var isRunning = false
    private var lastActiveTime = 0L
    
    // 系统服务引用
    private val batteryManager by lazy { 
        context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    }
    private val activityManager by lazy { 
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    }
    
    override fun start(): Boolean {
        if (isRunning) {
            Log.w(TAG, "系统API保活策略已在运行")
            return true
        }
        
        try {
            Log.i(TAG, "启动系统API保活策略")
            
            timer = Timer("SystemApiKeepAlive", true)
            timer?.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    performSystemQueries()
                }
            }, 1000, CHECK_INTERVAL) // 1秒后开始，每7分钟执行一次
            
            isRunning = true
            lastActiveTime = System.currentTimeMillis()
            
            Log.i(TAG, "系统API保活策略已启动，检查间隔: ${CHECK_INTERVAL / 1000}秒")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "启动系统API保活策略失败: ${e.message}", e)
            return false
        }
    }
    
    override fun stop() {
        if (!isRunning) {
            Log.w(TAG, "系统API保活策略未在运行")
            return
        }
        
        Log.i(TAG, "停止系统API保活策略")
        
        try {
            timer?.cancel()
            timer = null
            isRunning = false
            
            Log.i(TAG, "系统API保活策略已停止")
        } catch (e: Exception) {
            Log.e(TAG, "停止系统API保活策略失败: ${e.message}", e)
        }
    }
    
    override fun isActive(): Boolean {
        return isRunning && timer != null
    }
    
    override fun getLastActiveTime(): Long {
        return lastActiveTime
    }
    
    /**
     * 执行系统查询操作
     */
    private fun performSystemQueries() {
        try {
            val startTime = System.currentTimeMillis()
            
            // 1. 查询电池状态
            val batteryInfo = queryBatteryStatus()
            
            // 2. 查询内存使用情况
            val memoryInfo = queryMemoryUsage()
            
            // 3. 查询存储空间
            val storageInfo = queryStorageSpace()
            
            // 4. 查询运行时间
            val uptimeInfo = querySystemUptime()
            
            // 5. 查询进程信息
            val processInfo = queryProcessInfo()
            
            val queryTime = System.currentTimeMillis() - startTime
            lastActiveTime = System.currentTimeMillis()
            
            Log.d(TAG, "系统查询完成，耗时: ${queryTime}ms")
            Log.v(TAG, "查询结果 - 电池: ${batteryInfo.level}%, 内存: ${memoryInfo.availMB}MB, " +
                      "存储: ${storageInfo.availGB}GB, 运行: ${uptimeInfo.hours}小时, 进程: ${processInfo.count}")
            
        } catch (e: Exception) {
            Log.e(TAG, "执行系统查询失败: ${e.message}", e)
        }
    }
    
    /**
     * 查询电池状态
     */
    private fun queryBatteryStatus(): BatteryInfo {
        return try {
            val level = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val status = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ?: -1
            val health = -1 // BATTERY_PROPERTY_HEALTH不存在，使用默认值
            val temperature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: -1
            } else -1
            
            BatteryInfo(level, status, health, temperature)
        } catch (e: Exception) {
            Log.w(TAG, "查询电池状态失败: ${e.message}")
            BatteryInfo()
        }
    }
    
    /**
     * 查询内存使用情况
     */
    private fun queryMemoryUsage(): MemoryInfo {
        return try {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memoryInfo)
            
            val totalMB = memoryInfo.totalMem / (1024 * 1024)
            val availMB = memoryInfo.availMem / (1024 * 1024)
            val usedMB = totalMB - availMB
            val isLowMemory = memoryInfo.lowMemory
            
            MemoryInfo(totalMB, availMB, usedMB, isLowMemory)
        } catch (e: Exception) {
            Log.w(TAG, "查询内存使用失败: ${e.message}")
            MemoryInfo()
        }
    }
    
    /**
     * 查询存储空间
     */
    private fun queryStorageSpace(): StorageInfo {
        return try {
            val statFs = StatFs(Environment.getDataDirectory().path)
            val totalGB = statFs.totalBytes / (1024 * 1024 * 1024)
            val availGB = statFs.availableBytes / (1024 * 1024 * 1024)
            val usedGB = totalGB - availGB
            
            StorageInfo(totalGB, availGB, usedGB)
        } catch (e: Exception) {
            Log.w(TAG, "查询存储空间失败: ${e.message}")
            StorageInfo()
        }
    }
    
    /**
     * 查询系统运行时间
     */
    private fun querySystemUptime(): UptimeInfo {
        return try {
            val uptimeMillis = android.os.SystemClock.uptimeMillis()
            val hours = uptimeMillis / (1000 * 60 * 60)
            val minutes = (uptimeMillis % (1000 * 60 * 60)) / (1000 * 60)
            
            UptimeInfo(uptimeMillis, hours, minutes)
        } catch (e: Exception) {
            Log.w(TAG, "查询系统运行时间失败: ${e.message}")
            UptimeInfo()
        }
    }
    
    /**
     * 查询进程信息
     */
    private fun queryProcessInfo(): ProcessInfo {
        return try {
            val processes = activityManager?.runningAppProcesses ?: emptyList()
            val count = processes.size
            val myPid = android.os.Process.myPid()
            val myProcess = processes.find { it.pid == myPid }
            
            ProcessInfo(
                count = count,
                myPid = myPid,
                importance = myProcess?.importance ?: -1,
                processName = myProcess?.processName ?: "unknown"
            )
        } catch (e: Exception) {
            Log.w(TAG, "查询进程信息失败: ${e.message}")
            ProcessInfo()
        }
    }
    
    // ==================== 数据类定义 ====================
    
    /**
     * 电池信息
     */
    data class BatteryInfo(
        val level: Int = -1,
        val status: Int = -1,
        val health: Int = -1,
        val temperature: Int = -1
    )
    
    /**
     * 内存信息
     */
    data class MemoryInfo(
        val totalMB: Long = 0,
        val availMB: Long = 0,
        val usedMB: Long = 0,
        val isLowMemory: Boolean = false
    )
    
    /**
     * 存储信息
     */
    data class StorageInfo(
        val totalGB: Long = 0,
        val availGB: Long = 0,
        val usedGB: Long = 0
    )
    
    /**
     * 系统运行时间信息
     */
    data class UptimeInfo(
        val uptimeMillis: Long = 0,
        val hours: Long = 0,
        val minutes: Long = 0
    )
    
    /**
     * 进程信息
     */
    data class ProcessInfo(
        val count: Int = 0,
        val myPid: Int = 0,
        val importance: Int = -1,
        val processName: String = "unknown"
    )
}