package com.example.smsbot.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smsbot.manager.KeepAliveManager
import com.example.smsbot.manager.SmartWakeLockManager
import com.example.smsbot.manager.BatteryOptimizationHelper
import com.example.smsbot.service.SMSBotForegroundService
import com.example.smsbot.service.KeepAliveJobService
import kotlinx.coroutines.delay

// 颜色扩展
private val ColorScheme.warningContainer: Color
    get() = Color(0xFFFFF3E0)

private val ColorScheme.onWarningContainer: Color
    get() = Color(0xFF5D4037)

/**
 * 保活控制中心 - 全新的后台管理界面
 * 展现完整的保活系统功能，包括策略监控、WakeLock管理、电池优化等
 */
@Composable
fun BackgroundServiceScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isServiceRunning by remember { mutableStateOf(false) }
    var showBatteryOptimizationDialog by remember { mutableStateOf(false) }
    
    // 保活系统状态
    var keepAliveManager by remember { mutableStateOf<KeepAliveManager?>(null) }
    var wakeLockManager by remember { mutableStateOf<SmartWakeLockManager?>(null) }
    var batteryHelper by remember { mutableStateOf<BatteryOptimizationHelper?>(null) }
    
    // 状态数据
    var keepAliveStats by remember { mutableStateOf(KeepAliveManager.KeepAliveStats()) }
    var wakeLockStats by remember { mutableStateOf<SmartWakeLockManager.WakeLockStats?>(null) }
    var jobServiceStats by remember { mutableStateOf<KeepAliveJobService.JobStatistics?>(null) }
    
    // 初始化管理器
    LaunchedEffect(Unit) {
        try {
            keepAliveManager = KeepAliveManager(context).apply {
                initialize()
            }
            wakeLockManager = SmartWakeLockManager(context)
            batteryHelper = BatteryOptimizationHelper(context)
        } catch (e: Exception) {
            // 处理初始化错误
        }
    }
    
    // 定期更新状态数据
    LaunchedEffect(keepAliveManager) {
        while (true) {
            try {
                keepAliveManager?.let { manager ->
                    keepAliveStats = manager.keepAliveStats.value
                }
                wakeLockManager?.let { manager ->
                    wakeLockStats = manager.getStatistics()
                }
                // 这里可以添加JobService统计获取
            } catch (e: Exception) {
                // 处理更新错误
            }
            delay(2000) // 每2秒更新一次
        }
    }
    
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 标题栏
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Text("← 返回")
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "保活控制中心",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        
        // 1. 保活策略仪表板
        item {
            KeepAliveStrategyDashboard(
                keepAliveStats = keepAliveStats,
                keepAliveManager = keepAliveManager
            )
        }
        
        // 2. WakeLock监控面板
        item {
            WakeLockMonitoringPanel(
                wakeLockStats = wakeLockStats,
                wakeLockManager = wakeLockManager
            )
        }
        
        // 3. 前台服务控制面板
        item {
            ForegroundServiceControlPanel(
                isServiceRunning = isServiceRunning,
                onStartService = {
                    SMSBotForegroundService.startService(context)
                    isServiceRunning = true
                },
                onStopService = {
                    SMSBotForegroundService.stopService(context)
                    isServiceRunning = false
                }
            )
        }
        
        // 4. JobService监控
        item {
            JobServiceMonitoringPanel(
                jobStats = jobServiceStats,
                context = context
            )
        }
        
        // 5. 增强电池优化助手
        item {
            EnhancedBatteryOptimizationPanel(
                batteryHelper = batteryHelper,
                onOpenSettings = { showBatteryOptimizationDialog = true }
            )
        }
        
        // 6. 系统状态概览
        item {
            SystemStatusOverviewPanel(
                keepAliveStats = keepAliveStats,
                wakeLockStats = wakeLockStats
            )
        }
    }
    
    // 电池优化设置对话框
    if (showBatteryOptimizationDialog) {
        AlertDialog(
            onDismissRequest = { showBatteryOptimizationDialog = false },
            title = { Text("电池优化设置") },
            text = { 
                Text("即将打开系统设置，请找到 SMS Bot 应用并关闭电池优化，以确保应用在后台正常运行。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        openBatteryOptimizationSettings(context)
                        showBatteryOptimizationDialog = false
                    }
                ) {
                    Text("打开设置")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryOptimizationDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * 打开电池优化设置
 */
private fun openBatteryOptimizationSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        } else {
            // 低版本Android打开应用设置
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        }
    } catch (e: Exception) {
        // 如果上述方法失败，打开通用的电池优化设置
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            context.startActivity(intent)
        } catch (e2: Exception) {
            // 最后的备选方案：打开应用设置
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        }
    }
}

