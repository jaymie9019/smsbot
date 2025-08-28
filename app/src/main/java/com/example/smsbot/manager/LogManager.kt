package com.example.smsbot.manager

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 日志管理器
 * 提供应用内部日志收集、过滤和展示功能
 */
class LogManager(
    private val context: Context
) {
    
    companion object {
        private const val TAG = "LogManager"
        private const val MAX_LOG_ENTRIES = 1000 // 最大日志条目数
    }
    
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // 日志条目数据结构
    data class LogEntry(
        val id: String = UUID.randomUUID().toString(),
        val timestamp: Long = System.currentTimeMillis(),
        val level: LogLevel,
        val category: LogCategory,
        val tag: String,
        val message: String,
        val throwable: Throwable? = null
    ) {
        val formattedTimestamp: String
            get() = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))
            
        val formattedDate: String
            get() = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
    }
    
    // 日志级别
    enum class LogLevel(val displayName: String, val priority: Int) {
        VERBOSE("详细", Log.VERBOSE),
        DEBUG("调试", Log.DEBUG),
        INFO("信息", Log.INFO),
        WARN("警告", Log.WARN),
        ERROR("错误", Log.ERROR)
    }
    
    // 日志分类
    enum class LogCategory(val displayName: String, val tagPrefix: String) {
        WEBSOCKET("WebSocket通信", "WebSocket"),
        KEEPALIVE("保活策略", "KeepAlive"),
        SMS("短信发送", "SMS"),
        DEVICE("设备管理", "Device"),
        NETWORK("网络连接", "Network"),
        SERVICE("后台服务", "Service"),
        ERROR("错误异常", "Error"),
        SYSTEM("系统信息", "System")
    }
    
    // 日志存储
    private val logQueue = ConcurrentLinkedQueue<LogEntry>()
    private val _allLogs = MutableStateFlow<List<LogEntry>>(emptyList())
    val allLogs: StateFlow<List<LogEntry>> = _allLogs.asStateFlow()
    
    private val _filteredLogs = MutableStateFlow<List<LogEntry>>(emptyList())
    val filteredLogs: StateFlow<List<LogEntry>> = _filteredLogs.asStateFlow()
    
    // 过滤条件
    private val _selectedLevels = MutableStateFlow(LogLevel.values().toSet())
    val selectedLevels: StateFlow<Set<LogLevel>> = _selectedLevels.asStateFlow()
    
    private val _selectedCategories = MutableStateFlow(LogCategory.values().toSet())
    val selectedCategories: StateFlow<Set<LogCategory>> = _selectedCategories.asStateFlow()
    
    private val _searchKeyword = MutableStateFlow("")
    val searchKeyword: StateFlow<String> = _searchKeyword.asStateFlow()
    
    // 实时日志监听
    private val _isRealTimeEnabled = MutableStateFlow(false)
    val isRealTimeEnabled: StateFlow<Boolean> = _isRealTimeEnabled.asStateFlow()
    
    private var realTimeJob: Job? = null
    
    init {
        // 启动过滤协程
        scope.launch {
            // 监听过滤条件变化
            kotlinx.coroutines.flow.combine(
                _allLogs,
                _selectedLevels,
                _selectedCategories,
                _searchKeyword
            ) { logs, levels, categories, keyword ->
                filterLogs(logs, levels, categories, keyword)
            }.collect { filtered ->
                _filteredLogs.value = filtered
            }
        }
        
        // 模拟收集一些初始日志
        addInitialLogs()
    }
    
    /**
     * 添加日志条目
     */
    fun addLog(
        level: LogLevel,
        category: LogCategory,
        tag: String,
        message: String,
        throwable: Throwable? = null
    ) {
        val logEntry = LogEntry(
            level = level,
            category = category,
            tag = tag,
            message = message,
            throwable = throwable
        )
        
        // 添加到队列
        logQueue.offer(logEntry)
        
        // 限制日志数量
        while (logQueue.size > MAX_LOG_ENTRIES) {
            logQueue.poll()
        }
        
        // 更新StateFlow
        _allLogs.value = logQueue.toList().sortedByDescending { it.timestamp }
        
        // 同时输出到系统日志
        when (level) {
            LogLevel.VERBOSE -> Log.v(tag, message, throwable)
            LogLevel.DEBUG -> Log.d(tag, message, throwable)
            LogLevel.INFO -> Log.i(tag, message, throwable)
            LogLevel.WARN -> Log.w(tag, message, throwable)
            LogLevel.ERROR -> Log.e(tag, message, throwable)
        }
    }
    
    /**
     * 便捷方法：添加不同级别的日志
     */
    fun logVerbose(category: LogCategory, tag: String, message: String) {
        addLog(LogLevel.VERBOSE, category, tag, message)
    }
    
    fun logDebug(category: LogCategory, tag: String, message: String) {
        addLog(LogLevel.DEBUG, category, tag, message)
    }
    
    fun logInfo(category: LogCategory, tag: String, message: String) {
        addLog(LogLevel.INFO, category, tag, message)
    }
    
    fun logWarning(category: LogCategory, tag: String, message: String) {
        addLog(LogLevel.WARN, category, tag, message)
    }
    
    fun logError(category: LogCategory, tag: String, message: String, throwable: Throwable? = null) {
        addLog(LogLevel.ERROR, category, tag, message, throwable)
    }
    
    /**
     * 设置级别过滤器
     */
    fun setLevelFilter(levels: Set<LogLevel>) {
        _selectedLevels.value = levels
    }
    
    /**
     * 设置分类过滤器
     */
    fun setCategoryFilter(categories: Set<LogCategory>) {
        _selectedCategories.value = categories
    }
    
    /**
     * 设置搜索关键词
     */
    fun setSearchKeyword(keyword: String) {
        _searchKeyword.value = keyword
    }
    
    /**
     * 开启/关闭实时日志模式
     */
    fun setRealTimeMode(enabled: Boolean) {
        _isRealTimeEnabled.value = enabled
        
        if (enabled) {
            startRealTimeLogging()
        } else {
            stopRealTimeLogging()
        }
    }
    
    /**
     * 清除所有日志
     */
    fun clearAllLogs() {
        logQueue.clear()
        _allLogs.value = emptyList()
        Log.i(TAG, "已清除所有日志")
    }
    
    /**
     * 导出日志为文本
     */
    fun exportLogsAsText(): String {
        return buildString {
            appendLine("=== SMS Bot 日志导出 ===")
            appendLine("导出时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
            appendLine("日志总数: ${_filteredLogs.value.size}")
            appendLine()
            
            _filteredLogs.value.forEach { log ->
                appendLine("${log.formattedTimestamp} [${log.level.displayName}] ${log.category.displayName}/${log.tag}")
                appendLine("  ${log.message}")
                log.throwable?.let { throwable ->
                    appendLine("  异常: ${throwable.message}")
                    appendLine("  ${Log.getStackTraceString(throwable)}")
                }
                appendLine()
            }
        }
    }
    
    /**
     * 过滤日志
     */
    private fun filterLogs(
        logs: List<LogEntry>,
        levels: Set<LogLevel>,
        categories: Set<LogCategory>,
        keyword: String
    ): List<LogEntry> {
        return logs.filter { log ->
            // 级别过滤
            log.level in levels &&
            // 分类过滤
            log.category in categories &&
            // 关键词过滤
            (keyword.isBlank() || 
             log.message.contains(keyword, ignoreCase = true) ||
             log.tag.contains(keyword, ignoreCase = true))
        }
    }
    
    /**
     * 启动实时日志监听
     */
    private fun startRealTimeLogging() {
        realTimeJob?.cancel()
        realTimeJob = scope.launch {
            // 模拟实时日志生成
            while (isActive) {
                delay(2000) // 每2秒生成一条日志
                
                val categories = LogCategory.values()
                val levels = LogLevel.values()
                val randomCategory = categories.random()
                val randomLevel = levels.random()
                
                val messages = listOf(
                    "WebSocket心跳检测成功",
                    "保活策略执行完成",
                    "SMS发送任务处理中",
                    "设备信息更新完成",
                    "网络连接状态检查",
                    "后台服务运行正常",
                    "任务队列处理中",
                    "权限状态验证"
                )
                
                addLog(
                    level = randomLevel,
                    category = randomCategory,
                    tag = "RealTime${randomCategory.tagPrefix}",
                    message = messages.random() + " (实时)"
                )
            }
        }
    }
    
    /**
     * 停止实时日志监听
     */
    private fun stopRealTimeLogging() {
        realTimeJob?.cancel()
        realTimeJob = null
    }
    
    /**
     * 添加一些初始日志用于演示
     */
    private fun addInitialLogs() {
        scope.launch {
            delay(100) // 稍微延迟以确保初始化完成
            
            // WebSocket日志
            addLog(LogLevel.INFO, LogCategory.WEBSOCKET, "WebSocketManager", "初始化WebSocket连接管理器")
            addLog(LogLevel.DEBUG, LogCategory.WEBSOCKET, "WebSocketManager", "设置服务器地址: ws://192.168.198.247:8080")
            addLog(LogLevel.INFO, LogCategory.WEBSOCKET, "WebSocketManager", "WebSocket连接已建立")
            addLog(LogLevel.DEBUG, LogCategory.WEBSOCKET, "WebSocketManager", "发送设备注册消息")
            
            // 保活系统日志
            addLog(LogLevel.INFO, LogCategory.KEEPALIVE, "KeepAliveManager", "启动保活系统管理器")
            addLog(LogLevel.DEBUG, LogCategory.KEEPALIVE, "SmartWakeLockManager", "获取WakeLock: PARTIAL_WAKE_LOCK")
            addLog(LogLevel.INFO, LogCategory.KEEPALIVE, "NetworkKeepAlive", "网络保活策略已激活")
            addLog(LogLevel.WARN, LogCategory.KEEPALIVE, "BatteryOptimizationHelper", "检测到电池优化未关闭")
            
            // SMS日志
            addLog(LogLevel.INFO, LogCategory.SMS, "SMSManager", "初始化SMS管理器")
            addLog(LogLevel.DEBUG, LogCategory.SMS, "SMSManager", "检测到2张SIM卡")
            addLog(LogLevel.INFO, LogCategory.SMS, "SMSManager", "SMS发送成功 - 任务ID: 12345")
            
            // 设备管理日志
            addLog(LogLevel.INFO, LogCategory.DEVICE, "DeviceInfoManager", "收集设备信息完成")
            addLog(LogLevel.DEBUG, LogCategory.DEVICE, "DeviceRegistrationManager", "设备注册状态: 已注册")
            addLog(LogLevel.INFO, LogCategory.DEVICE, "SIMCardManager", "SIM卡状态更新: 卡槽1活跃, 卡槽2待机")
            
            // 错误日志示例
            addLog(LogLevel.ERROR, LogCategory.NETWORK, "HealthCheckManager", "服务器连接超时", 
                Exception("Connection timeout after 10 seconds"))
            addLog(LogLevel.WARN, LogCategory.SERVICE, "BackendService", "后台服务重启中...")
            
            // 系统日志
            addLog(LogLevel.INFO, LogCategory.SYSTEM, "MainActivity", "应用启动完成")
            addLog(LogLevel.DEBUG, LogCategory.SYSTEM, "PermissionManager", "权限检查: SMS权限已授予")
        }
    }
    
    /**
     * 获取日志统计信息
     */
    fun getLogStatistics(): LogStatistics {
        val logs = _allLogs.value
        return LogStatistics(
            totalLogs = logs.size,
            errorCount = logs.count { it.level == LogLevel.ERROR },
            warningCount = logs.count { it.level == LogLevel.WARN },
            infoCount = logs.count { it.level == LogLevel.INFO },
            debugCount = logs.count { it.level == LogLevel.DEBUG },
            verboseCount = logs.count { it.level == LogLevel.VERBOSE },
            categoryStats = LogCategory.values().associateWith { category ->
                logs.count { it.category == category }
            }
        )
    }
    
    data class LogStatistics(
        val totalLogs: Int,
        val errorCount: Int,
        val warningCount: Int,
        val infoCount: Int,
        val debugCount: Int,
        val verboseCount: Int,
        val categoryStats: Map<LogCategory, Int>
    )
    
    /**
     * 清理资源
     */
    fun cleanup() {
        realTimeJob?.cancel()
        scope.cancel()
        logQueue.clear()
    }
}