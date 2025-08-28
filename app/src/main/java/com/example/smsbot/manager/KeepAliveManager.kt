package com.example.smsbot.manager

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 保活管理器
 * 统一管理各种保活策略，确保应用在后台持续运行
 */
class KeepAliveManager(private val context: Context) {
    
    companion object {
        private const val TAG = "KeepAliveManager"
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val strategies = mutableListOf<KeepAliveStrategy>()
    
    // 保活状态
    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()
    
    // 保活统计
    private val _keepAliveStats = MutableStateFlow(KeepAliveStats())
    val keepAliveStats: StateFlow<KeepAliveStats> = _keepAliveStats.asStateFlow()
    
    /**
     * 保活策略接口
     */
    interface KeepAliveStrategy {
        val name: String
        val isLowPower: Boolean // 是否为低耗电策略
        
        fun start(): Boolean
        fun stop()
        fun isActive(): Boolean
        fun getLastActiveTime(): Long
    }
    
    /**
     * 保活统计数据
     */
    data class KeepAliveStats(
        val totalStrategies: Int = 0,
        val activeStrategies: Int = 0,
        val startTime: Long = System.currentTimeMillis(),
        val lastActivityTime: Long = System.currentTimeMillis(),
        val totalActivations: Long = 0
    )
    
    /**
     * 初始化保活管理器
     */
    fun initialize() {
        Log.i(TAG, "初始化保活管理器")
        
        // 创建各种保活策略
        initializeStrategies()
        
        // 根据系统版本过滤策略
        filterStrategiesBySystem()
        
        Log.i(TAG, "保活策略初始化完成，共有 ${strategies.size} 种策略")
    }
    
    /**
     * 启动保活服务
     */
    fun startKeepAlive() {
        if (_isActive.value) {
            Log.w(TAG, "保活管理器已在运行中")
            return
        }
        
        Log.i(TAG, "启动保活服务")
        _isActive.value = true
        
        var activeCount = 0
        var totalActivations = 0L
        
        strategies.forEach { strategy ->
            try {
                if (strategy.start()) {
                    activeCount++
                    totalActivations++
                    Log.d(TAG, "保活策略启动成功: ${strategy.name}")
                } else {
                    Log.w(TAG, "保活策略启动失败: ${strategy.name}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "保活策略启动异常: ${strategy.name}, ${e.message}", e)
            }
        }
        
        // 更新统计信息
        _keepAliveStats.value = _keepAliveStats.value.copy(
            totalStrategies = strategies.size,
            activeStrategies = activeCount,
            totalActivations = totalActivations,
            lastActivityTime = System.currentTimeMillis()
        )
        
        // 启动状态监控
        startStatusMonitoring()
        
        Log.i(TAG, "保活服务已启动，活跃策略: $activeCount/${strategies.size}")
    }
    
    /**
     * 停止保活服务
     */
    fun stopKeepAlive() {
        if (!_isActive.value) {
            Log.w(TAG, "保活管理器未在运行")
            return
        }
        
        Log.i(TAG, "停止保活服务")
        
        strategies.forEach { strategy ->
            try {
                strategy.stop()
                Log.d(TAG, "保活策略已停止: ${strategy.name}")
            } catch (e: Exception) {
                Log.e(TAG, "停止保活策略异常: ${strategy.name}, ${e.message}", e)
            }
        }
        
        _isActive.value = false
        
        // 更新统计信息
        _keepAliveStats.value = _keepAliveStats.value.copy(
            activeStrategies = 0,
            lastActivityTime = System.currentTimeMillis()
        )
        
        Log.i(TAG, "保活服务已停止")
    }
    
    /**
     * 根据电池状态优化策略
     */
    fun optimizeForBatteryLevel(batteryLevel: Int) {
        if (!_isActive.value) return
        
        Log.d(TAG, "根据电池状态优化策略: $batteryLevel%")
        
        when {
            batteryLevel < 15 -> {
                // 极低电量，只保留最重要的策略
                stopNonCriticalStrategies()
                Log.i(TAG, "极低电量模式：只保留关键保活策略")
            }
            batteryLevel < 30 -> {
                // 低电量，停用高耗电策略
                stopHighPowerStrategies()
                Log.i(TAG, "低电量模式：停用高耗电保活策略")
            }
            batteryLevel > 50 -> {
                // 电量充足，启用所有策略
                startAllStrategies()
                Log.i(TAG, "充足电量模式：启用所有保活策略")
            }
        }
        
        updateStats()
    }
    
    /**
     * 获取保活状态报告
     */
    fun getStatusReport(): String {
        val stats = _keepAliveStats.value
        val activeStrategies = strategies.filter { it.isActive() }
        
        return buildString {
            appendLine("保活管理器状态报告:")
            appendLine("- 运行状态: ${if (_isActive.value) "运行中" else "已停止"}")
            appendLine("- 总策略数: ${stats.totalStrategies}")
            appendLine("- 活跃策略: ${stats.activeStrategies}")
            appendLine("- 运行时间: ${(System.currentTimeMillis() - stats.startTime) / 1000}秒")
            appendLine("- 最后活动: ${System.currentTimeMillis() - stats.lastActivityTime}毫秒前")
            appendLine("- 总激活次数: ${stats.totalActivations}")
            appendLine()
            appendLine("活跃策略详情:")
            activeStrategies.forEach { strategy ->
                appendLine("  • ${strategy.name} (${if (strategy.isLowPower) "低耗电" else "标准"})")
            }
        }
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理保活管理器资源")
        stopKeepAlive()
        scope.cancel()
    }
    
    // ==================== 私有方法 ====================
    
    /**
     * 初始化各种保活策略
     */
    private fun initializeStrategies() {
        // 添加网络保活策略
        strategies.add(NetworkKeepAlive(context))
        
        // 添加系统API保活策略
        strategies.add(SystemApiKeepAlive(context))
        
        // 添加音频焦点保活策略 (Android 8.0+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            strategies.add(AudioFocusKeepAlive(context))
        }
        
        // 如果有位置权限，添加位置保活策略
        if (hasLocationPermission()) {
            strategies.add(LocationKeepAlive(context))
        }
        
        // Android 8.0以下可以使用传感器保活
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            strategies.add(SensorKeepAlive(context))
        }
    }
    
    /**
     * 根据系统版本过滤策略
     */
    private fun filterStrategiesBySystem() {
        val originalSize = strategies.size
        
        // 移除不适用于当前系统的策略
        strategies.removeAll { strategy ->
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && strategy.name.contains("Sensor") -> {
                    Log.d(TAG, "Android 10+ 移除传感器保活策略")
                    true
                }
                Build.MANUFACTURER.lowercase().contains("huawei") && strategy.name.contains("Audio") -> {
                    Log.d(TAG, "华为设备移除音频焦点策略")
                    true
                }
                else -> false
            }
        }
        
        if (strategies.size != originalSize) {
            Log.i(TAG, "根据系统特性过滤策略: $originalSize -> ${strategies.size}")
        }
    }
    
