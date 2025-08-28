package com.example.smsbot.manager

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import java.util.*

/**
 * 音频焦点保活策略 (Android 8.0+)
 * 通过定期请求和释放音频焦点来保持应用活跃状态
 */
@RequiresApi(Build.VERSION_CODES.O)
class AudioFocusKeepAlive(private val context: Context) : KeepAliveManager.KeepAliveStrategy {
    
    companion object {
        private const val TAG = "AudioFocusKeepAlive"
        private const val REQUEST_INTERVAL = 8 * 60 * 1000L // 8分钟间隔
        private const val FOCUS_HOLD_DURATION = 1000L // 持有焦点1秒
    }
    
    override val name: String = "AudioFocus"
    override val isLowPower: Boolean = true // 音频焦点请求耗电很低
    
    private var timer: Timer? = null
    private var isRunning = false
    private var lastActiveTime = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    
    // 音频管理器
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    
    // 音频焦点请求统计
    private var focusRequestCount = 0
    private var focusGrantedCount = 0
    private var focusFailedCount = 0
    
    override fun start(): Boolean {
        if (isRunning) {
            Log.w(TAG, "音频焦点保活策略已在运行")
            return true
        }
        
        try {
            Log.i(TAG, "启动音频焦点保活策略")
            
            timer = Timer("AudioFocusKeepAlive", true)
            timer?.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    requestAudioFocusBriefly()
                }
            }, 3000, REQUEST_INTERVAL) // 3秒后开始，每8分钟执行一次
            
            isRunning = true
            lastActiveTime = System.currentTimeMillis()
            
            Log.i(TAG, "音频焦点保活策略已启动，请求间隔: ${REQUEST_INTERVAL / 1000}秒")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "启动音频焦点保活策略失败: ${e.message}", e)
            return false
        }
    }
    
    override fun stop() {
        if (!isRunning) {
            Log.w(TAG, "音频焦点保活策略未在运行")
            return
        }
        
        Log.i(TAG, "停止音频焦点保活策略")
        
        try {
            timer?.cancel()
            timer = null
            isRunning = false
            
            Log.i(TAG, "音频焦点保活策略已停止，统计: 请求${focusRequestCount}次, 成功${focusGrantedCount}次, 失败${focusFailedCount}次")
        } catch (e: Exception) {
            Log.e(TAG, "停止音频焦点保活策略失败: ${e.message}", e)
        }
    }
    
    override fun isActive(): Boolean {
        return isRunning && timer != null
    }
    
    override fun getLastActiveTime(): Long {
        return lastActiveTime
    }
    
    /**
     * 请求短暂的音频焦点
     */
    private fun requestAudioFocusBriefly() {
        try {
            focusRequestCount++
            
            // 创建音频焦点请求
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setOnAudioFocusChangeListener { focusChange ->
                    when (focusChange) {
                        AudioManager.AUDIOFOCUS_GAIN -> {
                            Log.v(TAG, "获得音频焦点")
                        }
                        AudioManager.AUDIOFOCUS_LOSS -> {
                            Log.v(TAG, "失去音频焦点")
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                            Log.v(TAG, "临时失去音频焦点")
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                            Log.v(TAG, "临时失去音频焦点(可降低音量)")
                        }
                    }
                }
                .build()
            
            // 请求音频焦点
            val result = audioManager.requestAudioFocus(focusRequest)
            
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusGrantedCount++
                lastActiveTime = System.currentTimeMillis()
                
                Log.v(TAG, "音频焦点请求成功")
                
                // 1秒后主动释放焦点
                mainHandler.postDelayed({
                    try {
                        audioManager.abandonAudioFocusRequest(focusRequest)
                        Log.v(TAG, "音频焦点已释放")
                    } catch (e: Exception) {
                        Log.w(TAG, "释放音频焦点失败: ${e.message}")
                    }
                }, FOCUS_HOLD_DURATION)
                
            } else {
                focusFailedCount++
                Log.w(TAG, "音频焦点请求失败: $result")
            }
            
        } catch (e: Exception) {
            focusFailedCount++
            Log.e(TAG, "请求音频焦点异常: ${e.message}", e)
        }
    }
    
    
    /**
     * 获取音频焦点保活统计信息
     */
    fun getStatistics(): AudioFocusKeepAliveStats {
        return AudioFocusKeepAliveStats(
            focusRequestCount = focusRequestCount,
            focusGrantedCount = focusGrantedCount,
            focusFailedCount = focusFailedCount,
            successRate = if (focusRequestCount > 0) {
                (focusGrantedCount.toDouble() / focusRequestCount * 100).toInt()
            } else 0,
            isActive = isActive(),
            lastActiveTime = lastActiveTime
        )
    }
    
    /**
     * 音频焦点保活统计信息
     */
    data class AudioFocusKeepAliveStats(
        val focusRequestCount: Int,
        val focusGrantedCount: Int,
        val focusFailedCount: Int,
        val successRate: Int, // 成功率百分比
        val isActive: Boolean,
        val lastActiveTime: Long
    )
}