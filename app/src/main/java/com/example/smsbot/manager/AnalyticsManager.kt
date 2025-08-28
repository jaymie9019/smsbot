package com.example.smsbot.manager

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.math.roundToInt

/**
 * 数据统计与分析管理器
 * 提供应用使用数据的深度洞察和分析
 */
class AnalyticsManager(
    private val context: Context
) {
    
    companion object {
        private const val TAG = "AnalyticsManager"
        private const val MAX_DATA_POINTS = 1000 // 最大数据点数量
        private const val CLEANUP_INTERVAL = 3600_000L // 1小时清理一次旧数据
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // 任务执行统计
    private val taskExecutionHistory = mutableListOf<TaskExecutionRecord>()
    private val _taskAnalytics = MutableStateFlow(TaskAnalytics())
    val taskAnalytics: StateFlow<TaskAnalytics> = _taskAnalytics.asStateFlow()
    
    // 保活策略效果分析
    private val keepAliveEventHistory = mutableListOf<KeepAliveEvent>()
    private val _keepAliveAnalytics = MutableStateFlow(KeepAliveAnalytics())
    val keepAliveAnalytics: StateFlow<KeepAliveAnalytics> = _keepAliveAnalytics.asStateFlow()
    
    // 网络连接稳定性报告
    private val networkEventHistory = mutableListOf<NetworkEvent>()
    private val _networkAnalytics = MutableStateFlow(NetworkAnalytics())
    val networkAnalytics: StateFlow<NetworkAnalytics> = _networkAnalytics.asStateFlow()
    
    // 设备性能影响评估
    private val performanceHistory = mutableListOf<PerformanceSnapshot>()
    private val _performanceAnalytics = MutableStateFlow(PerformanceAnalytics())
    val performanceAnalytics: StateFlow<PerformanceAnalytics> = _performanceAnalytics.asStateFlow()
    
    // 数据收集状态
    private val _dataCollectionEnabled = MutableStateFlow(true)
    val isDataCollectionEnabled: StateFlow<Boolean> = _dataCollectionEnabled.asStateFlow()
    
    // 定期清理任务
    private var cleanupJob: Job? = null
    
    init {
        startDataCleanupTask()
    }
    
    /**
     * 任务执行记录
     */
    data class TaskExecutionRecord(
        val id: String = UUID.randomUUID().toString(),
        val timestamp: Long = System.currentTimeMillis(),
        val taskType: TaskType,
        val status: TaskStatus,
        val executionTime: Long, // 执行时间(ms)
        val errorMessage: String? = null
    )
    
    enum class TaskType(val displayName: String) {
        SMS_SEND("短信发送"),
        HEARTBEAT("心跳检测"),
        DEVICE_REGISTRATION("设备注册"),
        KEEPALIVE_CHECK("保活检查"),
        HEALTH_CHECK("健康检查"),
        NETWORK_TEST("网络测试"),
        PERMISSION_CHECK("权限检查"),
        OTHER("其他")
    }
    
    enum class TaskStatus {
        SUCCESS, FAILED, TIMEOUT, CANCELLED
    }
    
    /**
     * 任务分析数据
     */
    data class TaskAnalytics(
        val totalTasks: Int = 0,
        val successRate: Double = 0.0,
        val averageExecutionTime: Double = 0.0,
        val tasksLast24Hours: Int = 0,
        val tasksLast7Days: Int = 0,
        val taskTypeDistribution: Map<TaskType, Int> = emptyMap(),
        val hourlyDistribution: Map<Int, Int> = emptyMap(), // 小时分布 0-23
        val dailyTrend: List<DailyTaskStats> = emptyList(), // 最近7天趋势
        val peakHours: List<Int> = emptyList(), // 高峰时段
        val failureAnalysis: Map<TaskType, Double> = emptyMap() // 各类型任务失败率
    )
    
    data class DailyTaskStats(
        val date: String, // yyyy-MM-dd
        val totalTasks: Int,
        val successfulTasks: Int,
        val successRate: Double
    )
    
    /**
     * 保活事件记录
     */
    data class KeepAliveEvent(
        val timestamp: Long = System.currentTimeMillis(),
        val strategy: KeepAliveStrategy,
        val event: KeepAliveEventType,
        val effectiveness: Int, // 0-100 效果评分
        val duration: Long = 0L // 持续时间(ms)
    )
    
    enum class KeepAliveStrategy(val displayName: String) {
        WAKE_LOCK("WakeLock保活"),
        NETWORK_KEEPALIVE("网络保活"),
        AUDIO_FOCUS("音频焦点"),
        SENSOR_KEEPALIVE("传感器保活"),
        LOCATION_KEEPALIVE("位置保活"),
        JOB_SCHEDULER("JobScheduler"),
        SYSTEM_API("系统API"),
        BATTERY_OPTIMIZATION("电池优化")
    }
    
    enum class KeepAliveEventType {
        ACTIVATED, DEACTIVATED, FAILED, RECOVERED
    }
    
    /**
     * 保活策略分析
     */
    data class KeepAliveAnalytics(
        val strategyEffectiveness: Map<KeepAliveStrategy, Double> = emptyMap(), // 策略有效性评分
        val strategyUsageTime: Map<KeepAliveStrategy, Long> = emptyMap(), // 策略使用时长
        val optimalStrategyCombination: List<KeepAliveStrategy> = emptyList(), // 最佳策略组合
        val timeBasedEffectiveness: Map<Int, Map<KeepAliveStrategy, Double>> = emptyMap(), // 时段效果
        val strategyRecommendations: List<String> = emptyList(), // 策略建议
        val stabilityScore: Double = 0.0 // 整体稳定性评分
    )
    
    /**
     * 网络事件记录
     */
    data class NetworkEvent(
        val timestamp: Long = System.currentTimeMillis(),
        val eventType: NetworkEventType,
        val networkType: String,
        val signalStrength: Int = -1,
        val latency: Long = -1L, // ms
        val duration: Long = 0L // ms
    )
    
    enum class NetworkEventType {
        CONNECTED, DISCONNECTED, RECONNECTED, LATENCY_HIGH, SIGNAL_WEAK, TIMEOUT
    }
    
    /**
     * 网络分析数据
     */
    data class NetworkAnalytics(
        val connectionStabilityScore: Double = 0.0, // 连接稳定性评分
        val averageLatency: Double = 0.0,
        val disconnectionFrequency: Double = 0.0, // 断线频率(次/小时)
        val reconnectionSuccessRate: Double = 0.0,
        val networkTypePreference: Map<String, Double> = emptyMap(), // 网络类型偏好
        val peakUsageHours: List<Int> = emptyList(),
        val connectionHistory: List<ConnectionPeriod> = emptyList(),
        val stabilityTrend: List<HourlyStability> = emptyList() // 24小时稳定性趋势
    )
    
    data class ConnectionPeriod(
        val startTime: Long,
        val endTime: Long,
        val networkType: String,
        val quality: ConnectionQuality
    )
    
    enum class ConnectionQuality {
        EXCELLENT, GOOD, FAIR, POOR
    }
    
    data class HourlyStability(
        val hour: Int, // 0-23
        val stabilityScore: Double, // 0-100
        val eventCount: Int
    )
    
    /**
     * 性能快照
     */
    data class PerformanceSnapshot(
        val timestamp: Long = System.currentTimeMillis(),
        val memoryUsageMB: Double,
        val batteryLevel: Int,
        val cpuUsagePercent: Double,
        val networkUsageKB: Long,
        val activeConnections: Int
    )
    
    /**
     * 性能分析数据
     */
    data class PerformanceAnalytics(
        val averageMemoryUsage: Double = 0.0, // MB
        val memoryTrend: List<Double> = emptyList(),
        val batteryImpactScore: Double = 0.0, // 电池影响评分
        val batteryConsumptionRate: Double = 0.0, // %/小时
        val networkUsageTotal: Long = 0L, // KB
        val performanceScore: Double = 0.0, // 综合性能评分
        val optimizationSuggestions: List<String> = emptyList(),
        val comparisonWithSimilarApps: AppComparison = AppComparison()
    )
    
    data class AppComparison(
        val memoryUsageRanking: String = "未知", // 如：前25%，中等，后25%
        val batteryUsageRanking: String = "未知",
        val networkUsageRanking: String = "未知"
    )
    
    /**
     * 记录任务执行
     */
    fun recordTaskExecution(
        taskType: TaskType,
        status: TaskStatus,
        executionTime: Long,
        errorMessage: String? = null
    ) {
        if (!_dataCollectionEnabled.value) return
        
        scope.launch {
            val record = TaskExecutionRecord(
                taskType = taskType,
                status = status,
                executionTime = executionTime,
                errorMessage = errorMessage
            )
            
            synchronized(taskExecutionHistory) {
                taskExecutionHistory.add(record)
                if (taskExecutionHistory.size > MAX_DATA_POINTS) {
                    taskExecutionHistory.removeAt(0)
                }
            }
            
            updateTaskAnalytics()
            
            Log.d(TAG, "记录任务执行: ${taskType.displayName} - ${status} (${executionTime}ms)")
        }
    }
    
    /**
     * 记录保活事件
     */
    fun recordKeepAliveEvent(
        strategy: KeepAliveStrategy,
        event: KeepAliveEventType,
        effectiveness: Int,
        duration: Long = 0L
    ) {
        if (!_dataCollectionEnabled.value) return
        
        scope.launch {
            val eventRecord = KeepAliveEvent(
                strategy = strategy,
                event = event,
                effectiveness = effectiveness,
                duration = duration
            )
            
            synchronized(keepAliveEventHistory) {
                keepAliveEventHistory.add(eventRecord)
                if (keepAliveEventHistory.size > MAX_DATA_POINTS) {
                    keepAliveEventHistory.removeAt(0)
                }
            }
            
            updateKeepAliveAnalytics()
            
            Log.d(TAG, "记录保活事件: ${strategy.displayName} - $event (效果: $effectiveness)")
        }
    }
    
    /**
     * 记录网络事件
     */
    fun recordNetworkEvent(
        eventType: NetworkEventType,
        networkType: String,
        signalStrength: Int = -1,
        latency: Long = -1L,
        duration: Long = 0L
    ) {
        if (!_dataCollectionEnabled.value) return
        
        scope.launch {
            val event = NetworkEvent(
                eventType = eventType,
                networkType = networkType,
                signalStrength = signalStrength,
                latency = latency,
                duration = duration
            )
            
            synchronized(networkEventHistory) {
                networkEventHistory.add(event)
                if (networkEventHistory.size > MAX_DATA_POINTS) {
                    networkEventHistory.removeAt(0)
                }
            }
            
            updateNetworkAnalytics()
            
            Log.d(TAG, "记录网络事件: $eventType - $networkType")
        }
    }
    
    /**
     * 记录性能快照
     */
    fun recordPerformanceSnapshot(
        memoryUsageMB: Double,
        batteryLevel: Int,
        cpuUsagePercent: Double = 0.0,
        networkUsageKB: Long = 0L,
        activeConnections: Int = 0
    ) {
        if (!_dataCollectionEnabled.value) return
        
        scope.launch {
            val snapshot = PerformanceSnapshot(
                memoryUsageMB = memoryUsageMB,
                batteryLevel = batteryLevel,
                cpuUsagePercent = cpuUsagePercent,
                networkUsageKB = networkUsageKB,
                activeConnections = activeConnections
            )
            
            synchronized(performanceHistory) {
                performanceHistory.add(snapshot)
                if (performanceHistory.size > MAX_DATA_POINTS) {
                    performanceHistory.removeAt(0)
                }
            }
            
            updatePerformanceAnalytics()
            
            Log.v(TAG, "记录性能快照: 内存=${memoryUsageMB}MB, 电量=$batteryLevel%")
        }
    }
    
    /**
     * 更新任务分析数据
     */
    private suspend fun updateTaskAnalytics() {
        val now = System.currentTimeMillis()
        val last24Hours = now - 24 * 3600 * 1000L
        val last7Days = now - 7 * 24 * 3600 * 1000L
        
        val recentTasks = taskExecutionHistory.filter { it.timestamp >= last7Days }
        
        if (recentTasks.isEmpty()) {
            return
        }
        
        val totalTasks = recentTasks.size
        val successfulTasks = recentTasks.count { it.status == TaskStatus.SUCCESS }
        val successRate = successfulTasks.toDouble() / totalTasks
        
        val averageExecutionTime = recentTasks
            .filter { it.status == TaskStatus.SUCCESS }
            .map { it.executionTime }
            .average()
        
        val tasksLast24Hours = recentTasks.count { it.timestamp >= last24Hours }
        val tasksLast7Days = recentTasks.size
        
        // 任务类型分布
        val taskTypeDistribution = recentTasks
            .groupBy { it.taskType }
            .mapValues { it.value.size }
        
        // 小时分布
        val hourlyDistribution = recentTasks
            .groupBy { Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY) }
            .mapValues { it.value.size }
        
        // 每日趋势
        val dailyTrend = generateDailyTrend(recentTasks)
        
        // 高峰时段
        val peakHours = hourlyDistribution
            .toList()
            .sortedByDescending { it.second }
            .take(3)
            .map { it.first }
        
        // 失败率分析
        val failureAnalysis = TaskType.values().associateWith { type ->
            val typeTasks = recentTasks.filter { it.taskType == type }
            if (typeTasks.isEmpty()) 0.0
            else typeTasks.count { it.status != TaskStatus.SUCCESS }.toDouble() / typeTasks.size
        }
        
        _taskAnalytics.value = TaskAnalytics(
            totalTasks = totalTasks,
            successRate = successRate,
            averageExecutionTime = averageExecutionTime,
            tasksLast24Hours = tasksLast24Hours,
            tasksLast7Days = tasksLast7Days,
            taskTypeDistribution = taskTypeDistribution,
            hourlyDistribution = hourlyDistribution,
            dailyTrend = dailyTrend,
            peakHours = peakHours,
            failureAnalysis = failureAnalysis
        )
    }
    
    /**
     * 更新保活策略分析
     */
    private suspend fun updateKeepAliveAnalytics() {
        val recentEvents = keepAliveEventHistory.filter { 
            it.timestamp >= System.currentTimeMillis() - 24 * 3600 * 1000L 
        }
        
        if (recentEvents.isEmpty()) {
            return
        }
        
        // 策略有效性
        val strategyEffectiveness = KeepAliveStrategy.values().associateWith { strategy ->
            val strategyEvents = recentEvents.filter { it.strategy == strategy }
            if (strategyEvents.isEmpty()) 0.0
            else strategyEvents.map { it.effectiveness }.average()
        }
        
        // 策略使用时长
        val strategyUsageTime = KeepAliveStrategy.values().associateWith { strategy ->
            recentEvents
                .filter { it.strategy == strategy && it.event == KeepAliveEventType.ACTIVATED }
                .sumOf { it.duration }
        }
        
        // 最佳策略组合（基于效果排序）
        val optimalStrategyCombination = strategyEffectiveness
            .toList()
            .sortedByDescending { it.second }
            .take(3)
            .map { it.first }
        
        // 稳定性评分
        val stabilityScore = strategyEffectiveness.values.average()
        
        // 策略建议
        val suggestions = generateKeepAliveRecommendations(strategyEffectiveness, strategyUsageTime)
        
        _keepAliveAnalytics.value = KeepAliveAnalytics(
            strategyEffectiveness = strategyEffectiveness,
            strategyUsageTime = strategyUsageTime,
            optimalStrategyCombination = optimalStrategyCombination,
            strategyRecommendations = suggestions,
            stabilityScore = stabilityScore
        )
    }
    
    /**
     * 更新网络分析数据
     */
    private suspend fun updateNetworkAnalytics() {
        val recentEvents = networkEventHistory.filter {
            it.timestamp >= System.currentTimeMillis() - 24 * 3600 * 1000L
        }
        
        if (recentEvents.isEmpty()) {
            return
        }
        
        // 连接稳定性评分
        val disconnections = recentEvents.count { it.eventType == NetworkEventType.DISCONNECTED }
        val connectionStabilityScore = maxOf(0.0, 100.0 - disconnections * 10.0)
        
        // 平均延迟
        val latencyEvents = recentEvents.filter { it.latency > 0 }
        val averageLatency = if (latencyEvents.isNotEmpty()) {
            latencyEvents.map { it.latency }.average()
        } else 0.0
        
        // 断线频率
        val disconnectionFrequency = disconnections.toDouble() / 24.0
        
        // 重连成功率
        val reconnections = recentEvents.count { it.eventType == NetworkEventType.RECONNECTED }
        val reconnectionSuccessRate = if (disconnections > 0) {
            reconnections.toDouble() / disconnections
        } else 1.0
        
        // 网络类型偏好
        val networkTypePreference = recentEvents
            .filter { it.eventType == NetworkEventType.CONNECTED }
            .groupBy { it.networkType }
            .mapValues { it.value.size.toDouble() / recentEvents.size }
        
        // 24小时稳定性趋势
        val stabilityTrend = generateHourlyStabilityTrend(recentEvents)
        
        _networkAnalytics.value = NetworkAnalytics(
            connectionStabilityScore = connectionStabilityScore,
            averageLatency = averageLatency,
            disconnectionFrequency = disconnectionFrequency,
            reconnectionSuccessRate = reconnectionSuccessRate,
            networkTypePreference = networkTypePreference,
            stabilityTrend = stabilityTrend
        )
    }
    
    /**
     * 更新性能分析数据
     */
    private suspend fun updatePerformanceAnalytics() {
        val recentSnapshots = performanceHistory.filter {
            it.timestamp >= System.currentTimeMillis() - 24 * 3600 * 1000L
        }
        
        if (recentSnapshots.isEmpty()) {
            return
        }
        
        val averageMemoryUsage = recentSnapshots.map { it.memoryUsageMB }.average()
        val memoryTrend = recentSnapshots.takeLast(20).map { it.memoryUsageMB }
        
        // 电池影响评分（基于电量变化）
        val batteryImpactScore = calculateBatteryImpactScore(recentSnapshots)
        
        // 电池消耗率
        val batteryConsumptionRate = calculateBatteryConsumptionRate(recentSnapshots)
        
        // 网络使用总量
        val networkUsageTotal = recentSnapshots.sumOf { it.networkUsageKB }
        
        // 综合性能评分
        val performanceScore = calculatePerformanceScore(
            averageMemoryUsage,
            batteryImpactScore,
            networkUsageTotal
        )
        
        // 优化建议
        val suggestions = generatePerformanceOptimizationSuggestions(
            averageMemoryUsage,
            batteryImpactScore,
            networkUsageTotal
        )
        
        _performanceAnalytics.value = PerformanceAnalytics(
            averageMemoryUsage = averageMemoryUsage,
            memoryTrend = memoryTrend,
            batteryImpactScore = batteryImpactScore,
            batteryConsumptionRate = batteryConsumptionRate,
            networkUsageTotal = networkUsageTotal,
            performanceScore = performanceScore,
            optimizationSuggestions = suggestions
        )
    }
    
    // 辅助方法
    private fun generateDailyTrend(tasks: List<TaskExecutionRecord>): List<DailyTaskStats> {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        
        return tasks
            .groupBy { dateFormat.format(Date(it.timestamp)) }
            .map { (date, dayTasks) ->
                val total = dayTasks.size
                val successful = dayTasks.count { it.status == TaskStatus.SUCCESS }
                val successRate = if (total > 0) successful.toDouble() / total else 0.0
                
                DailyTaskStats(
                    date = date,
                    totalTasks = total,
                    successfulTasks = successful,
                    successRate = successRate
                )
            }
            .sortedBy { it.date }
    }
    
    private fun generateKeepAliveRecommendations(
        effectiveness: Map<KeepAliveStrategy, Double>,
        usageTime: Map<KeepAliveStrategy, Long>
    ): List<String> {
        val suggestions = mutableListOf<String>()
        
        val bestStrategy = effectiveness.maxByOrNull { it.value }
        val worstStrategy = effectiveness.minByOrNull { it.value }
        
        bestStrategy?.let {
            if (it.value > 80) {
                suggestions.add("${it.key.displayName}表现优秀，建议继续使用")
            }
        }
        
        worstStrategy?.let {
            if (it.value < 40) {
                suggestions.add("${it.key.displayName}效果较差，建议检查配置或减少使用")
            }
        }
        
        val averageEffectiveness = effectiveness.values.average()
        if (averageEffectiveness < 60) {
            suggestions.add("整体保活效果需要改善，建议优化策略组合")
        }
        
        return suggestions
    }
    
    private fun generateHourlyStabilityTrend(events: List<NetworkEvent>): List<HourlyStability> {
        return (0..23).map { hour ->
            val hourEvents = events.filter {
                Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY) == hour
            }
            
            val eventCount = hourEvents.size
            val badEvents = hourEvents.count { 
                it.eventType in listOf(NetworkEventType.DISCONNECTED, NetworkEventType.TIMEOUT, NetworkEventType.SIGNAL_WEAK) 
            }
            
            val stabilityScore = if (eventCount > 0) {
                maxOf(0.0, 100.0 - (badEvents.toDouble() / eventCount * 100))
            } else 100.0
            
            HourlyStability(
                hour = hour,
                stabilityScore = stabilityScore,
                eventCount = eventCount
            )
        }
    }
    
    private fun calculateBatteryImpactScore(snapshots: List<PerformanceSnapshot>): Double {
        if (snapshots.size < 2) return 50.0
        
        val batteryLevels = snapshots.map { it.batteryLevel }.sorted()
        val batteryDrop = batteryLevels.first() - batteryLevels.last()
        
        return when {
            batteryDrop <= 5 -> 90.0  // 很低影响
            batteryDrop <= 15 -> 70.0 // 低影响
            batteryDrop <= 30 -> 50.0 // 中等影响
            batteryDrop <= 50 -> 30.0 // 高影响
            else -> 10.0             // 很高影响
        }
    }
    
    private fun calculateBatteryConsumptionRate(snapshots: List<PerformanceSnapshot>): Double {
        if (snapshots.size < 2) return 0.0
        
        val first = snapshots.first()
        val last = snapshots.last()
        val timeDiffHours = (last.timestamp - first.timestamp) / 3600000.0
        
        if (timeDiffHours <= 0) return 0.0
        
        val batteryDrop = first.batteryLevel - last.batteryLevel
        return batteryDrop / timeDiffHours
    }
    
    private fun calculatePerformanceScore(
        memoryUsage: Double,
        batteryImpact: Double,
        networkUsage: Long
    ): Double {
        val memoryScore = when {
            memoryUsage < 50 -> 100.0
            memoryUsage < 100 -> 80.0
            memoryUsage < 200 -> 60.0
            memoryUsage < 400 -> 40.0
            else -> 20.0
        }
        
        val networkScore = when {
            networkUsage < 1024 -> 100.0     // < 1MB
            networkUsage < 10240 -> 80.0     // < 10MB
            networkUsage < 102400 -> 60.0    // < 100MB
            networkUsage < 1048576 -> 40.0   // < 1GB
            else -> 20.0
        }
        
        return (memoryScore + batteryImpact + networkScore) / 3.0
    }
    
    private fun generatePerformanceOptimizationSuggestions(
        memoryUsage: Double,
        batteryImpact: Double,
        networkUsage: Long
    ): List<String> {
        val suggestions = mutableListOf<String>()
        
        if (memoryUsage > 200) {
            suggestions.add("内存使用偏高，建议检查内存泄漏或减少数据缓存")
        }
        
        if (batteryImpact < 50) {
            suggestions.add("电池消耗较高，建议优化后台任务频率")
        }
        
        if (networkUsage > 102400) { // > 100MB
            suggestions.add("网络使用量较大，建议优化数据传输或增加缓存")
        }
        
        if (suggestions.isEmpty()) {
            suggestions.add("应用性能表现良好，继续保持")
        }
        
        return suggestions
    }
    
    /**
     * 开启/关闭数据收集
     */
    fun setDataCollectionEnabled(enabled: Boolean) {
        _dataCollectionEnabled.value = enabled
        Log.i(TAG, "数据收集已${if (enabled) "开启" else "关闭"}")
    }
    
    /**
     * 清除所有分析数据
     */
    fun clearAllAnalyticsData() {
        scope.launch {
            synchronized(taskExecutionHistory) { taskExecutionHistory.clear() }
            synchronized(keepAliveEventHistory) { keepAliveEventHistory.clear() }
            synchronized(networkEventHistory) { networkEventHistory.clear() }
            synchronized(performanceHistory) { performanceHistory.clear() }
            
            _taskAnalytics.value = TaskAnalytics()
            _keepAliveAnalytics.value = KeepAliveAnalytics()
            _networkAnalytics.value = NetworkAnalytics()
            _performanceAnalytics.value = PerformanceAnalytics()
            
            Log.i(TAG, "所有分析数据已清除")
        }
    }
    
    /**
     * 启动数据清理任务
     */
    private fun startDataCleanupTask() {
        cleanupJob = scope.launch {
            while (isActive) {
                delay(CLEANUP_INTERVAL)
                cleanupOldData()
            }
        }
    }
    
    /**
     * 清理旧数据
     */
    private suspend fun cleanupOldData() {
        val cutoffTime = System.currentTimeMillis() - 7 * 24 * 3600 * 1000L // 7天前
        
        synchronized(taskExecutionHistory) {
            taskExecutionHistory.removeAll { it.timestamp < cutoffTime }
        }
        
        synchronized(keepAliveEventHistory) {
            keepAliveEventHistory.removeAll { it.timestamp < cutoffTime }
        }
        
        synchronized(networkEventHistory) {
            networkEventHistory.removeAll { it.timestamp < cutoffTime }
        }
        
        synchronized(performanceHistory) {
            performanceHistory.removeAll { it.timestamp < cutoffTime }
        }
        
        Log.d(TAG, "清理了7天前的旧数据")
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        cleanupJob?.cancel()
        scope.cancel()
    }
}