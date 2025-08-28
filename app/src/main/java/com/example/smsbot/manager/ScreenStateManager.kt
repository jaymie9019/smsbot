package com.example.smsbot.manager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import com.example.smsbot.network.WebSocketManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * 屏幕状态监听管理器
 * 监听屏幕开关和锁屏状态，优化WebSocket连接策略
 */
class ScreenStateManager(
    private val context: Context,
    private val webSocketManager: WebSocketManager
) {
    
    companion object {
        private const val TAG = "ScreenStateManager"
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var screenStateReceiver: BroadcastReceiver? = null
    private var isRegistered = false
    
    /**
     * 启动屏幕状态监听
     */
    fun startMonitoring() {
        if (isRegistered) {
            Log.w(TAG, "屏幕状态监听已启动，跳过重复注册")
            return
        }
        
        screenStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        Log.i(TAG, "屏幕点亮")
                        handleScreenOn()
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        Log.i(TAG, "屏幕关闭")
                        handleScreenOff()
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        Log.i(TAG, "用户解锁")
                        handleUserPresent()
                    }
                }
            }
        }
        
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF) 
            addAction(Intent.ACTION_USER_PRESENT)
        }
        
        try {
            context.registerReceiver(screenStateReceiver, filter)
            isRegistered = true
            Log.i(TAG, "屏幕状态监听已启动")
            
            // 初始化时检查当前屏幕状态
            checkInitialScreenState()
            
        } catch (e: Exception) {
            Log.e(TAG, "启动屏幕状态监听失败: ${e.message}", e)
        }
    }
    
    /**
     * 停止屏幕状态监听
     */
    fun stopMonitoring() {
        if (!isRegistered) {
            return
        }
        
        screenStateReceiver?.let { receiver ->
            try {
                context.unregisterReceiver(receiver)
                isRegistered = false
                Log.i(TAG, "屏幕状态监听已停止")
            } catch (e: Exception) {
                Log.e(TAG, "停止屏幕状态监听失败: ${e.message}", e)
            }
        }
    }
    
    /**
     * 检查初始屏幕状态
     */
    private fun checkInitialScreenState() {
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val isScreenOn = powerManager.isInteractive
            
            Log.d(TAG, "初始屏幕状态: ${if (isScreenOn) "开启" else "关闭"}")
            
            if (isScreenOn) {
                webSocketManager.setScreenState(WebSocketManager.ScreenState.ON)
            } else {
                webSocketManager.setScreenState(WebSocketManager.ScreenState.OFF)
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查初始屏幕状态失败: ${e.message}", e)
        }
    }
    
    /**
     * 处理屏幕点亮事件
     */
    private fun handleScreenOn() {
        try {
            webSocketManager.setScreenState(WebSocketManager.ScreenState.ON)
            
            // 可以在这里添加其他屏幕点亮时的处理逻辑
            // 例如：检查是否需要重连、更新心跳频率等
            
        } catch (e: Exception) {
            Log.e(TAG, "处理屏幕点亮事件失败: ${e.message}", e)
        }
    }
    
    /**
     * 处理屏幕关闭事件
     */
    private fun handleScreenOff() {
        try {
            webSocketManager.setScreenState(WebSocketManager.ScreenState.OFF)
            
            // 屏幕关闭时的额外处理
            Log.d(TAG, "屏幕关闭，WebSocket将采用保守策略")
            
        } catch (e: Exception) {
            Log.e(TAG, "处理屏幕关闭事件失败: ${e.message}", e)
        }
    }
    
    /**
     * 处理用户解锁事件
     */
    private fun handleUserPresent() {
        try {
            webSocketManager.setScreenState(WebSocketManager.ScreenState.ON)
            
            // 用户解锁时的额外处理
            Log.d(TAG, "用户解锁，WebSocket恢复正常策略")
            
        } catch (e: Exception) {
            Log.e(TAG, "处理用户解锁事件失败: ${e.message}", e)
        }
    }
    
    /**
     * 获取当前屏幕状态
     */
    fun getCurrentScreenState(): WebSocketManager.ScreenState {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (powerManager.isInteractive) {
                WebSocketManager.ScreenState.ON
            } else {
                WebSocketManager.ScreenState.OFF
            }
        } catch (e: Exception) {
            Log.e(TAG, "获取屏幕状态失败: ${e.message}", e)
            WebSocketManager.ScreenState.ON // 默认返回开启状态
        }
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理屏幕状态管理器资源")
        stopMonitoring()
        scope.cancel()
    }
}