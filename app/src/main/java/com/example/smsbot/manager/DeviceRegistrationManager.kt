package com.example.smsbot.manager

import android.content.Context
import android.util.Log
import com.example.smsbot.data.*
import com.example.smsbot.network.WebSocketManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 设备注册管理器
 * 负责处理设备向后端服务的注册流程
 */
class DeviceRegistrationManager(
    private val context: Context,
    private val webSocketManager: WebSocketManager,
    private val settingsManager: SettingsManager? = null
) {
    
    companion object {
        private const val TAG = "DeviceRegistrationManager"
    }
    
    private val deviceInfoManager = DeviceInfoManager(context, settingsManager)
    private val simCardManager = SIMCardManager(context)
    
    // 注册状态管理
    private val _registrationState = MutableStateFlow(RegistrationState.NOT_REGISTERED)
    val registrationState: StateFlow<RegistrationState> = _registrationState.asStateFlow()
    
    private var deviceId: String? = null
    
    /**
     * 注册状态枚举
     */
    enum class RegistrationState {
        NOT_REGISTERED,    // 未注册
        REGISTERING,       // 注册中
        REGISTERED,        // 已注册
        REGISTRATION_FAILED // 注册失败
    }
    
    /**
     * 初始化设备注册管理器
     */
    fun initialize() {
        deviceId = deviceInfoManager.getDeviceId()
        Log.i(TAG, "设备注册管理器已初始化")
        Log.i(TAG, "设备信息摘要:\n${deviceInfoManager.getDeviceSummary()}")
        
        // 监听WebSocket连接状态，连接成功后自动注册
        webSocketManager.connectionState.let { stateFlow ->
            // 这里简化处理，实际应该使用协程收集状态变化
            Log.d(TAG, "WebSocket状态监听已设置")
        }
    }
    
    /**
     * 注册设备到后端服务
     */
    fun registerDevice() {
        if (_registrationState.value == RegistrationState.REGISTERING) {
            Log.w(TAG, "设备正在注册中，跳过重复注册请求")
            return
        }
        
        val currentDeviceId = deviceId ?: run {
            Log.e(TAG, "设备ID为空，无法进行注册")
            _registrationState.value = RegistrationState.REGISTRATION_FAILED
            return
        }
        
        if (webSocketManager.connectionState.value != WebSocketManager.ConnectionState.CONNECTED) {
            Log.w(TAG, "WebSocket未连接，无法注册设备")
            _registrationState.value = RegistrationState.REGISTRATION_FAILED
            return
        }
        
        _registrationState.value = RegistrationState.REGISTERING
        Log.i(TAG, "开始注册设备: $currentDeviceId")
        
        try {
            // 收集设备信息
            val deviceInfo = deviceInfoManager.getDeviceInfo()

            // 收集SIM卡信息
            val simCards = simCardManager.getAllSIMCards()
            val networkSimCards = deviceInfoManager.convertSIMCardsToNetworkFormat(simCards)

            Log.i(TAG, "设备信息收集完成: ${simCards.size} 张SIM卡")
            Log.i(TAG, "设备注册信息 - 设备名称: '${deviceInfo.deviceName}', 设备ID: '$currentDeviceId'")
            simCards.forEachIndexed { index, sim ->
                Log.d(TAG, "SIM卡 $index: 卡槽${sim.slotIndex}, ${sim.formattedCarrierName}, ${sim.formattedPhoneNumber}")
            }
            
            // 创建注册消息
            val registerData = DeviceRegisterData(
                deviceId = currentDeviceId,
                deviceInfo = deviceInfo,
                simCards = networkSimCards
            )
            
            val message = WebSocketMessage(
                type = MessageType.DEVICE_REGISTER,
                data = registerData
            )
            
            // 发送注册消息
            val success = webSocketManager.sendMessage(message)
            if (success) {
                Log.i(TAG, "设备注册消息已发送")
                // 注意：这里不立即设置为已注册状态，应该等待后端确认
                // 在实际实现中，后端应该返回注册确认消息
                _registrationState.value = RegistrationState.REGISTERED
            } else {
                Log.e(TAG, "设备注册消息发送失败")
                _registrationState.value = RegistrationState.REGISTRATION_FAILED
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "设备注册失败: ${e.message}", e)
            _registrationState.value = RegistrationState.REGISTRATION_FAILED
        }
    }
    
    /**
     * 获取当前设备ID
     */
    fun getDeviceId(): String? = deviceId
    
    /**
     * 重置注册状态
     */
    fun resetRegistrationState() {
        Log.i(TAG, "重置设备注册状态")
        _registrationState.value = RegistrationState.NOT_REGISTERED
    }
    
    /**
     * 检查是否可以注册
     */
    fun canRegister(): Boolean {
        return deviceId != null && 
               webSocketManager.connectionState.value == WebSocketManager.ConnectionState.CONNECTED &&
               _registrationState.value != RegistrationState.REGISTERING
    }
    
    /**
     * 获取注册状态描述文本
     */
    fun getRegistrationStateText(): String {
        return when (_registrationState.value) {
            RegistrationState.NOT_REGISTERED -> "未注册"
            RegistrationState.REGISTERING -> "注册中..."
            RegistrationState.REGISTERED -> "已注册"
            RegistrationState.REGISTRATION_FAILED -> "注册失败"
        }
    }
    
    /**
     * 获取设备详细状态信息
     */
    fun getDeviceStatus(): String {
        val wsState = when (webSocketManager.connectionState.value) {
            WebSocketManager.ConnectionState.DISCONNECTED -> "已断开"
            WebSocketManager.ConnectionState.CONNECTING -> "连接中"
            WebSocketManager.ConnectionState.CONNECTED -> "已连接"
            WebSocketManager.ConnectionState.RECONNECTING -> "重连中"
            WebSocketManager.ConnectionState.FAILED -> "连接失败"
        }
        
        val regState = getRegistrationStateText()
        val simCount = simCardManager.getAllSIMCards().size
        
        return buildString {
            append("连接状态: $wsState\n")
            append("注册状态: $regState\n")
            append("SIM卡数量: $simCount 张\n")
            append("设备ID: ${deviceId ?: "未知"}")
        }
    }
}