package com.example.smsbot.manager

import android.Manifest
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.MultiplePermissionsState
import com.google.accompanist.permissions.rememberMultiplePermissionsState

object PermissionManager {

    val requiredPermissions: List<String>
        get() = buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.SEND_SMS)
            // READ_PHONE_NUMBERS 权限只在 API 26+ 中可用
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
        }
    
    @OptIn(ExperimentalPermissionsApi::class)
    @Composable
    fun RequestPermissions(
        onPermissionsResult: (Boolean) -> Unit
    ): MultiplePermissionsState {
        val permissionsState = rememberMultiplePermissionsState(
            permissions = requiredPermissions
        )
        
        var permissionRequested by remember { mutableStateOf(false) }
        
        LaunchedEffect(permissionsState.allPermissionsGranted) {
            if (permissionsState.allPermissionsGranted) {
                onPermissionsResult(true)
            } else if (permissionRequested && !permissionsState.shouldShowRationale) {
                onPermissionsResult(false)
            }
        }
        
        LaunchedEffect(Unit) {
            if (!permissionsState.allPermissionsGranted && !permissionRequested) {
                permissionRequested = true
                permissionsState.launchMultiplePermissionRequest()
            }
        }
        
        return permissionsState
    }
    
    @OptIn(ExperimentalPermissionsApi::class)
    fun getPermissionStatusText(permissionsState: MultiplePermissionsState): String {
        return when {
            permissionsState.allPermissionsGranted -> "所有权限已授予"
            permissionsState.shouldShowRationale -> "需要权限才能使用此功能"
            else -> "正在请求权限..."
        }
    }
    
    @OptIn(ExperimentalPermissionsApi::class)
    fun getDeniedPermissions(permissionsState: MultiplePermissionsState): List<String> {
        return permissionsState.revokedPermissions.map { permission ->
            when(permission.permission) {
                Manifest.permission.READ_PHONE_STATE -> "读取手机状态"
                Manifest.permission.READ_PHONE_NUMBERS -> "读取手机号码"
                Manifest.permission.SEND_SMS -> "发送短信"
                else -> permission.permission
            }
        }
    }

    /**
     * 检查是否有读取手机号码的权限
     * 在 API 26 以下版本中，此权限不存在，返回 true
     */
    fun hasPhoneNumberPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // API 26+ 需要 READ_PHONE_NUMBERS 权限
            requiredPermissions.contains(Manifest.permission.READ_PHONE_NUMBERS)
        } else {
            // API 26 以下版本不需要此权限
            true
        }
    }
}