package com.example.smsbot.manager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.util.Log
import java.util.*

/**
 * 位置服务保活策略
 * 通过定期请求位置更新来保持应用活跃状态
 * 需要位置权限才能使用
 */
class LocationKeepAlive(private val context: Context) : KeepAliveManager.KeepAliveStrategy {
    
    companion object {
        private const val TAG = "LocationKeepAlive"
        private const val REQUEST_INTERVAL = 10 * 60 * 1000L // 10分钟间隔
        private const val LOCATION_TIMEOUT = 30 * 1000L // 30秒超时
    }
    
    override val name: String = "Location"
    override val isLowPower: Boolean = false // 位置请求有一定耗电
    
    private var timer: Timer? = null
    private var isRunning = false
    private var lastActiveTime = 0L
    
    // 位置管理器
    private val locationManager by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }
    
    // 位置请求统计
    private var locationRequestCount = 0
    private var locationSuccessCount = 0
    private var locationFailCount = 0
    
    override fun start(): Boolean {
        if (isRunning) {
            Log.w(TAG, "位置保活策略已在运行")
            return true
        }
        
        // 检查位置权限
        if (!hasLocationPermission()) {
            Log.w(TAG, "缺少位置权限，无法启动位置保活策略")
            return false
        }
        
        // 检查位置服务是否可用
        if (!isLocationServiceAvailable()) {
            Log.w(TAG, "位置服务不可用，无法启动位置保活策略")
            return false
        }
        
        try {
            Log.i(TAG, "启动位置保活策略")
            
            timer = Timer("LocationKeepAlive", true)
            timer?.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    requestSingleLocationUpdate()
                }
            }, 5000, REQUEST_INTERVAL) // 5秒后开始，每10分钟执行一次
            
            isRunning = true
            lastActiveTime = System.currentTimeMillis()
            
            Log.i(TAG, "位置保活策略已启动，请求间隔: ${REQUEST_INTERVAL / 1000}秒")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "启动位置保活策略失败: ${e.message}", e)
            return false
        }
    }
    
    override fun stop() {
        if (!isRunning) {
            Log.w(TAG, "位置保活策略未在运行")
            return
        }
        
        Log.i(TAG, "停止位置保活策略")
        
        try {
            timer?.cancel()
            timer = null
            isRunning = false
            
            Log.i(TAG, "位置保活策略已停止，统计: 请求${locationRequestCount}次, 成功${locationSuccessCount}次, 失败${locationFailCount}次")
        } catch (e: Exception) {
            Log.e(TAG, "停止位置保活策略失败: ${e.message}", e)
        }
    }
    
    override fun isActive(): Boolean {
        return isRunning && timer != null && hasLocationPermission()
    }
    
    override fun getLastActiveTime(): Long {
        return lastActiveTime
    }
    
    /**
     * 请求单次位置更新
     */
    private fun requestSingleLocationUpdate() {
        if (!hasLocationPermission()) {
            Log.w(TAG, "缺少位置权限，跳过位置请求")
            locationFailCount++
            return
        }
        
        try {
            locationRequestCount++
            
            // 选择最佳的位置提供者
            val provider = getBestLocationProvider()
            if (provider == null) {
                Log.w(TAG, "没有可用的位置提供者")
                locationFailCount++
                return
            }
            
            // 创建位置监听器
            val locationListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    locationSuccessCount++
                    lastActiveTime = System.currentTimeMillis()
                    
                    Log.v(TAG, "获取位置成功: ${location.provider}, 精度: ${location.accuracy}m")
                    
                    // 获取到位置后立即移除监听器
                    try {
                        locationManager.removeUpdates(this)
                    } catch (e: SecurityException) {
                        Log.w(TAG, "移除位置监听器失败: ${e.message}")
                    }
                }
                
                override fun onProviderEnabled(provider: String) {
                    Log.d(TAG, "位置提供者启用: $provider")
                }
                
                override fun onProviderDisabled(provider: String) {
                    Log.d(TAG, "位置提供者禁用: $provider")
                }
                
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {
                    Log.d(TAG, "位置提供者状态变化: $provider, status: $status")
                }
            }
            
            // 请求位置更新
            locationManager.requestSingleUpdate(provider, locationListener, null)
            
            Log.v(TAG, "位置更新请求已发送: $provider")
            
            // 设置超时，避免监听器泄露
            Timer().schedule(object : TimerTask() {
                override fun run() {
                    try {
                        locationManager.removeUpdates(locationListener)
                        Log.v(TAG, "位置请求超时，移除监听器")
                    } catch (e: SecurityException) {
                        Log.w(TAG, "超时移除位置监听器失败: ${e.message}")
                    }
                }
            }, LOCATION_TIMEOUT)
            
        } catch (e: SecurityException) {
            locationFailCount++
            Log.w(TAG, "位置权限不足: ${e.message}")
        } catch (e: Exception) {
            locationFailCount++
            Log.e(TAG, "请求位置更新失败: ${e.message}", e)
        }
    }
    
    /**
     * 获取最佳的位置提供者
     */
    private fun getBestLocationProvider(): String? {
        return try {
            when {
                // 优先使用网络定位（耗电较少）
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> {
                    LocationManager.NETWORK_PROVIDER
                }
                // 其次使用GPS定位
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> {
                    LocationManager.GPS_PROVIDER
                }
                // 最后使用被动定位
                locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER) -> {
                    LocationManager.PASSIVE_PROVIDER
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "获取位置提供者失败: ${e.message}")
            null
        }
    }
    
    /**
     * 检查位置权限
     */
    private fun hasLocationPermission(): Boolean {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == 
                PackageManager.PERMISSION_GRANTED ||
               context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == 
                PackageManager.PERMISSION_GRANTED
    }
    
    /**
     * 检查位置服务是否可用
     */
    private fun isLocationServiceAvailable(): Boolean {
        return try {
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)
        } catch (e: Exception) {
            Log.w(TAG, "检查位置服务失败: ${e.message}")
            false
        }
    }
    
    /**
     * 获取位置保活统计信息
     */
    fun getStatistics(): LocationKeepAliveStats {
        return LocationKeepAliveStats(
            locationRequestCount = locationRequestCount,
            locationSuccessCount = locationSuccessCount,
            locationFailCount = locationFailCount,
            successRate = if (locationRequestCount > 0) {
                (locationSuccessCount.toDouble() / locationRequestCount * 100).toInt()
            } else 0,
            hasPermission = hasLocationPermission(),
            isServiceAvailable = isLocationServiceAvailable(),
            isActive = isActive(),
            lastActiveTime = lastActiveTime
        )
    }
    
    /**
     * 位置保活统计信息
     */
    data class LocationKeepAliveStats(
        val locationRequestCount: Int,
        val locationSuccessCount: Int,
        val locationFailCount: Int,
        val successRate: Int, // 成功率百分比
        val hasPermission: Boolean,
        val isServiceAvailable: Boolean,
        val isActive: Boolean,
        val lastActiveTime: Long
    )
}