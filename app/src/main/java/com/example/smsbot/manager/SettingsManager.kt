package com.example.smsbot.manager

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.smsbot.data.ServerConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 设置管理器
 * 负责管理应用的配置设置
 */
class SettingsManager(private val context: Context) {
    
    companion object {
        private const val TAG = "SettingsManager"
        private const val PREFS_NAME = "smsbot_settings"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_SERVER_CONFIGS = "server_configs"
        private const val KEY_ACTIVE_SERVER_ID = "active_server_id"
        private const val DEFAULT_SERVER_URL = "ws://192.168.120.98:8080/resource/websocket/device"
    }
    
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    
    // 服务器地址状态
    private val _serverUrl = MutableStateFlow(getServerUrl())
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()
    
    // 服务器配置列表状态
    private val _serverConfigs = MutableStateFlow(getServerConfigs())
    val serverConfigs: StateFlow<List<ServerConfig>> = _serverConfigs.asStateFlow()
    
    // 当前活动服务器配置状态
    private val _activeServerConfig = MutableStateFlow<ServerConfig?>(null)
    val activeServerConfig: StateFlow<ServerConfig?> = _activeServerConfig.asStateFlow()
    
    init {
        // 初始化服务器配置
        ensureServerConfigsInitialized()
        _activeServerConfig.value = getActiveServerConfig()
    }

    // 设备名称状态
    private val _deviceName = MutableStateFlow(getDeviceName())
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()
    
    /**
     * 获取服务器地址
     */
    fun getServerUrl(): String {
        // 首先尝试从活动服务器配置获取
        val activeConfig = getActiveServerConfig()
        if (activeConfig != null) {
            return activeConfig.url
        }
        
        // 如果没有活动配置，返回传统配置或默认值
        return prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
    }
    
    /**
     * 设置服务器地址
     * @deprecated 推荐使用 setActiveServerConfig 替代
     */
    @Deprecated("Use setActiveServerConfig instead")
    fun setServerUrl(url: String) {
        val cleanUrl = url.trim()
        Log.i(TAG, "设置服务器地址: $cleanUrl")

        prefs.edit()
            .putString(KEY_SERVER_URL, cleanUrl)
            .apply()

        _serverUrl.value = cleanUrl
        
        // 同步更新活动服务器配置
        val configs = getServerConfigs()
        val matchingConfig = configs.find { it.url == cleanUrl }
        if (matchingConfig != null) {
            setActiveServerConfig(matchingConfig.id)
        }
    }

    /**
     * 获取设备名称
     */
    fun getDeviceName(): String {
        val customName = prefs.getString(KEY_DEVICE_NAME, null)
        val systemName = getSystemDeviceName()

        Log.d(TAG, "SettingsManager.getDeviceName() - 存储的自定义名称: '$customName', 系统名称: '$systemName'")

        return customName ?: systemName
    }

    /**
     * 设置设备名称
     */
    fun setDeviceName(name: String) {
        val cleanName = name.trim()
        Log.i(TAG, "设置设备名称: $cleanName")

        prefs.edit()
            .putString(KEY_DEVICE_NAME, cleanName)
            .apply()

        _deviceName.value = cleanName
    }

    /**
     * 获取系统默认设备名称
     */
    private fun getSystemDeviceName(): String {
        return try {
            android.provider.Settings.Global.getString(
                context.contentResolver,
                android.provider.Settings.Global.DEVICE_NAME
            ) ?: "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
        } catch (e: Exception) {
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
        }
    }
    
    /**
     * 验证服务器地址格式
     */
    fun validateServerUrl(url: String): ValidationResult {
        val cleanUrl = url.trim()
        
        if (cleanUrl.isBlank()) {
            return ValidationResult(false, "服务器地址不能为空")
        }
        
        if (!cleanUrl.startsWith("ws://") && !cleanUrl.startsWith("wss://")) {
            return ValidationResult(false, "服务器地址必须以 ws:// 或 wss:// 开头")
        }
        
        // 简单的URL格式验证
        try {
            val urlPattern = Regex("^wss?://[\\w.-]+(:\\d+)?(/.*)?$")
            if (!urlPattern.matches(cleanUrl)) {
                return ValidationResult(false, "服务器地址格式不正确")
            }
        } catch (e: Exception) {
            return ValidationResult(false, "服务器地址格式验证失败")
        }
        
        return ValidationResult(true, null)
    }
    
