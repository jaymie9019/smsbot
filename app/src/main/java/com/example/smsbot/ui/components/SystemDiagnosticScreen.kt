package com.example.smsbot.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smsbot.manager.SystemDiagnosticManager
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun SystemDiagnosticScreen(
    diagnosticManager: SystemDiagnosticManager,
    modifier: Modifier = Modifier
) {
    val diagnosticState by diagnosticManager.diagnosticState.collectAsState()
    val diagnosticResult by diagnosticManager.diagnosticResult.collectAsState()
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 标题栏
        DiagnosticHeader(
            diagnosticState = diagnosticState,
            onStartDiagnostic = diagnosticManager::startComprehensiveDiagnostic
        )
        
        // 诊断结果展示
        when (diagnosticState) {
            SystemDiagnosticManager.DiagnosticState.IDLE -> {
                DiagnosticIdleState(
                    onStartDiagnostic = diagnosticManager::startComprehensiveDiagnostic
                )
            }
            SystemDiagnosticManager.DiagnosticState.RUNNING -> {
                DiagnosticRunningState()
            }
            SystemDiagnosticManager.DiagnosticState.COMPLETED -> {
                diagnosticResult?.let { result ->
                    DiagnosticResultDisplay(result = result)
                }
            }
            SystemDiagnosticManager.DiagnosticState.FAILED -> {
                DiagnosticFailedState(
                    onRetry = diagnosticManager::startComprehensiveDiagnostic
                )
            }
        }
    }
}