    /**
     * 启动状态监控
     */
    private fun startStatusMonitoring() {
        scope.launch {
            while (_isActive.value) {
                delay(60_000) // 每分钟检查一次
                
                val activeCount = strategies.count { it.isActive() }
                val currentTime = System.currentTimeMillis()
                
                // 更新统计信息
                _keepAliveStats.value = _keepAliveStats.value.copy(
                    activeStrategies = activeCount,
                    lastActivityTime = currentTime
                )
                
                // 检查是否需要重启失效的策略
                restartFailedStrategies()
                
                Log.d(TAG, "保活状态检查: $activeCount/${strategies.size} 策略活跃")
            }
        }
    }
    
    /**
     * 重启失效的策略
     */
    private fun restartFailedStrategies() {
        strategies.filter { !it.isActive() && shouldRestart(it) }.forEach { strategy ->
            try {
                Log.i(TAG, "重启失效的保活策略: ${strategy.name}")
                strategy.start()
            } catch (e: Exception) {
                Log.e(TAG, "重启保活策略失败: ${strategy.name}, ${e.message}", e)
            }
        }
    }
    
    /**
     * 判断策略是否应该重启
     */
    private fun shouldRestart(strategy: KeepAliveStrategy): Boolean {
        val lastActiveTime = strategy.getLastActiveTime()
        val timeSinceLastActive = System.currentTimeMillis() - lastActiveTime
        
        // 如果策略超过5分钟未活跃，且不是因为系统限制，则重启
        return timeSinceLastActive > 5 * 60 * 1000L
    }
    
    /**
     * 停用非关键策略
     */
    private fun stopNonCriticalStrategies() {
        strategies.filter { !isCriticalStrategy(it) }.forEach { it.stop() }
    }
    
    /**
     * 停用高耗电策略
     */
    private fun stopHighPowerStrategies() {
        strategies.filter { !it.isLowPower }.forEach { it.stop() }
    }
    
    /**
     * 启动所有策略
     */
    private fun startAllStrategies() {
        strategies.forEach { strategy ->
            if (!strategy.isActive()) {
                strategy.start()
            }
        }
    }
    
    /**
     * 判断是否为关键策略
     */
    private fun isCriticalStrategy(strategy: KeepAliveStrategy): Boolean {
        return strategy.name.contains("Network") || strategy.name.contains("System")
    }
    
    /**
     * 检查位置权限
     */
    private fun hasLocationPermission(): Boolean {
        return context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == 
                android.content.pm.PackageManager.PERMISSION_GRANTED ||
               context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == 
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    
    /**
     * 更新统计信息
     */
    private fun updateStats() {
        val activeCount = strategies.count { it.isActive() }
        _keepAliveStats.value = _keepAliveStats.value.copy(
            activeStrategies = activeCount,
            lastActivityTime = System.currentTimeMillis()
        )
    }
}