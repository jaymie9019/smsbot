package com.example.smsbot.manager

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import java.util.*

/**
 * 传感器保活策略 (Android 8.0以下)
 * 通过定期注册和注销传感器监听来保持应用活跃状态
 * 主要用于较老的Android版本
 */
class SensorKeepAlive(private val context: Context) : KeepAliveManager.KeepAliveStrategy {
    
    companion object {
        private const val TAG = "SensorKeepAlive"
        private const val REQUEST_INTERVAL = 9 * 60 * 1000L // 9分钟间隔
        private const val SENSOR_LISTEN_DURATION = 3000L // 监听传感器3秒
    }
    
    override val name: String = "Sensor"
    override val isLowPower: Boolean = true // 短时间传感器监听耗电较低
    
    private var timer: Timer? = null
    private var isRunning = false
    private var lastActiveTime = 0L
    
    // 传感器管理器
    private val sensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    
    // 传感器请求统计
    private var sensorRequestCount = 0
    private var sensorSuccessCount = 0
    private var sensorFailCount = 0
    
    // 可用的传感器列表
    private val availableSensors = mutableListOf<Sensor>()
    
    override fun start(): Boolean {
        if (isRunning) {
            Log.w(TAG, "传感器保活策略已在运行")
            return true
        }
        
        // 检查可用的传感器
        if (!initializeAvailableSensors()) {
            Log.w(TAG, "没有可用的传感器，无法启动传感器保活策略")
            return false
        }
        
        try {
            Log.i(TAG, "启动传感器保活策略")
            
            timer = Timer("SensorKeepAlive", true)
            timer?.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    listenToSensorBriefly()
                }
            }, 4000, REQUEST_INTERVAL) // 4秒后开始，每9分钟执行一次
            
            isRunning = true
            lastActiveTime = System.currentTimeMillis()
            
            Log.i(TAG, "传感器保活策略已启动，请求间隔: ${REQUEST_INTERVAL / 1000}秒，可用传感器: ${availableSensors.size}个")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "启动传感器保活策略失败: ${e.message}", e)
            return false
        }
    }
    
    override fun stop() {
        if (!isRunning) {
            Log.w(TAG, "传感器保活策略未在运行")
            return
        }
        
        Log.i(TAG, "停止传感器保活策略")
        
        try {
            timer?.cancel()
            timer = null
            isRunning = false
            
            Log.i(TAG, "传感器保活策略已停止，统计: 请求${sensorRequestCount}次, 成功${sensorSuccessCount}次, 失败${sensorFailCount}次")
        } catch (e: Exception) {
            Log.e(TAG, "停止传感器保活策略失败: ${e.message}", e)
        }
    }
    
    override fun isActive(): Boolean {
        return isRunning && timer != null && availableSensors.isNotEmpty()
    }
    
    override fun getLastActiveTime(): Long {
        return lastActiveTime
    }
    
    /**
     * 初始化可用的传感器列表
     */
    private fun initializeAvailableSensors(): Boolean {
        availableSensors.clear()
        
        try {
            // 按优先级添加传感器（优先选择耗电较低的传感器）
            val sensorTypes = listOf(
                Sensor.TYPE_ACCELEROMETER,      // 加速度传感器
                Sensor.TYPE_GYROSCOPE,          // 陀螺仪
                Sensor.TYPE_MAGNETIC_FIELD,     // 磁场传感器
                Sensor.TYPE_PROXIMITY,          // 接近传感器
                Sensor.TYPE_LIGHT,              // 光线传感器
                Sensor.TYPE_PRESSURE,           // 气压传感器
                Sensor.TYPE_AMBIENT_TEMPERATURE // 环境温度传感器
            )
            
            sensorTypes.forEach { sensorType ->
                val sensor = sensorManager.getDefaultSensor(sensorType)
                if (sensor != null) {
                    availableSensors.add(sensor)
                    Log.d(TAG, "找到可用传感器: ${sensor.name} (类型: $sensorType)")
                }
            }
            
            return availableSensors.isNotEmpty()
            
        } catch (e: Exception) {
            Log.e(TAG, "初始化传感器列表失败: ${e.message}", e)
            return false
        }
    }
    
    /**
     * 短暂监听传感器
     */
    private fun listenToSensorBriefly() {
        if (availableSensors.isEmpty()) {
            Log.w(TAG, "没有可用的传感器")
            sensorFailCount++
            return
        }
        
        try {
            sensorRequestCount++
            
            // 随机选择一个传感器
            val sensor = availableSensors.random()
            
            // 创建传感器监听器
            val sensorListener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    sensorSuccessCount++
                    lastActiveTime = System.currentTimeMillis()
                    
                    event?.let {
                        Log.v(TAG, "传感器数据: ${sensor.name}, 值: ${it.values.contentToString()}")
                    }
                    
                    // 获取一次数据后立即注销监听器
                    try {
                        sensorManager.unregisterListener(this)
                    } catch (e: Exception) {
                        Log.w(TAG, "注销传感器监听器失败: ${e.message}")
                    }
                }
                
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    Log.v(TAG, "传感器精度变化: ${sensor?.name}, 精度: $accuracy")
                }
            }
            
            // 注册传感器监听器
            val registered = sensorManager.registerListener(
                sensorListener,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL
            )
            
            if (registered) {
                Log.v(TAG, "传感器监听器注册成功: ${sensor.name}")
                
                // 设置超时自动注销，避免监听器泄露
                Timer().schedule(object : TimerTask() {
                    override fun run() {
                        try {
                            sensorManager.unregisterListener(sensorListener)
                            Log.v(TAG, "传感器监听超时，自动注销监听器: ${sensor.name}")
                        } catch (e: Exception) {
                            Log.w(TAG, "超时注销传感器监听器失败: ${e.message}")
                        }
                    }
                }, SENSOR_LISTEN_DURATION)
                
            } else {
                sensorFailCount++
                Log.w(TAG, "传感器监听器注册失败: ${sensor.name}")
            }
            
        } catch (e: Exception) {
            sensorFailCount++
            Log.e(TAG, "监听传感器失败: ${e.message}", e)
        }
    }
    
    /**
     * 获取传感器保活统计信息
     */
    fun getStatistics(): SensorKeepAliveStats {
        return SensorKeepAliveStats(
            sensorRequestCount = sensorRequestCount,
            sensorSuccessCount = sensorSuccessCount,
            sensorFailCount = sensorFailCount,
            successRate = if (sensorRequestCount > 0) {
                (sensorSuccessCount.toDouble() / sensorRequestCount * 100).toInt()
            } else 0,
            availableSensorCount = availableSensors.size,
            sensorNames = availableSensors.map { it.name },
            isActive = isActive(),
            lastActiveTime = lastActiveTime
        )
    }
    
    /**
     * 传感器保活统计信息
     */
    data class SensorKeepAliveStats(
        val sensorRequestCount: Int,
        val sensorSuccessCount: Int,
        val sensorFailCount: Int,
        val successRate: Int, // 成功率百分比
        val availableSensorCount: Int,
        val sensorNames: List<String>,
        val isActive: Boolean,
        val lastActiveTime: Long
    )
}