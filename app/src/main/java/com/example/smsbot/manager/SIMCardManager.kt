package com.example.smsbot.manager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.app.ActivityCompat
import com.example.smsbot.data.SIMCardInfo

class SIMCardManager(private val context: Context) {
    
    private val subscriptionManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    
    fun getAllSIMCards(): List<SIMCardInfo> {
        if (!hasRequiredPermissions()) {
            return emptyList()
        }
        
        return try {
            val activeSubscriptions = subscriptionManager.activeSubscriptionInfoList ?: return emptyList()
            
            activeSubscriptions.map { subscriptionInfo ->
                createSIMCardInfo(subscriptionInfo)
            }
        } catch (e: SecurityException) {
            emptyList()
        }
    }
    
    private fun createSIMCardInfo(subscriptionInfo: SubscriptionInfo): SIMCardInfo {
        return SIMCardInfo(
            subscriptionId = subscriptionInfo.subscriptionId,
            slotIndex = subscriptionInfo.simSlotIndex,
            phoneNumber = getPhoneNumber(subscriptionInfo),
            carrierName = subscriptionInfo.carrierName?.toString(),
            displayName = subscriptionInfo.displayName?.toString(),
            countryIso = subscriptionInfo.countryIso,
            isActive = true
        )
    }
    
    private fun getPhoneNumber(subscriptionInfo: SubscriptionInfo): String? {
        return try {
            if (hasPhoneNumberPermission()) {
                subscriptionInfo.number?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
    
    fun hasRequiredPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }
    
    private fun hasPhoneNumberPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // API 26+ 需要 READ_PHONE_NUMBERS 权限
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_NUMBERS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            // API 26 以下版本不需要此权限，直接返回 true
            true
        }
    }
    
    fun getDefaultSMSSubscriptionId(): Int {
        return try {
            SubscriptionManager.getDefaultSmsSubscriptionId()
        } catch (e: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
    }
}