@Composable
private fun DiagnosticHeader(
    diagnosticState: SystemDiagnosticManager.DiagnosticState,
    onStartDiagnostic: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "系统诊断工具",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "一键检测系统健康状态",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Button(
                onClick = onStartDiagnostic,
                enabled = diagnosticState != SystemDiagnosticManager.DiagnosticState.RUNNING,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (diagnosticState == SystemDiagnosticManager.DiagnosticState.RUNNING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = when (diagnosticState) {
                            SystemDiagnosticManager.DiagnosticState.RUNNING -> "检测中"
                            else -> "开始诊断"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticIdleState(
    onStartDiagnostic: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "系统诊断",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(80.dp)
            )
            
            Text(
                text = "系统诊断工具",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            
            Text(
                text = "点击开始按钮进行全面的系统健康检查",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            
            // 诊断项目预览
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "检查项目包括：",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    val diagnosticItems = listOf(
                        "网络连接诊断" to Icons.Default.Settings,
                        "权限状态检查" to Icons.Default.Lock,
                        "后台服务状态" to Icons.Default.Settings,
                        "性能监控" to Icons.Default.Info,
                        "设备兼容性" to Icons.Default.Build
                    )
                    
                    diagnosticItems.forEach { (title, icon) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRunningState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(64.dp),
                strokeWidth = 6.dp,
                color = MaterialTheme.colorScheme.primary
            )
            
            Text(
                text = "正在进行系统诊断...",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            
            Text(
                text = "请稍候，这可能需要几秒钟",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            // 进度指示动画
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "正在检查中...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticFailedState(
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "诊断失败",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            
            Text(
                text = "诊断失败",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            
            Text(
                text = "系统诊断过程中出现错误",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("重新诊断")
            }
        }
    }
}

@Composable
private fun DiagnosticResultDisplay(
    result: SystemDiagnosticManager.DiagnosticResult
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 整体健康评分
        item {
            OverallHealthCard(result = result)
        }
        
        // 网络诊断结果
        item {
            NetworkDiagnosticCard(networkDiagnostic = result.networkDiagnostic)
        }
        
        // 权限检查结果
        item {
            PermissionCheckCard(permissionCheck = result.permissionCheck)
        }
        
        // 服务状态
        item {
            ServiceStatusCard(serviceStatus = result.serviceStatus)
        }
        
        // 性能指标
        item {
            PerformanceMetricsCard(performanceMetrics = result.performanceMetrics)
        }
        
        // 设备兼容性
        item {
            DeviceCompatibilityCard(deviceCompatibility = result.deviceCompatibility)
        }
    }
}

@Composable
private fun OverallHealthCard(
    result: SystemDiagnosticManager.DiagnosticResult
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = getHealthStatusColor(result.overallHealth).copy(alpha = 0.1f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 健康评分圆环
            Box(
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = result.healthScore / 100f,
                    modifier = Modifier.size(120.dp),
                    strokeWidth = 8.dp,
                    color = getHealthStatusColor(result.overallHealth),
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )
                
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${result.healthScore}",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = getHealthStatusColor(result.overallHealth),
                        fontSize = 32.sp
                    )
                    Text(
                        text = "健康评分",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "系统状态: ${result.overallHealth.displayName}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = getHealthStatusColor(result.overallHealth)
            )
            
            Text(
                text = "诊断时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(result.timestamp))}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NetworkDiagnosticCard(
    networkDiagnostic: SystemDiagnosticManager.NetworkDiagnostic
) {
    ExpandableCard(
        title = "网络诊断",
        icon = Icons.Default.Settings,
        score = networkDiagnostic.healthScore,
        summary = "网络连接: ${if (networkDiagnostic.internetConnectivity.isConnected) "正常" else "异常"}"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 网络连接状态
            DiagnosticItem(
                title = "网络连接",
                status = if (networkDiagnostic.internetConnectivity.isConnected) "已连接" else "未连接",
                isHealthy = networkDiagnostic.internetConnectivity.isConnected,
                details = "类型: ${networkDiagnostic.internetConnectivity.networkType}"
            )
            
            // 服务器可达性
            DiagnosticItem(
                title = "服务器连接",
                status = if (networkDiagnostic.serverReachability.isReachable) "可达" else "不可达",
                isHealthy = networkDiagnostic.serverReachability.isReachable,
                details = if (networkDiagnostic.serverReachability.isReachable) 
                    "响应时间: ${networkDiagnostic.serverReachability.responseTime}ms"
                else networkDiagnostic.serverReachability.errorMessage ?: "连接失败"
            )
            
            // DNS解析
            DiagnosticItem(
                title = "DNS解析",
                status = if (networkDiagnostic.dnsResolution.isResolvable) "正常" else "失败",
                isHealthy = networkDiagnostic.dnsResolution.isResolvable,
                details = if (networkDiagnostic.dnsResolution.isResolvable)
                    "解析时间: ${networkDiagnostic.dnsResolution.resolutionTime}ms"
                else networkDiagnostic.dnsResolution.errorMessage ?: "解析失败"
            )
            
            // 信号强度
            DiagnosticItem(
                title = "信号强度",
                status = "等级 ${networkDiagnostic.signalStrength.signalLevel}/4",
                isHealthy = networkDiagnostic.signalStrength.signalLevel >= 2,
                details = networkDiagnostic.signalStrength.carrierName ?: "运营商未知"
            )
        }
    }
}

@Composable
private fun PermissionCheckCard(
    permissionCheck: SystemDiagnosticManager.PermissionCheck
) {
    ExpandableCard(
        title = "权限检查",
        icon = Icons.Default.Lock,
        score = permissionCheck.healthScore,
        summary = "${permissionCheck.grantedCount}/${permissionCheck.totalCount} 权限已授予"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            permissionCheck.requiredPermissions.forEach { permission ->
                DiagnosticItem(
                    title = permission.displayName,
                    status = if (permission.isGranted) "已授予" else "未授予",
                    isHealthy = permission.isGranted,
                    details = permission.description
                )
            }
        }
    }
}

@Composable
private fun ServiceStatusCard(
    serviceStatus: SystemDiagnosticManager.ServiceStatus
) {
    ExpandableCard(
        title = "服务状态",
        icon = Icons.Default.Settings,
        score = serviceStatus.healthScore,
        summary = "核心服务运行状态"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiagnosticItem(
                title = "后端服务",
                status = if (serviceStatus.backendServiceRunning) "运行中" else "已停止",
                isHealthy = serviceStatus.backendServiceRunning
            )
            
            DiagnosticItem(
                title = "前台服务",
                status = if (serviceStatus.foregroundServiceRunning) "运行中" else "已停止",
                isHealthy = serviceStatus.foregroundServiceRunning
            )
            
            DiagnosticItem(
                title = "WebSocket连接",
                status = if (serviceStatus.websocketConnected) "已连接" else "未连接",
                isHealthy = serviceStatus.websocketConnected
            )
            
            DiagnosticItem(
                title = "保活系统",
                status = if (serviceStatus.keepAliveSystemActive) "活跃" else "不活跃",
                isHealthy = serviceStatus.keepAliveSystemActive
            )
            
            DiagnosticItem(
                title = "电池优化",
                status = if (serviceStatus.batteryOptimizationDisabled) "已禁用" else "启用中",
                isHealthy = serviceStatus.batteryOptimizationDisabled
            )
        }
    }
}

@Composable
private fun PerformanceMetricsCard(
    performanceMetrics: SystemDiagnosticManager.PerformanceMetrics
) {
    ExpandableCard(
        title = "性能指标",
        icon = Icons.Default.Info,
        score = performanceMetrics.healthScore,
        summary = "内存: ${String.format("%.1f", performanceMetrics.memoryUsage.usagePercentage)}% | 电量: ${performanceMetrics.batteryLevel}%"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 内存使用
            PerformanceMetricItem(
                title = "内存使用",
                value = "${String.format("%.1f", performanceMetrics.memoryUsage.usagePercentage)}%",
                progress = performanceMetrics.memoryUsage.usagePercentage.toFloat() / 100f,
                details = "${formatBytes(performanceMetrics.memoryUsage.usedMemory)} / ${formatBytes(performanceMetrics.memoryUsage.totalMemory)}"
            )
            
            // 存储空间
            PerformanceMetricItem(
                title = "存储使用",
                value = "${String.format("%.1f", performanceMetrics.storageSpace.usagePercentage)}%",
                progress = performanceMetrics.storageSpace.usagePercentage.toFloat() / 100f,
                details = "${formatBytes(performanceMetrics.storageSpace.usedSpace)} / ${formatBytes(performanceMetrics.storageSpace.totalSpace)}"
            )
            
            // 电池电量
            DiagnosticItem(
                title = "电池电量",
                status = "${performanceMetrics.batteryLevel}%",
                isHealthy = performanceMetrics.batteryLevel > 20,
                details = if (performanceMetrics.batteryLevel > 50) "电量充足" 
                         else if (performanceMetrics.batteryLevel > 20) "电量适中" 
                         else "电量偏低"
            )
        }
    }
}

@Composable
private fun DeviceCompatibilityCard(
    deviceCompatibility: SystemDiagnosticManager.DeviceCompatibility
) {
    ExpandableCard(
        title = "设备兼容性",
        icon = Icons.Default.Build,
        score = deviceCompatibility.healthScore,
        summary = "${deviceCompatibility.manufacturer} ${deviceCompatibility.model} - ${deviceCompatibility.supportLevel.displayName}"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 设备信息
            DiagnosticItem(
                title = "设备型号",
                status = "${deviceCompatibility.manufacturer} ${deviceCompatibility.model}",
                isHealthy = true,
                details = "Android ${deviceCompatibility.androidVersion} (API ${deviceCompatibility.apiLevel})"
            )
            
            // 支持等级
            DiagnosticItem(
                title = "支持等级",
                status = deviceCompatibility.supportLevel.displayName,
                isHealthy = deviceCompatibility.supportLevel != SystemDiagnosticManager.SupportLevel.NOT_SUPPORTED &&
                           deviceCompatibility.supportLevel != SystemDiagnosticManager.SupportLevel.COMPATIBILITY_ISSUES
            )
            
            // 已知问题
            if (deviceCompatibility.knownIssues.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "已知问题:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        deviceCompatibility.knownIssues.forEach { issue ->
                            Text(
                                text = "• $issue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
            
            // 建议
            if (deviceCompatibility.recommendations.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "优化建议:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        deviceCompatibility.recommendations.forEach { recommendation ->
                            Text(
                                text = "• $recommendation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun ExpandableCard(
    title: String,
    icon: ImageVector,
    score: Int,
    summary: String,
    content: @Composable () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isExpanded = !isExpanded },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            // 卡片头部
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 图标和评分
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(getScoreColor(score).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = getScoreColor(score),
                        modifier = Modifier.size(24.dp)
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                // 标题和摘要
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = getScoreColor(score),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "$score",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                // 展开图标
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // 可展开内容
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(12.dp))
                    content()
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DiagnosticItem(
    title: String,
    status: String,
    isHealthy: Boolean,
    details: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 状态指示器
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (isHealthy) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error)
        )
        
        Spacer(modifier = Modifier.width(12.dp))
        
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isHealthy) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
            details?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PerformanceMetricItem(
    title: String,
    value: String,
    progress: Float,
    details: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = getProgressColor(progress),
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = progress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth(),
            color = getProgressColor(progress),
            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = details,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// 辅助函数
@Composable
private fun getHealthStatusColor(status: SystemDiagnosticManager.HealthStatus): Color {
    return when (status) {
        SystemDiagnosticManager.HealthStatus.EXCELLENT -> Color(0xFF4CAF50)
        SystemDiagnosticManager.HealthStatus.GOOD -> Color(0xFF8BC34A)
        SystemDiagnosticManager.HealthStatus.FAIR -> Color(0xFFFF9800)
        SystemDiagnosticManager.HealthStatus.POOR -> Color(0xFFFF5722)
        SystemDiagnosticManager.HealthStatus.CRITICAL -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun getScoreColor(score: Int): Color {
    return when {
        score >= 90 -> Color(0xFF4CAF50)
        score >= 75 -> Color(0xFF8BC34A)
        score >= 60 -> Color(0xFFFF9800)
        score >= 40 -> Color(0xFFFF5722)
        else -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun getProgressColor(progress: Float): Color {
    return when {
        progress < 0.5f -> Color(0xFF4CAF50)
        progress < 0.7f -> Color(0xFF8BC34A)
        progress < 0.85f -> Color(0xFFFF9800)
        progress < 0.95f -> Color(0xFFFF5722)
        else -> MaterialTheme.colorScheme.error
    }
}

private fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024
    val mb = kb / 1024
    val gb = mb / 1024
    
    return when {
        gb > 0 -> "${String.format("%.1f", gb.toDouble())}GB"
        mb > 0 -> "${String.format("%.1f", mb.toDouble())}MB"
        kb > 0 -> "${kb}KB"
        else -> "${bytes}B"
    }
}