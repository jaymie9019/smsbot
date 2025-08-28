package com.example.smsbot.data

data class SIMCardInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val phoneNumber: String?,
    val carrierName: String?,
    val displayName: String?,
    val countryIso: String?,
    val isActive: Boolean = false
) {
    val formattedSlotInfo: String
        get() = "卡槽 ${slotIndex + 1}"
    
    val formattedPhoneNumber: String
        get() = phoneNumber?.takeIf { it.isNotBlank() } ?: "未知号码"
    
    val formattedCarrierName: String
        get() = carrierName?.takeIf { it.isNotBlank() } ?: "未知运营商"
}