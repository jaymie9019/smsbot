package com.example.smsbot.data

/**
 * 服务器配置数据类
 * 用于管理多个WebSocket服务器地址
 */
data class ServerConfig(
    val id: String,                     // 唯一标识符
    val name: String,                   // 显示名称
    val url: String,                    // WebSocket服务器地址
    val isDefault: Boolean = false,     // 是否为默认服务器
    val createdAt: Long = System.currentTimeMillis(), // 创建时间
    val description: String = ""        // 服务器描述
) {
    companion object {
        /**
         * 创建默认的服务器配置列表
         */
        fun getDefaultConfigs(): List<ServerConfig> {
            return listOf(
                ServerConfig(
                    id = "default_local",
                    name = "本地服务器",
                    url = "ws://192.168.120.98:8080/resource/websocket/device",
                    isDefault = true,
                    description = "默认的本地开发服务器"
                ),
                ServerConfig(
                    id = "local_3000",
                    name = "本地3000端口",
                    url = "ws://localhost:3000/ws",
                    description = "本地开发服务器 - 3000端口"
                ),
                ServerConfig(
                    id = "local_8080",
                    name = "本地8080端口", 
                    url = "ws://localhost:8080/ws",
                    description = "本地开发服务器 - 8080端口"
                )
            )
        }
        
        /**
         * 验证服务器URL格式
         */
        fun validateUrl(url: String): ValidationResult {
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
                return ValidationResult(false, "服务器地址格式验证失败: ${e.message}")
            }
            
            return ValidationResult(true, null)
        }
        
        /**
         * 生成唯一ID
         */
        fun generateId(): String {
            return "server_${System.currentTimeMillis()}_${(1000..9999).random()}"
        }
    }
    
    /**
     * 获取服务器简短描述
     */
    fun getShortDescription(): String {
        return if (description.isNotBlank()) {
            description
        } else {
            // 从URL中提取简短描述
            try {
                val uri = java.net.URI(url)
                "${uri.host}:${uri.port}"
            } catch (e: Exception) {
                url
            }
        }
    }
    
    /**
     * 检查是否与另一个配置URL相同
     */
    fun hasSameUrl(other: ServerConfig): Boolean {
        return url.trim().lowercase() == other.url.trim().lowercase()
    }
    
    /**
     * 验证结果数据类
     */
    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String?
    )
}