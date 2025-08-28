package com.example.smsbot.manager

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.*
import java.util.*

/**
 * 智能WakeLock管理器
 * 根据系统状态、网络连接和电池电量智能管理WakeLock的获取和释放
 * 避免过度消耗电量的同时保证关键操作的执行
 */
class SmartWakeLockManager(
    private val context: Context
) {

    companion object {
        private const val TAG = "SmartWakeLockManager"
        private const val WAKELOCK_TAG = "SMSBot:KeepAlive"
        private const val DEFAULT_TIMEOUT = 30 * 1000L // 30秒默认超时
        private const val MAX_WAKELOCK_TIME = 10 * 60 * 1000L // 最大10分钟
        private const val LOW_BATTERY_THRESHOLD = 15 // 低电量阈值15%
        private const val CRITICAL_BATTERY_THRESHOLD = 5 // 极低电量阈值5%
    }

    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeLockTimer: Timer? = null
    
    // 统计数据
    private var acquireCount = 0
    private var releaseCount = 0
    private var timeoutReleaseCount = 0
    private var totalHoldTime = 0L
    private var lastAcquireTime = 0L
    
    // 智能策略配置
    private var isLowBatteryMode = false
    private var isCriticalBatteryMode = false
    private var isDozeMode = false
    private var maxWakeLockDuration = MAX_WAKELOCK_TIME

    /**
     * 根据优先级智能获取WakeLock
     * @param priority 优先级 HIGH, MEDIUM, LOW
     * @param reason 获取原因，用于日志和调试
     * @param timeout 超时时间，-1表示使用默认超时
     */
    fun acquireWakeLock(
        priority: WakeLockPriority = WakeLockPriority.MEDIUM,
        reason: String = "Unknown",
        timeout: Long = DEFAULT_TIMEOUT
    ): Boolean {
        return try {
            // 检查是否应该获取WakeLock
            if (!shouldAcquireWakeLock(priority)) {
                Log.i(TAG, "智能策略阻止WakeLock获取: $reason (优先级: $priority)")
                return false
            }

            // 释放现有的WakeLock
            releaseWakeLock(false)

            // 根据电池状态调整超时时间
            val adjustedTimeout = calculateOptimalTimeout(timeout, priority)

            // 创建新的WakeLock
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKELOCK_TAG
            ).apply {
                setReferenceCounted(false)
                acquire(adjustedTimeout)
            }

            // 设置超时释放
            scheduleTimeoutRelease(adjustedTimeout)

            acquireCount++
            lastAcquireTime = System.currentTimeMillis()

            Log.i(TAG, "WakeLock已获取: $reason, 超时: ${adjustedTimeout}ms, 优先级: $priority")
            return true

        } catch (e: Exception) {
            Log.e(TAG, "获取WakeLock失败: ${e.message}", e)
            return false
        }
    }

    /**
     * 释放WakeLock
     * @param isManualRelease 是否手动释放（非超时释放）
     */
    fun releaseWakeLock(isManualRelease: Boolean = true) {
        try {
            wakeLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                    
                    // 更新统计
                    if (isManualRelease) {
                        releaseCount++
                    } else {
                        timeoutReleaseCount++
                    }
                    
                    if (lastAcquireTime > 0) {
                        totalHoldTime += System.currentTimeMillis() - lastAcquireTime
                    }

                    Log.d(TAG, "WakeLock已释放 (${if (isManualRelease) "手动" else "超时"})")
                }
            }
            
            wakeLock = null
            wakeLockTimer?.cancel()
            wakeLockTimer = null
            
        } catch (e: Exception) {
            Log.e(TAG, "释放WakeLock失败: ${e.message}", e)
        }
    }

    /**
     * 检查WakeLock是否持有
     */
    fun isWakeLockHeld(): Boolean {
        return wakeLock?.isHeld ?: false
    }

    /**
     * 更新系统状态信息，用于智能决策
     */
    fun updateSystemState(batteryLevel: Int, isCharging: Boolean, isDozeActive: Boolean) {
        val previousLowBattery = isLowBatteryMode
        val previousCriticalBattery = isCriticalBatteryMode
        
        isLowBatteryMode = !isCharging && batteryLevel <= LOW_BATTERY_THRESHOLD
        isCriticalBatteryMode = !isCharging && batteryLevel <= CRITICAL_BATTERY_THRESHOLD
        isDozeMode = isDozeActive

        // 根据电池状态调整最大WakeLock持续时间
        maxWakeLockDuration = when {
            isCriticalBatteryMode -> 10 * 1000L // 极低电量时最多10秒
            isLowBatteryMode -> 60 * 1000L // 低电量时最多1分钟
            else -> MAX_WAKELOCK_TIME // 正常情况10分钟
        }

        // 如果电池状态发生变化，记录日志
        if (previousLowBattery != isLowBatteryMode || previousCriticalBattery != isCriticalBatteryMode) {
            Log.i(TAG, "电池状态更新: 电量${batteryLevel}%, 充电中: $isCharging, " +
                      "低电量模式: $isLowBatteryMode, 极低电量模式: $isCriticalBatteryMode")
            
            // 如果进入极低电量模式，立即释放现有WakeLock
            if (isCriticalBatteryMode && isWakeLockHeld()) {
                Log.w(TAG, "进入极低电量模式，释放现有WakeLock")
                releaseWakeLock()
            }
        }
    }

    /**
     * 检查是否应该获取WakeLock
     */
    private fun shouldAcquireWakeLock(priority: WakeLockPriority): Boolean {
        // 极低电量时只允许高优先级任务
        if (isCriticalBatteryMode && priority != WakeLockPriority.HIGH) {
            return false
        }

        // 低电量时不允许低优先级任务
        if (isLowBatteryMode && priority == WakeLockPriority.LOW) {
            return false
        }

        // Doze模式下限制WakeLock获取
        if (isDozeMode && priority == WakeLockPriority.LOW) {
            return false
        }

        return true
    }

    /**
     * 计算最优的超时时间
     */
    private fun calculateOptimalTimeout(requestedTimeout: Long, priority: WakeLockPriority): Long {
        var timeout = if (requestedTimeout > 0) requestedTimeout else DEFAULT_TIMEOUT

        // 根据优先级调整
        timeout = when (priority) {
            WakeLockPriority.HIGH -> minOf(timeout, maxWakeLockDuration)
            WakeLockPriority.MEDIUM -> minOf(timeout, maxWakeLockDuration / 2)
            WakeLockPriority.LOW -> minOf(timeout, maxWakeLockDuration / 4)
        }

        // 电池状态限制
        if (isCriticalBatteryMode) {
            timeout = minOf(timeout, 10 * 1000L) // 最多10秒
        } else if (isLowBatteryMode) {
            timeout = minOf(timeout, 60 * 1000L) // 最多1分钟
        }

        return timeout
    }

    /**
     * 安排超时释放
     */
    private fun scheduleTimeoutRelease(timeout: Long) {
        wakeLockTimer?.cancel()
        wakeLockTimer = Timer("WakeLockTimeout", true)
        
        wakeLockTimer?.schedule(object : TimerTask() {
            override fun run() {
                scope.launch {
                    if (isWakeLockHeld()) {
                        Log.i(TAG, "WakeLock超时释放")
                        releaseWakeLock(false)
                    }
                }
            }
        }, timeout)
    }

    /**
     * 清理资源
     */
    fun cleanup() {
        scope.cancel()
        releaseWakeLock()
        Log.i(TAG, "SmartWakeLockManager已清理")
    }

    /**
     * 获取WakeLock使用统计
     */
    fun getStatistics(): WakeLockStats {
        val currentHoldTime = if (isWakeLockHeld() && lastAcquireTime > 0) {
            System.currentTimeMillis() - lastAcquireTime
        } else 0L

        return WakeLockStats(
            acquireCount = acquireCount,
            releaseCount = releaseCount,
            timeoutReleaseCount = timeoutReleaseCount,
            totalHoldTime = totalHoldTime + currentHoldTime,
            averageHoldTime = if (releaseCount > 0) totalHoldTime / releaseCount else 0L,
            isCurrentlyHeld = isWakeLockHeld(),
            currentHoldTime = currentHoldTime,
            isLowBatteryMode = isLowBatteryMode,
            isCriticalBatteryMode = isCriticalBatteryMode,
            maxWakeLockDuration = maxWakeLockDuration
        )
    }

    // ==================== 枚举和数据类定义 ====================

    /**
     * WakeLock优先级
     */
    enum class WakeLockPriority {
        HIGH,    // 高优先级：关键操作（网络连接、重要消息发送）
        MEDIUM,  // 中优先级：常规保活操作
        LOW      // 低优先级：后台维护任务
    }

    /**
     * WakeLock使用统计
     */
    data class WakeLockStats(
        val acquireCount: Int,
        val releaseCount: Int,
        val timeoutReleaseCount: Int,
        val totalHoldTime: Long, // 总持有时间（毫秒）
        val averageHoldTime: Long, // 平均持有时间（毫秒）
        val isCurrentlyHeld: Boolean,
        val currentHoldTime: Long, // 当前持有时间（毫秒）
        val isLowBatteryMode: Boolean,
        val isCriticalBatteryMode: Boolean,
        val maxWakeLockDuration: Long
    )
}