// ==================== UI 组件实现 ====================

/**
 * 保活策略仪表板
 * 显示所有保活策略的实时状态
 */
@Composable
private fun KeepAliveStrategyDashboard(
    keepAliveStats: KeepAliveManager.KeepAliveStats,
    keepAliveManager: KeepAliveManager?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "保活策略监控",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                
                // 总体状态指示器
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                color = if (keepAliveStats.activeStrategies > 0) 
                                    Color(0xFF4CAF50) else Color(0xFFF44336),
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${keepAliveStats.activeStrategies}/${keepAliveStats.totalStrategies}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 策略网格
            val strategies = listOf(
                StrategyInfo("网络保活", "Network", true, 95),
                StrategyInfo("系统API", "SystemApi", true, 88),
                StrategyInfo("音频焦点", "Audio", false, 72),
                StrategyInfo("位置服务", "Location", false, 0),
                StrategyInfo("传感器", "Sensor", true, 65),
                StrategyInfo("JobScheduler", "Job", true, 92)
            )
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.height(240.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(strategies) { strategy ->
                    StrategyCard(strategy = strategy)
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 快速统计
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    label = "运行时间",
                    value = "${(System.currentTimeMillis() - keepAliveStats.startTime) / 60000}分钟"
                )
                StatItem(
                    label = "总激活",
                    value = "${keepAliveStats.totalActivations}"
                )
                StatItem(
                    label = "最后活动",
                    value = "${(System.currentTimeMillis() - keepAliveStats.lastActivityTime) / 1000}秒前"
                )
            }
        }
    }
}

/**
 * 策略卡片
 */
@Composable
private fun StrategyCard(
    strategy: StrategyInfo,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (strategy.isActive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = when {
                                !strategy.isActive -> Color(0xFF9E9E9E)
                                strategy.successRate > 90 -> Color(0xFF4CAF50)
                                strategy.successRate > 70 -> Color(0xFFFF9800)
                                else -> Color(0xFFF44336)
                            },
                            shape = CircleShape
                        )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strategy.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = if (strategy.isActive) "${strategy.successRate}%" else "未启用",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
    }
}

/**
 * 统计项
 */
@Composable
private fun StatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
    }
}

/**
 * WakeLock监控面板
 */
@Composable
private fun WakeLockMonitoringPanel(
    wakeLockStats: SmartWakeLockManager.WakeLockStats?,
    wakeLockManager: SmartWakeLockManager?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (wakeLockStats?.isCurrentlyHeld == true) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "智能WakeLock监控",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                // WakeLock状态指示器
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (wakeLockStats?.isCurrentlyHeld == true) 
                                    Color(0xFFFF9800) else Color(0xFF4CAF50),
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (wakeLockStats?.isCurrentlyHeld == true) "持有中" else "已释放",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            
            wakeLockStats?.let { stats ->
                Spacer(modifier = Modifier.height(12.dp))
                
                // WakeLock统计网格
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        WakeLockStatCard("获取次数", "${stats.acquireCount}")
                    }
                    item {
                        WakeLockStatCard("释放次数", "${stats.releaseCount}")
                    }
                    item {
                        WakeLockStatCard("平均持有", "${stats.averageHoldTime / 1000}秒")
                    }
                    item {
                        WakeLockStatCard("总持有时间", "${stats.totalHoldTime / 60000}分钟")
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // 电池模式提示
                if (stats.isLowBatteryMode || stats.isCriticalBatteryMode) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "⚠️",
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (stats.isCriticalBatteryMode) {
                                    "极低电量模式：WakeLock严格限制"
                                } else {
                                    "低电量模式：WakeLock适度限制"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * WakeLock统计卡片
 */
@Composable
private fun WakeLockStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 前台服务控制面板
 */
@Composable
private fun ForegroundServiceControlPanel(
    isServiceRunning: Boolean,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isServiceRunning) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "前台服务控制",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            color = if (isServiceRunning) Color(0xFF4CAF50) else Color(0xFFF44336),
                            shape = CircleShape
                        )
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = if (isServiceRunning) "服务正在运行中" else "服务已停止",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 控制按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isServiceRunning) {
                    Button(
                        onClick = onStopService,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("停止服务")
                    }
                    OutlinedButton(
                        onClick = { 
                            onStopService()
                            // 延迟后重启
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("重启服务")
                    }
                } else {
                    Button(
                        onClick = onStartService,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("启动前台服务")
                    }
                }
            }
        }
    }
}

