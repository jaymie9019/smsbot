package com.example.smsbot.manager

import android.content.Context
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.example.smsbot.data.SIMCardInfo

class SMSManager(private val context: Context) {
    
    fun sendSMS(
        phoneNumber: String,
        message: String,
        simCardInfo: SIMCardInfo,
        onSuccess: () -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        try {
            android.util.Log.d("SMSManager", "开始发送短信: 号码=$phoneNumber, 内容=$message, SIM卡=${simCardInfo.slotIndex}")

            if (phoneNumber.isBlank()) {
                android.util.Log.e("SMSManager", "手机号码为空")
                onFailure("手机号码不能为空")
                return
            }

            if (message.isBlank()) {
                android.util.Log.e("SMSManager", "短信内容为空")
                onFailure("短信内容不能为空")
                return
            }
            
            val smsManager = if (simCardInfo.subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(simCardInfo.subscriptionId)
            } else {
                SmsManager.getDefault()
            }
            
            // 如果短信内容过长，需要分段发送
            val parts = smsManager.divideMessage(message)
            
            if (parts.size == 1) {
                // 单条短信
                smsManager.sendTextMessage(
                    phoneNumber,
                    null,
                    message,
                    null,
                    null
                )
            } else {
                // 多条短信
                smsManager.sendMultipartTextMessage(
                    phoneNumber,
                    null,
                    parts,
                    null,
                    null
                )
            }
            
            onSuccess()
            
        } catch (e: SecurityException) {
            onFailure("权限不足，无法发送短信")
        } catch (e: Exception) {
            onFailure("发送失败: ${e.message}")
        }
    }
    
    fun validatePhoneNumber(phoneNumber: String): Boolean {
        if (phoneNumber.isBlank()) return false
        
        // 简单的手机号码验证
        val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "")
        
        return when {
            cleanNumber.startsWith("+86") -> cleanNumber.length == 14 && cleanNumber.substring(3).all { it.isDigit() }
            cleanNumber.startsWith("86") -> cleanNumber.length == 13 && cleanNumber.substring(2).all { it.isDigit() }
            cleanNumber.length == 11 -> cleanNumber.all { it.isDigit() } && cleanNumber.startsWith("1")
            else -> cleanNumber.length >= 7 && cleanNumber.all { it.isDigit() }
        }
    }
    
    fun formatPhoneNumber(phoneNumber: String): String {
        val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "")
        
        return when {
            cleanNumber.startsWith("+86") -> cleanNumber
            cleanNumber.startsWith("86") -> "+$cleanNumber"
            cleanNumber.length == 11 && cleanNumber.startsWith("1") -> "+86$cleanNumber"
            else -> cleanNumber
        }
    }
}