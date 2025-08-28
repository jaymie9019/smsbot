package com.example.smsbot.manager

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.smsbot.data.DeviceInfo
import com.example.smsbot.data.SIMCardNetworkInfo
import java.util.*

/**
 * 设备信息管理器
 * 负责收集和管理设备相关信息
 */
class DeviceInfoManager(
    private val context: Context,
    private val settingsManager: SettingsManager? = null
) {
    
    companion object {
        private const val TAG = "DeviceInfoManager"
    }
    
    /**
     * 获取唯一设备ID
     * 使用Android ID作为设备唯一标识
     */
    fun getDeviceId(): String {
        return try {
            val androidId = Settings.Secure.getString(
                context.contentResolver, 
                Settings.Secure.ANDROID_ID
            )
            
            // 如果Android ID为空或默认值，生成一个随机UUID
            if (androidId.isNullOrEmpty() || androidId == "9774d56d682e549c") {
                "smsbot_${UUID.randomUUID().toString().replace("-", "")}"
            } else {
                "smsbot_$androidId"
            }
        } catch (e: Exception) {
            // 异常情况下生成随机ID
            "smsbot_${UUID.randomUUID().toString().replace("-", "")}"
        }
    }
    
    /**
     * 获取设备基本信息
     */
    fun getDeviceInfo(): DeviceInfo {
        val deviceName = getDeviceName()
        Log.i(TAG, "getDeviceInfo() - 最终使用的设备名称: '$deviceName'")

        return DeviceInfo(
            deviceName = deviceName,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            appVersion = getAppVersion()
        )
    }
    
    /**
     * 获取设备名称
     */
    private fun getDeviceName(): String {
        // 优先使用用户自定义的设备名称
        val customName = settingsManager?.getDeviceName()
        val systemName = getSystemDeviceName()

        Log.d(TAG, "获取设备名称 - 自定义名称: $customName, 系统名称: $systemName")

        return customName ?: systemName
    }

    /**
     * 获取系统设备名称
     */
    private fun getSystemDeviceName(): String {
        return try {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
                ?: "${Build.MANUFACTURER} ${Build.MODEL}"
        } catch (e: Exception) {
            "${Build.MANUFACTURER} ${Build.MODEL}"
        }
    }
    
    /**
     * 获取应用版本
     */
    private fun getAppVersion(): String {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }
    
    /**
     * 将本地SIM卡信息转换为网络传输格式
     */
    fun convertSIMCardsToNetworkFormat(simCards: List<com.example.smsbot.data.SIMCardInfo>): List<SIMCardNetworkInfo> {
        return simCards.map { simCard ->
            SIMCardNetworkInfo(
                subscriptionId = simCard.subscriptionId,
                slotIndex = simCard.slotIndex,
                phoneNumber = simCard.phoneNumber,
                carrierName = simCard.carrierName,
                displayName = simCard.displayName,
                countryIso = simCard.countryIso,
                isActive = simCard.isActive
            )
        }
    }
    
    /**
     * 获取设备完整信息摘要（用于日志）
     */
    fun getDeviceSummary(): String {
        val deviceInfo = getDeviceInfo()
        return buildString {
            append("设备ID: ${getDeviceId()}\n")
            append("设备名称: ${deviceInfo.deviceName}\n")
            append("制造商: ${deviceInfo.manufacturer}\n")
            append("型号: ${deviceInfo.model}\n")
            append("Android版本: ${deviceInfo.androidVersion} (API ${deviceInfo.apiLevel})\n")
            append("应用版本: ${deviceInfo.appVersion}")
        }
    }
}