package com.example.smsbot.manager

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.smsbot.network.WebSocketManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Doze模式和电池优化管理器
 * 处理Android系统的省电优化，确保应用在Doze模式下正常工作
 */
class DozeOptimizationManager(
    private val context: Context,
    private val webSocketManager: WebSocketManager? = null
) {
    
    companion object {
        private const val TAG = "DozeOptimizationManager"
        private const val DOZE_CHECK_INTERVAL = 30_000L // 30秒检查一次Doze状态
    }
    
    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var isMonitoring = false
    private var lastDozeState = false
    
    /**
     * 启动Doze模式监控
     */
    fun startMonitoring() {
        if (isMonitoring) {
            Log.w(TAG, "Doze模式监控已启动")
            return
        }
        
        isMonitoring = true
        Log.i(TAG, "启动Doze模式监控")
        
        // 定期检查Doze状态
        scope.launch {
            while (isMonitoring) {
                checkDozeState()
                delay(DOZE_CHECK_INTERVAL)
            }
        }
        
        // 初始检查
        checkDozeState()
    }
    
    /**
     * 停止Doze模式监控
     */
    fun stopMonitoring() {
        if (!isMonitoring) {
            return
        }
        
        isMonitoring = false
        Log.i(TAG, "Doze模式监控已停止")
    }
    
    /**
     * 检查Doze状态
     */
    private fun checkDozeState() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val isInDozeMode = powerManager.isDeviceIdleMode
                
                if (isInDozeMode != lastDozeState) {
                    lastDozeState = isInDozeMode
                    Log.i(TAG, "Doze状态变化: ${if (isInDozeMode) "进入" else "退出"}Doze模式")
                    
                    handleDozeStateChange(isInDozeMode)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查Doze状态失败: ${e.message}", e)
        }
    }
    
    /**
     * 处理Doze状态变化
     */
    private fun handleDozeStateChange(isInDozeMode: Boolean) {
        if (isInDozeMode) {
            // 进入Doze模式
            Log.i(TAG, "设备进入Doze模式，调整连接策略")
            webSocketManager?.let { manager ->
                // 在Doze模式下发送一次立即心跳，确保连接状态
                scope.launch {
                    manager.setScreenState(WebSocketManager.ScreenState.OFF)
                }
            }
        } else {
            // 退出Doze模式
            Log.i(TAG, "设备退出Doze模式，恢复正常策略")
            webSocketManager?.let { manager ->
                scope.launch {
                    // 退出Doze模式时检查连接状态，必要时重连
                    delay(2000) // 等待2秒让系统稳定
                    manager.setScreenState(WebSocketManager.ScreenState.ON)
                }
            }
        }
    }
    
    /**
     * 检查是否已添加到电池白名单
     */
    fun isIgnoringBatteryOptimizations(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                powerManager.isIgnoringBatteryOptimizations(context.packageName)
            } catch (e: Exception) {
                Log.e(TAG, "检查电池优化白名单失败: ${e.message}", e)
                false
            }
        } else {
            true // Android 6.0以下没有电池优化
        }
    }
    
    /**
     * 请求添加到电池优化白名单
     */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !isIgnoringBatteryOptimizations()) {
            try {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "创建电池优化白名单请求失败: ${e.message}", e)
                null
            }
        } else {
            null
        }
    }

    /**
     * 获取设备省电模式状态
     */
    fun isPowerSaveMode(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                powerManager.isPowerSaveMode
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "获取省电模式状态失败: ${e.message}", e)
            false
        }
    }

    /**
     * 获取Doze模式状态
     */
    fun isInDozeMode(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager.isDeviceIdleMode
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "获取Doze模式状态失败: ${e.message}", e)
            false
        }
    }

    /**
     * 获取设备交互状态
     */
    fun isInteractive(): Boolean {
        return try {
            powerManager.isInteractive
        } catch (e: Exception) {
            Log.e(TAG, "获取交互状态失败: ${e.message}", e)
            true // 默认返回交互状态
        }
    }

    /**
     * 获取优化建议
     */
    fun getOptimizationSuggestions(): List<String> {
        val suggestions = mutableListOf<String>()

        if (!isIgnoringBatteryOptimizations()) {
            suggestions.add("建议将应用添加到电池优化白名单")
        }

        if (isPowerSaveMode()) {
            suggestions.add("设备当前处于省电模式，可能影响后台运行")
        }

        if (isInDozeMode()) {
            suggestions.add("设备当前处于Doze模式，网络活动受限")
        }

        if (suggestions.isEmpty()) {
            suggestions.add("当前电源配置良好")
        }

        return suggestions
    }

    /**
     * 获取状态摘要
     */
    fun getStatusSummary(): DozeOptimizationStatus {
        return DozeOptimizationStatus(
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations(),
            isPowerSaveMode = isPowerSaveMode(),
            isInDozeMode = isInDozeMode(),
            isInteractive = isInteractive(),
            suggestions = getOptimizationSuggestions()
        )
    }

    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理Doze优化管理器资源")
        stopMonitoring()
        scope.cancel()
    }

    /**
     * Doze优化状态数据类
     */
    data class DozeOptimizationStatus(
        val isIgnoringBatteryOptimizations: Boolean,
        val isPowerSaveMode: Boolean,
        val isInDozeMode: Boolean,
        val isInteractive: Boolean,
        val suggestions: List<String>
    )
}