    /**
     * 重置为默认设置
     */
    fun resetToDefaults() {
        Log.i(TAG, "重置为默认设置")
        prefs.edit().clear().apply()
        
        // 初始化默认服务器配置
        val defaultConfigs = ServerConfig.getDefaultConfigs()
        saveServerConfigs(defaultConfigs)
        
        // 设置默认活动服务器
        val defaultConfig = defaultConfigs.find { it.isDefault }
        if (defaultConfig != null) {
            setActiveServerConfig(defaultConfig.id)
        }
        
        _serverUrl.value = getServerUrl()
        _deviceName.value = getDeviceName()
        _serverConfigs.value = defaultConfigs
        _activeServerConfig.value = defaultConfig
    }
    
    /**
     * 获取所有设置的摘要信息
     */
    fun getSettingsSummary(): String {
        return buildString {
            append("设备名称: ${getDeviceName()}\n")
            append("服务器地址: ${getServerUrl()}\n")
            append("默认地址: $DEFAULT_SERVER_URL")
        }
    }
    
    // ==================== 多服务器配置管理 ====================
    
    /**
     * 获取所有服务器配置
     */
    fun getServerConfigs(): List<ServerConfig> {
        val json = prefs.getString(KEY_SERVER_CONFIGS, null)
        return if (json != null) {
            try {
                val type = object : TypeToken<List<ServerConfig>>() {}.type
                gson.fromJson(json, type) ?: getDefaultServerConfigs()
            } catch (e: Exception) {
                Log.e(TAG, "解析服务器配置失败: ${e.message}", e)
                getDefaultServerConfigs()
            }
        } else {
            getDefaultServerConfigs()
        }
    }
    
    /**
     * 保存服务器配置列表
     */
    private fun saveServerConfigs(configs: List<ServerConfig>) {
        try {
            val json = gson.toJson(configs)
            prefs.edit()
                .putString(KEY_SERVER_CONFIGS, json)
                .apply()
            _serverConfigs.value = configs
            Log.d(TAG, "保存服务器配置: ${configs.size} 个")
        } catch (e: Exception) {
            Log.e(TAG, "保存服务器配置失败: ${e.message}", e)
        }
    }
    
    /**
     * 添加新的服务器配置
     */
    fun addServerConfig(config: ServerConfig): Boolean {
        val currentConfigs = getServerConfigs().toMutableList()
        
        // 检查是否已存在相同URL的配置
        if (currentConfigs.any { it.hasSameUrl(config) }) {
            Log.w(TAG, "服务器地址已存在: ${config.url}")
            return false
        }
        
        currentConfigs.add(config)
        saveServerConfigs(currentConfigs)
        Log.i(TAG, "添加服务器配置: ${config.name}")
        return true
    }
    
    /**
     * 更新服务器配置
     */
    fun updateServerConfig(updatedConfig: ServerConfig): Boolean {
        val currentConfigs = getServerConfigs().toMutableList()
        val index = currentConfigs.indexOfFirst { it.id == updatedConfig.id }
        
        if (index == -1) {
            Log.w(TAG, "未找到指定的服务器配置: ${updatedConfig.id}")
            return false
        }
        
        // 检查是否与其他配置的URL冲突
        val conflictingConfig = currentConfigs.find { 
            it.id != updatedConfig.id && it.hasSameUrl(updatedConfig) 
        }
        if (conflictingConfig != null) {
            Log.w(TAG, "服务器地址与其他配置冲突: ${updatedConfig.url}")
            return false
        }
        
        currentConfigs[index] = updatedConfig
        saveServerConfigs(currentConfigs)
        
        // 如果更新的是当前活动配置，更新URL状态
        if (getActiveServerId() == updatedConfig.id) {
            _serverUrl.value = updatedConfig.url
            _activeServerConfig.value = updatedConfig
        }
        
        Log.i(TAG, "更新服务器配置: ${updatedConfig.name}")
        return true
    }
    
