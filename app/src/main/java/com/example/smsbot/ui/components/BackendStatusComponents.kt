package com.example.smsbot.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.smsbot.manager.DeviceRegistrationManager
import com.example.smsbot.manager.TaskManager
import com.example.smsbot.network.HealthCheckManager
import com.example.smsbot.network.WebSocketManager
import com.example.smsbot.service.BackendService

/**
 * 服务状态指示器
 */
@Composable
fun ServiceStatusIndicator(
    serviceStatus: BackendService.ServiceState,
    modifier: Modifier = Modifier
) {
    val (statusText, statusColor) = when (serviceStatus) {
        BackendService.ServiceState.STOPPED -> "后端服务已停止" to MaterialTheme.colorScheme.outline
        BackendService.ServiceState.HEALTH_CHECKING -> "健康检查中..." to MaterialTheme.colorScheme.secondary
        BackendService.ServiceState.STARTING -> "后端服务启动中..." to MaterialTheme.colorScheme.primary
        BackendService.ServiceState.RUNNING -> "后端服务运行中" to MaterialTheme.colorScheme.primary
        BackendService.ServiceState.STOPPING -> "后端服务停止中..." to MaterialTheme.colorScheme.outline
        BackendService.ServiceState.ERROR -> "后端服务错误" to MaterialTheme.colorScheme.error
    }
    
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 状态指示点
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    color = statusColor,
                    shape = CircleShape
                )
        )
        
        Spacer(modifier = Modifier.width(8.dp))
        
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor
        )
    }
}

/**
 * 后端状态详情界面
 */
@Composable
fun BackendStatusScreen(
    backendService: BackendService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSettingsClick: (() -> Unit)? = null
) {
    val serviceStatus by backendService.serviceState.collectAsState()
    val detailedStatus = backendService.getDetailedStatus()
    
    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // 顶部栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("← 返回")
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            Text(
                text = "后端状态",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.weight(1f))
        }
        
        HorizontalDivider()
        
        // 状态详情
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                StatusCard(
                    title = "服务状态",
                    content = getServiceStateText(detailedStatus.serviceState)
                )
            }
            
            item {
                StatusCard(
                    title = "连接状态", 
                    content = getConnectionStateText(detailedStatus.connectionState)
                )
            }
            
            item {
                StatusCard(
                    title = "设备注册状态",
                    content = getRegistrationStateText(detailedStatus.registrationState)
                )
            }
            
            item {
                StatusCard(
                    title = "服务器地址",
                    content = detailedStatus.serverUrl,
                    actionText = if (onSettingsClick != null) "修改" else null,
                    onAction = onSettingsClick
                )
            }
            
            item {
                StatusCard(
                    title = "设备ID",
                    content = detailedStatus.deviceId ?: "未知"
                )
            }
            
            // 健康检查结果
            detailedStatus.healthCheckResult?.let { healthResult ->
                item {
                    HealthCheckCard(healthResult = healthResult)
                }
            }
            
            item {
                TaskStatsCard(taskStats = detailedStatus.taskStats)
            }
            
            item {
                // 控制按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Button(
                        onClick = { backendService.start() },
                        enabled = serviceStatus == BackendService.ServiceState.STOPPED ||
                                 serviceStatus == BackendService.ServiceState.ERROR,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("启动服务")
                    }
                    
                    Button(
                        onClick = { backendService.stop() },
                        enabled = serviceStatus == BackendService.ServiceState.RUNNING,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("停止服务")
                    }
                    
                    Button(
                        onClick = { backendService.restart() },
                        enabled = serviceStatus != BackendService.ServiceState.STARTING &&
                                 serviceStatus != BackendService.ServiceState.HEALTH_CHECKING,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("重启服务")
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = {
                            backendService.getWebSocketManager()?.manualReconnect()
                        },
                        enabled = serviceStatus != BackendService.ServiceState.STARTING &&
                                 serviceStatus != BackendService.ServiceState.HEALTH_CHECKING,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("强制重连")
                    }
                }
            }
        }
    }
}

/**
 * 状态卡片
 */
@Composable
private fun StatusCard(
    title: String,
    content: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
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
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                if (actionText != null && onAction != null) {
                    TextButton(onClick = onAction) {
                        Text(actionText)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 任务统计卡片
 */
@Composable
private fun TaskStatsCard(
    taskStats: TaskManager.TaskStats,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "任务统计",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "已接收",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${taskStats.totalReceived}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Column {
                    Text(
                        text = "已完成",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${taskStats.totalCompleted}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                
                Column {
                    Text(
                        text = "失败",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${taskStats.totalFailed}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                
                Column {
                    Text(
                        text = "执行中",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${taskStats.currentExecuting}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

/**
 * 健康检查结果卡片
 */
@Composable
private fun HealthCheckCard(
    healthResult: HealthCheckManager.HealthCheckResult,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (healthResult.isHealthy) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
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
                    text = "健康检查",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                Text(
                    text = if (healthResult.isHealthy) "✓ 通过" else "✗ 失败",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (healthResult.isHealthy) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "响应时间: ${healthResult.responseTime}ms",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            if (!healthResult.isHealthy && healthResult.errorMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "错误: ${healthResult.errorMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            
            healthResult.serverInfo?.let { serverInfo ->
                Spacer(modifier = Modifier.height(8.dp))
                Column {
                    serverInfo.name?.let { name ->
                        Text(
                            text = "服务名称: $name",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    serverInfo.version?.let { version ->
                        Text(
                            text = "版本: $version",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    serverInfo.environment?.let { environment ->
                        Text(
                            text = "环境: $environment",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// 状态文本转换函数
private fun getServiceStateText(state: BackendService.ServiceState): String {
    return when (state) {
        BackendService.ServiceState.STOPPED -> "已停止"
        BackendService.ServiceState.HEALTH_CHECKING -> "健康检查中..."
        BackendService.ServiceState.STARTING -> "启动中..."
        BackendService.ServiceState.RUNNING -> "运行中"
        BackendService.ServiceState.STOPPING -> "停止中..."
        BackendService.ServiceState.ERROR -> "错误状态"
    }
}

private fun getConnectionStateText(state: WebSocketManager.ConnectionState): String {
    return when (state) {
        WebSocketManager.ConnectionState.DISCONNECTED -> "已断开"
        WebSocketManager.ConnectionState.CONNECTING -> "连接中..."
        WebSocketManager.ConnectionState.CONNECTED -> "已连接"
        WebSocketManager.ConnectionState.RECONNECTING -> "重连中..."
        WebSocketManager.ConnectionState.FAILED -> "连接失败"
    }
}

private fun getRegistrationStateText(state: DeviceRegistrationManager.RegistrationState): String {
    return when (state) {
        DeviceRegistrationManager.RegistrationState.NOT_REGISTERED -> "未注册"
        DeviceRegistrationManager.RegistrationState.REGISTERING -> "注册中..."
        DeviceRegistrationManager.RegistrationState.REGISTERED -> "已注册"
        DeviceRegistrationManager.RegistrationState.REGISTRATION_FAILED -> "注册失败"
    }
}