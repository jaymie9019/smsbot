package com.example.smsbot.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.smsbot.service.KeepAliveJobService
import com.example.smsbot.service.SMSBotForegroundService

/**
 * 开机自启动接收器
 * 在设备启动完成后自动启动保活服务
 */
class BootCompletedReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.i(TAG, "收到广播: $action")

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                handleBootCompleted(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_PACKAGE_REPLACED -> {
                if (intent.data?.schemeSpecificPart == context.packageName) {
                    handlePackageReplaced(context)
                }
            }
        }
    }

    /**
     * 处理开机完成
     */
    private fun handleBootCompleted(context: Context) {
        try {
            Log.i(TAG, "设备开机完成，启动保活服务")
            
            // 启动前台服务
            SMSBotForegroundService.startService(context)
            
            // 调度保活任务服务 (Android 5.0+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                KeepAliveJobService.scheduleJob(context)
            }
            
            Log.i(TAG, "保活服务启动完成")
            
        } catch (e: Exception) {
            Log.e(TAG, "开机启动服务失败: ${e.message}", e)
        }
    }

    /**
     * 处理应用更新
     */
    private fun handlePackageReplaced(context: Context) {
        try {
            Log.i(TAG, "应用已更新，重新启动保活服务")
            
            // 启动前台服务
            SMSBotForegroundService.startService(context)
            
            // 调度保活任务服务 (Android 5.0+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                KeepAliveJobService.scheduleJob(context)
            }
            
            Log.i(TAG, "保活服务重新启动完成")
            
        } catch (e: Exception) {
            Log.e(TAG, "应用更新后启动服务失败: ${e.message}", e)
        }
    }
}