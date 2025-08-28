package com.example.smsbot.manager

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * 电池优化辅助工具
 * 处理各厂商的电池优化白名单和省电模式设置
 * 提供统一的接口来请求用户关闭电池优化
 */
class BatteryOptimizationHelper(private val context: Context) {

    companion object {
        private const val TAG = "BatteryOptimizationHelper"
        
        // 各厂商的电池优化设置页面
        private val MANUFACTURER_BATTERY_SETTINGS = mapOf(
            "xiaomi" to listOf(
                "com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity",
                "com.miui.securitycenter/com.miui.powercenter.PowerSettings",
                "com.miui.powerkeeper/com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            ),
            "huawei" to listOf(
                "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.huawei.systemmanager/com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
                "com.huawei.systemmanager/com.huawei.systemmanager.power.ui.HwPowerManagerActivity"
            ),
            "oppo" to listOf(
                "com.coloros.safecenter/com.coloros.safecenter.permission.startup.FakeActivity",
                "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity",
                "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity"
            ),
            "vivo" to listOf(
                "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
                "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.iqoo.secure/com.iqoo.secure.safeguard.SoftwareManagerActivity"
            ),
            "oneplus" to listOf(
                "com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
                "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity"
            ),
            "samsung" to listOf(
                "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity",
                "com.samsung.android.sm/com.samsung.android.sm.ui.ram.AutoRunActivity"
            ),
            "meizu" to listOf(
                "com.meizu.safe/com.meizu.safe.security.SHOW_APPSEC",
                "com.meizu.safe/com.meizu.safe.powerui.PowerAppPermissionActivity"
            ),
            "letv" to listOf(
                "com.letv.android.letvsafe/com.letv.android.letvsafe.AutobootManageActivity"
            ),
            "honor" to listOf(
                "com.hihonor.systemmanager/com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
            )
        )
    }

    /**
     * 检查是否在电池优化白名单中
     */
    fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                powerManager.isIgnoringBatteryOptimizations(context.packageName)
            } else {
                true // Android 6.0以下没有电池优化
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查电池优化白名单失败: ${e.message}")
            false
        }
    }

    /**
     * 请求用户将应用添加到电池优化白名单
     */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (isIgnoringBatteryOptimizations()) {
                    Log.i(TAG, "应用已在电池优化白名单中")
                    return true
                }

                Log.i(TAG, "请求用户添加应用到电池优化白名单")
                
                val intent = Intent().apply {
                    action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                
                context.startActivity(intent)
                true
            } else {
                Log.i(TAG, "Android版本无需电池优化设置")
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "请求电池优化白名单失败: ${e.message}")
            
            // 如果直接请求失败，尝试打开系统电池优化设置页面
            openSystemBatteryOptimizationSettings()
        }
    }

    /**
     * 打开系统电池优化设置页面
     */
    fun openSystemBatteryOptimizationSettings(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                Log.i(TAG, "打开系统电池优化设置页面")
                true
            } else {
                Log.i(TAG, "Android版本无需电池优化设置")
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "打开系统电池优化设置失败: ${e.message}")
            false
        }
    }

    /**
     * 检测设备厂商
     */
    fun getDeviceManufacturer(): String {
        return Build.MANUFACTURER.lowercase().trim()
    }

    /**
     * 获取厂商特定的电池优化建议
     */
    fun getManufacturerSpecificAdvice(): BatteryOptimizationAdvice {
        val manufacturer = getDeviceManufacturer()
        
        return when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "MIUI (小米/红米)",
                    steps = listOf(
                        "打开「安全中心」应用",
                        "进入「应用管理」→「权限」→「自启动管理」",
                        "找到SMS Bot，开启自启动权限",
                        "返回「应用管理」，进入「省电优化」",
                        "找到SMS Bot，选择「无限制」",
                        "在「后台应用管理」中，设置SMS Bot为「无限制」"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.HIGH
                )
            }
            
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "EMUI/HarmonyOS (华为/荣耀)",
                    steps = listOf(
                        "打开「设置」→「应用」→「应用启动管理」",
                        "找到SMS Bot，关闭「自动管理」",
                        "手动开启「允许自启动」、「允许关联启动」、「允许后台活动」",
                        "进入「设置」→「电池」→「应用耗电管理」",
                        "找到SMS Bot，选择「不优化」",
                        "在「锁屏清理应用」中，将SMS Bot设为保护状态"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.HIGH
                )
            }
            
            manufacturer.contains("oppo") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "ColorOS (OPPO)",
                    steps = listOf(
                        "打开「设置」→「电池」→「高耗电应用优化」",
                        "找到SMS Bot，选择「不优化」",
                        "打开「手机管家」→「权限隐私」→「自启动管理」",
                        "开启SMS Bot的自启动权限",
                        "在「应用冻结」中，确保SMS Bot未被冻结"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.MEDIUM
                )
            }
            
            manufacturer.contains("vivo") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "OriginOS/FuntouchOS (vivo)",
                    steps = listOf(
                        "打开「设置」→「电池」→「后台高耗电」",
                        "找到SMS Bot，允许后台高耗电",
                        "打开「i管家」→「应用管理」→「自启动管理」",
                        "开启SMS Bot的自启动权限",
                        "在「应用行为记录」中，设置SMS Bot为信任应用"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.MEDIUM
                )
            }
            
            manufacturer.contains("oneplus") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "OxygenOS (OnePlus)",
                    steps = listOf(
                        "打开「设置」→「电池」→「电池优化」",
                        "切换到「所有应用」，找到SMS Bot",
                        "选择「不优化」",
                        "在「应用启动管理」中，开启SMS Bot自启动"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.LOW
                )
            }
            
            manufacturer.contains("samsung") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "One UI (三星)",
                    steps = listOf(
                        "打开「设置」→「设备照料」→「电池」→「应用电池用量」",
                        "找到SMS Bot，选择「优化电池用量」→「关闭」",
                        "在「设置」→「应用」→SMS Bot →「电池」",
                        "选择「无限制」",
                        "在「设置」→「应用」→右上角三个点→「特殊访问权限」",
                        "选择「优化电池用量」，将SMS Bot设为「不优化」"
                    ),
                    hasManualSettings = false,
                    riskLevel = RiskLevel.LOW
                )
            }
            
            manufacturer.contains("meizu") -> {
                BatteryOptimizationAdvice(
                    manufacturer = "Flyme (魅族)",
                    steps = listOf(
                        "打开「手机管家」→「权限管理」→「后台管理」",
                        "找到SMS Bot，设为「允许后台运行」",
                        "在「省电管理」中，将SMS Bot设为「性能模式」"
                    ),
                    hasManualSettings = true,
                    riskLevel = RiskLevel.MEDIUM
                )
            }
            
            else -> {
                BatteryOptimizationAdvice(
                    manufacturer = "原生Android/其他",
                    steps = listOf(
                        "打开「设置」→「电池」→「电池优化」",
                        "切换到「所有应用」，找到SMS Bot",
                        "选择「不优化」或「忽略电池优化」",
                        "确认设置生效"
                    ),
                    hasManualSettings = false,
                    riskLevel = RiskLevel.LOW
                )
            }
        }
    }

    /**
     * 尝试打开厂商特定的电池优化设置页面
     */
    fun openManufacturerBatterySettings(): Boolean {
        val manufacturer = getDeviceManufacturer()
        val settings = MANUFACTURER_BATTERY_SETTINGS[manufacturer] ?: return false
        
        var success = false
        
        for (settingPath in settings) {
            try {
                val parts = settingPath.split("/")
                if (parts.size == 2) {
                    val intent = Intent().apply {
                        setClassName(parts[0], parts[1])
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    
                    // 检查是否可以处理这个Intent
                    val packageManager = context.packageManager
                    val resolveInfo = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    
                    if (resolveInfo != null) {
                        context.startActivity(intent)
                        Log.i(TAG, "成功打开厂商电池优化设置: $settingPath")
                        success = true
                        break
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "无法打开厂商设置 $settingPath: ${e.message}")
            }
        }
        
        // 如果厂商特定设置失败，回退到系统设置
        return if (success) {
            true
        } else {
            Log.i(TAG, "厂商特定设置失败，回退到系统设置")
            openSystemBatteryOptimizationSettings()
        }
    }

    /**
     * 检查是否有必要的权限
     */
    fun hasRequiredPermissions(): List<String> {
        val missingPermissions = mutableListOf<String>()
        
        // 检查REQUEST_IGNORE_BATTERY_OPTIMIZATIONS权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val permission = android.Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
            if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(permission)
            }
        }
        
        return missingPermissions
    }

    /**
     * 获取电池优化状态报告
     */
    fun getBatteryOptimizationReport(): BatteryOptimizationReport {
        val isIgnoring = isIgnoringBatteryOptimizations()
        val manufacturer = getDeviceManufacturer()
        val advice = getManufacturerSpecificAdvice()
        val missingPermissions = hasRequiredPermissions()
        
        return BatteryOptimizationReport(
            isIgnoringBatteryOptimizations = isIgnoring,
            deviceManufacturer = manufacturer,
            advice = advice,
            missingPermissions = missingPermissions,
            requiresManualConfiguration = advice.riskLevel != RiskLevel.LOW,
            systemInfo = SystemInfo(
                androidVersion = Build.VERSION.RELEASE,
                apiLevel = Build.VERSION.SDK_INT,
                deviceModel = Build.MODEL,
                manufacturer = Build.MANUFACTURER
            )
        )
    }

    // ==================== 数据类和枚举定义 ====================

    /**
     * 风险等级
     */
    enum class RiskLevel {
        LOW,    // 低风险，系统设置通常足够
        MEDIUM, // 中风险，可能需要额外设置
        HIGH    // 高风险，通常需要多步骤手动配置
    }

    /**
     * 电池优化建议
     */
    data class BatteryOptimizationAdvice(
        val manufacturer: String,
        val steps: List<String>,
        val hasManualSettings: Boolean, // 是否有厂商特定设置页面
        val riskLevel: RiskLevel
    )

    /**
     * 系统信息
     */
    data class SystemInfo(
        val androidVersion: String,
        val apiLevel: Int,
        val deviceModel: String,
        val manufacturer: String
    )

    /**
     * 电池优化状态报告
     */
    data class BatteryOptimizationReport(
        val isIgnoringBatteryOptimizations: Boolean,
        val deviceManufacturer: String,
        val advice: BatteryOptimizationAdvice,
        val missingPermissions: List<String>,
        val requiresManualConfiguration: Boolean,
        val systemInfo: SystemInfo
    )
}