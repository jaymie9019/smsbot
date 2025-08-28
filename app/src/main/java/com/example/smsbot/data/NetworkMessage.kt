package com.example.smsbot.data

import com.google.gson.annotations.SerializedName

/**
 * WebSocket 消息基础结构
 */
data class WebSocketMessage(
    @SerializedName("type")
    val type: String,

    @SerializedName("data")
    val data: Any,

    @SerializedName("timestamp")
    val timestamp: String? = null,  // 改为String类型以支持ISO 8601格式

    @SerializedName("message_id")
    val messageId: String? = null   // 添加message_id字段
)

/**
 * 设备注册消息数据
 */
data class DeviceRegisterData(
    @SerializedName("device_id")
    val deviceId: String,
    
    @SerializedName("device_info")
    val deviceInfo: DeviceInfo,
    
    @SerializedName("sim_cards")
    val simCards: List<SIMCardNetworkInfo>
)

/**
 * 设备信息
 */
data class DeviceInfo(
    @SerializedName("device_name")
    val deviceName: String,
    
    @SerializedName("android_version")
    val androidVersion: String,
    
    @SerializedName("api_level")
    val apiLevel: Int,
    
    @SerializedName("manufacturer")
    val manufacturer: String,
    
    @SerializedName("model")
    val model: String,
    
    @SerializedName("app_version")
    val appVersion: String = "1.0"
)

/**
 * 网络传输的 SIM 卡信息
 */
data class SIMCardNetworkInfo(
    @SerializedName("subscription_id")
    val subscriptionId: Int,
    
    @SerializedName("slot_index")
    val slotIndex: Int,
    
    @SerializedName("phone_number")
    val phoneNumber: String?,
    
    @SerializedName("carrier_name") 
    val carrierName: String?,
    
    @SerializedName("display_name")
    val displayName: String?,
    
    @SerializedName("country_iso")
    val countryIso: String?,
    
    @SerializedName("is_active")
    val isActive: Boolean = true
)

/**
 * 短信发送任务数据
 */
data class SMSSendTaskData(
    @SerializedName("task_id")
    val taskId: String,
    
    @SerializedName("phone_number")
    val phoneNumber: String,
    
    @SerializedName("message")
    val message: String,
    
    @SerializedName("sim_slot")
    val simSlot: Int
)

/**
 * 短信发送确认数据
 */
data class SMSSentConfirmData(
    @SerializedName("task_id")
    val taskId: String,
    
    @SerializedName("status")
    val status: String, // "success" | "failed"
    
    @SerializedName("error_message")
    val errorMessage: String? = null,
    
    @SerializedName("sent_at")
    val sentAt: Long = System.currentTimeMillis()
)

/**
 * 心跳数据 - 与注册数据结构统一
 */
data class HeartbeatData(
    @SerializedName("device_id")
    val deviceId: String,

    @SerializedName("status")
    val status: String = "online",

    @SerializedName("device_info")
    val deviceInfo: DeviceInfo,

    @SerializedName("sim_cards")
    val simCards: List<SIMCardNetworkInfo>
)

/**
 * 消息类型常量
 */
object MessageType {
    const val DEVICE_REGISTER = "device_register"
    const val HEARTBEAT = "heartbeat"
    const val SMS_SEND_COMMAND = "sms_send_command"
    const val SMS_SENT_CONFIRM = "sms_sent_confirm"
}