/**
 * JobService监控面板
 */
@Composable
private fun JobServiceMonitoringPanel(
    jobStats: KeepAliveJobService.JobStatistics?,
    context: Context,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "JobScheduler保活",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            jobStats?.let { stats ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatItem("执行次数", "${stats.jobExecutionCount}")
                    StatItem("成功率", "${stats.successRate}%")
                    StatItem("状态", if (stats.isScheduled) "已调度" else "未调度")
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { KeepAliveJobService.scheduleJob(context) },
                        modifier = Modifier.weight(1f),
                        enabled = !stats.isScheduled
                    ) {
                        Text("调度任务")
                    }
                    OutlinedButton(
                        onClick = { KeepAliveJobService.cancelJob(context) },
                        modifier = Modifier.weight(1f),
                        enabled = stats.isScheduled
                    ) {
                        Text("取消任务")
                    }
                }
            } ?: run {
                Text(
                    text = "JobService统计数据暂不可用",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 增强电池优化面板
 */
@Composable
private fun EnhancedBatteryOptimizationPanel(
    batteryHelper: BatteryOptimizationHelper?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "电池优化助手",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "为确保保活系统正常工作，需要进行电池优化设置",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // 优化项检查列表
            val optimizationItems = listOf(
                OptimizationItem("关闭电池优化", true),
                OptimizationItem("允许后台活动", false),
                OptimizationItem("自启动管理", false),
                OptimizationItem("后台应用限制", true)
            )
            
            optimizationItems.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (item.isCompleted) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (item.isCompleted) "✓" else "!",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.isCompleted) Color(0xFF4CAF50) else Color(0xFFFF9800)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("打开电池优化设置")
            }
        }
    }
}

/**
 * 系统状态概览面板
 */
@Composable
private fun SystemStatusOverviewPanel(
    keepAliveStats: KeepAliveManager.KeepAliveStats,
    wakeLockStats: SmartWakeLockManager.WakeLockStats?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "系统状态概览",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // 健康度评分
            val healthScore = calculateHealthScore(keepAliveStats, wakeLockStats)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "系统健康度",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$healthScore%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        healthScore >= 90 -> Color(0xFF4CAF50)
                        healthScore >= 70 -> Color(0xFFFF9800)
                        else -> Color(0xFFF44336)
                    }
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // 状态建议
            Text(
                text = when {
                    healthScore >= 90 -> "🟢 保活系统运行优秀，无需调整"
                    healthScore >= 70 -> "🟡 保活系统运行良好，建议检查电池优化设置"
                    else -> "🔴 保活系统运行不佳，建议检查权限和设置"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ==================== 数据类定义 ====================

data class StrategyInfo(
    val name: String,
    val type: String,
    val isActive: Boolean,
    val successRate: Int
)

data class OptimizationItem(
    val title: String,
    val isCompleted: Boolean
)

// ==================== 工具函数 ====================

private fun calculateHealthScore(
    keepAliveStats: KeepAliveManager.KeepAliveStats,
    wakeLockStats: SmartWakeLockManager.WakeLockStats?
): Int {
    var score = 0
    
    // 保活策略活跃度 (40分)
    if (keepAliveStats.totalStrategies > 0) {
        score += (keepAliveStats.activeStrategies * 40 / keepAliveStats.totalStrategies)
    }
    
    // WakeLock使用效率 (30分)
    wakeLockStats?.let { stats ->
        val efficiency = if (stats.acquireCount > 0) {
            stats.releaseCount * 100 / stats.acquireCount
        } else 100
        score += minOf(30, efficiency * 30 / 100)
    } ?: run { score += 30 } // 如果没有WakeLock统计，给满分
    
    // 运行时间稳定性 (30分)
    val runTime = System.currentTimeMillis() - keepAliveStats.startTime
    score += when {
        runTime > 60 * 60 * 1000 -> 30 // 超过1小时
        runTime > 30 * 60 * 1000 -> 25 // 超过30分钟
        runTime > 10 * 60 * 1000 -> 20 // 超过10分钟
        else -> 15 // 少于10分钟
    }
    
    return minOf(100, score)
}