    /**
     * 删除服务器配置
     */
    fun deleteServerConfig(serverId: String): Boolean {
        val currentConfigs = getServerConfigs().toMutableList()
        val configToDelete = currentConfigs.find { it.id == serverId }
        
        if (configToDelete == null) {
            Log.w(TAG, "未找到指定的服务器配置: $serverId")
            return false
        }
        
        // 不能删除最后一个配置
        if (currentConfigs.size <= 1) {
            Log.w(TAG, "不能删除最后一个服务器配置")
            return false
        }
        
        currentConfigs.removeAll { it.id == serverId }
        saveServerConfigs(currentConfigs)
        
        // 如果删除的是当前活动配置，切换到第一个配置
        if (getActiveServerId() == serverId) {
            val firstConfig = currentConfigs.firstOrNull()
            if (firstConfig != null) {
                setActiveServerConfig(firstConfig.id)
            }
        }
        
        Log.i(TAG, "删除服务器配置: ${configToDelete.name}")
        return true
    }
    
    /**
     * 获取当前活动的服务器配置
     */
    fun getActiveServerConfig(): ServerConfig? {
        val activeId = getActiveServerId()
        return if (activeId != null) {
            getServerConfigs().find { it.id == activeId }
        } else {
            // 如果没有活动配置，返回第一个或默认配置
            val configs = getServerConfigs()
            configs.find { it.isDefault } ?: configs.firstOrNull()
        }
    }
    
    /**
     * 设置当前活动的服务器配置
     */
    fun setActiveServerConfig(serverId: String): Boolean {
        val configs = getServerConfigs()
        val targetConfig = configs.find { it.id == serverId }
        
        if (targetConfig == null) {
            Log.w(TAG, "未找到指定的服务器配置: $serverId")
            return false
        }
        
        prefs.edit()
            .putString(KEY_ACTIVE_SERVER_ID, serverId)
            .apply()
            
        _serverUrl.value = targetConfig.url
        _activeServerConfig.value = targetConfig
        
        Log.i(TAG, "切换到服务器: ${targetConfig.name}")
        return true
    }
    
    /**
     * 获取当前活动服务器ID
     */
    private fun getActiveServerId(): String? {
        return prefs.getString(KEY_ACTIVE_SERVER_ID, null)
    }
    
    /**
     * 获取默认服务器配置列表
     */
    private fun getDefaultServerConfigs(): List<ServerConfig> {
        val defaultConfigs = ServerConfig.getDefaultConfigs()
        
        // 如果有传统配置，尝试迁移
        val legacyUrl = prefs.getString(KEY_SERVER_URL, null)
        if (legacyUrl != null && legacyUrl != DEFAULT_SERVER_URL) {
            val customConfig = ServerConfig(
                id = "migrated_legacy",
                name = "自定义服务器",
                url = legacyUrl,
                description = "从旧版本迁移"
            )
            return defaultConfigs + customConfig
        }
        
        return defaultConfigs
    }
    
    /**
     * 检查是否需要初始化服务器配置
     */
    fun ensureServerConfigsInitialized() {
        val configs = getServerConfigs()
        if (configs.isEmpty()) {
            Log.i(TAG, "初始化默认服务器配置")
            val defaultConfigs = getDefaultServerConfigs()
            saveServerConfigs(defaultConfigs)
            
            // 设置默认活动服务器
            val defaultConfig = defaultConfigs.find { it.isDefault } ?: defaultConfigs.firstOrNull()
            if (defaultConfig != null) {
                setActiveServerConfig(defaultConfig.id)
            }
        }
    }
    
    /**
     * 验证结果数据类
     */
    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String?
    )
}
