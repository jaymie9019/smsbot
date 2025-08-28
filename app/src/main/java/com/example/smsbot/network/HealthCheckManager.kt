package com.example.smsbot.network

import android.util.Log
import kotlinx.coroutines.*
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 健康检查管理器
 * 负责检查后端服务器的健康状态
 */
class HealthCheckManager {
    
    companion object {
        private const val TAG = "HealthCheckManager"
        private const val HEALTH_CHECK_TIMEOUT = 5000L // 5秒超时
    }
    
    private val client = OkHttpClient.Builder()
        .connectTimeout(HEALTH_CHECK_TIMEOUT, TimeUnit.MILLISECONDS)
        .readTimeout(HEALTH_CHECK_TIMEOUT, TimeUnit.MILLISECONDS)
        .writeTimeout(HEALTH_CHECK_TIMEOUT, TimeUnit.MILLISECONDS)
        .build()
    
    /**
     * 健康检查结果
     */
    data class HealthCheckResult(
        val isHealthy: Boolean,
        val responseTime: Long = 0L,
        val errorMessage: String? = null,
        val serverInfo: ServerInfo? = null
    )
    
    /**
     * 服务器信息
     */
    data class ServerInfo(
        val name: String?,
        val version: String?,
        val environment: String?,
        val timestamp: String?
    )
    
    /**
     * 执行健康检查
     */
    suspend fun checkHealth(serverUrl: String): HealthCheckResult = withContext(Dispatchers.IO) {
        // 根据 WebSocket 地址构建对应的健康检查地址
        val healthUrl = when {
            serverUrl.contains("/resource/websocket/device") -> {
                serverUrl.replace("ws://", "http://")
                    .replace("/resource/websocket/device", "/device-websocket/health")
            }
            serverUrl.contains("/ws") -> {
                serverUrl.replace("ws://", "http://").replace("/ws", "/health")
            }
            else -> {
                serverUrl.replace("ws://", "http://") + "/device-websocket/health"
            }
        }
        Log.i(TAG, "开始健康检查: $healthUrl")
        
        val startTime = System.currentTimeMillis()
        
        try {
            val request = Request.Builder()
                .url(healthUrl)
                .get()
                .build()
                
            val response = client.newCall(request).execute()
            val responseTime = System.currentTimeMillis() - startTime
            
            response.use {
                if (response.isSuccessful) {
                    val responseBody = response.body?.string()
                    Log.i(TAG, "健康检查成功，响应时间: ${responseTime}ms")
                    Log.d(TAG, "服务器响应: $responseBody")
                    
                    // 尝试解析服务器信息
                    val serverInfo = parseServerInfo(responseBody)
                    
                    HealthCheckResult(
                        isHealthy = true,
                        responseTime = responseTime,
                        serverInfo = serverInfo
                    )
                } else {
                    val errorMsg = "服务器返回错误状态: ${response.code}"
                    Log.w(TAG, "$errorMsg, 响应时间: ${responseTime}ms")
                    
                    HealthCheckResult(
                        isHealthy = false,
                        responseTime = responseTime,
                        errorMessage = errorMsg
                    )
                }
            }
        } catch (e: IOException) {
            val responseTime = System.currentTimeMillis() - startTime
            val errorMsg = "网络连接失败: ${e.message}"
            Log.e(TAG, "$errorMsg, 耗时: ${responseTime}ms", e)
            
            HealthCheckResult(
                isHealthy = false,
                responseTime = responseTime,
                errorMessage = errorMsg
            )
        } catch (e: Exception) {
            val responseTime = System.currentTimeMillis() - startTime
            val errorMsg = "健康检查异常: ${e.message}"
            Log.e(TAG, "$errorMsg, 耗时: ${responseTime}ms", e)
            
            HealthCheckResult(
                isHealthy = false,
                responseTime = responseTime,
                errorMessage = errorMsg
            )
        }
    }
    
    /**
     * 解析服务器信息（简单的JSON解析）
     */
    private fun parseServerInfo(responseBody: String?): ServerInfo? {
        if (responseBody == null) return null
        
        return try {
            // 简单的字符串解析，避免引入复杂的JSON库
            val name = extractJsonValue(responseBody, "name")
            val version = extractJsonValue(responseBody, "version") 
            val environment = extractJsonValue(responseBody, "environment")
            val timestamp = extractJsonValue(responseBody, "timestamp")
            
            if (name != null || version != null) {
                ServerInfo(name, version, environment, timestamp)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "解析服务器信息失败: ${e.message}")
            null
        }
    }
    
    /**
     * 从JSON字符串中提取指定字段的值
     */
    private fun extractJsonValue(json: String, key: String): String? {
        return try {
            val pattern = "\"$key\"\\s*:\\s*\"([^\"]+)\"".toRegex()
            val match = pattern.find(json)
            match?.groupValues?.get(1)
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * 批量健康检查（用于检查多个服务器）
     */
    suspend fun checkMultipleHealth(serverUrls: List<String>): Map<String, HealthCheckResult> {
        return serverUrls.associateWith { url ->
            checkHealth(url)
        }
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        // OkHttp客户端会自动清理连接池
        Log.i(TAG, "健康检查管理器资源已清理")
    }
}