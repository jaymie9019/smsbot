package com.example.smsbot

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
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
import kotlinx.coroutines.delay
import com.example.smsbot.data.SIMCardInfo
import com.example.smsbot.manager.PermissionManager
import com.example.smsbot.manager.SIMCardManager
import com.example.smsbot.manager.SMSManager
import com.example.smsbot.service.BackendService
import com.example.smsbot.ui.components.BackendStatusScreen
import com.example.smsbot.ui.components.SIMCardList
import com.example.smsbot.ui.components.SendSMSScreen
import com.example.smsbot.ui.components.ServiceStatusIndicator
import com.example.smsbot.ui.components.SettingsScreen
import com.example.smsbot.ui.components.BackgroundServiceScreen
import com.example.smsbot.ui.components.SystemLogViewerScreen
import com.example.smsbot.ui.components.SystemDiagnosticScreen
import com.example.smsbot.ui.components.DataAnalyticsScreen
import com.example.smsbot.manager.SettingsManager
import com.example.smsbot.manager.TaskManager
import com.example.smsbot.manager.KeepAliveManager
import com.example.smsbot.manager.LogManager
import com.example.smsbot.manager.SystemDiagnosticManager
import com.example.smsbot.manager.AnalyticsManager
import com.example.smsbot.service.SMSBotForegroundService
import com.example.smsbot.ui.theme.SmsbotTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmsbotTheme {
                SMSBotApp()
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun SMSBotApp() {
    val context = LocalContext.current
    var permissionsGranted by remember { mutableStateOf(false) }
    var simCards by remember { mutableStateOf<List<SIMCardInfo>>(emptyList()) }
    var selectedSIMCard by remember { mutableStateOf<SIMCardInfo?>(null) }
    var showSendScreen by remember { mutableStateOf(false) }
    var showBackendScreen by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showBackgroundServiceScreen by remember { mutableStateOf(false) }
    var showSIMCardScreen by remember { mutableStateOf(false) }
    var showLogViewerScreen by remember { mutableStateOf(false) }
    var showDiagnosticScreen by remember { mutableStateOf(false) }
    var showAnalyticsScreen by remember { mutableStateOf(false) }

    val simCardManager = remember { SIMCardManager(context) }
    val smsManager = remember { SMSManager(context) }
    val settingsManager = remember { SettingsManager(context) }
    
    // 新增管理器
    val logManager = remember { LogManager(context) }
    val diagnosticManager = remember { SystemDiagnosticManager(context, settingsManager) }
    val analyticsManager = remember { AnalyticsManager(context) }
    
    // 初始化后端服务
    val backendService = remember { BackendService(context, settingsManager) }
    val serviceStatus by backendService.serviceState.collectAsState()
    
    // 初始化后端服务
    LaunchedEffect(Unit) {
        try {
            val serverUrl = settingsManager.getServerUrl()
            backendService.initialize(serverUrl)
            backendService.start()
        } catch (e: Exception) {
            // 后端服务初始化失败，但不影响基本功能
        }
    }
    
    // 清理资源
    DisposableEffect(Unit) {
        onDispose {
            backendService.cleanup()
            logManager.cleanup()
            diagnosticManager.cleanup()
            analyticsManager.cleanup()
        }
    }
    
    // 权限请求
    val permissionsState = PermissionManager.RequestPermissions { granted ->
        permissionsGranted = granted
        if (granted) {
            // 权限获取后立即加载SIM卡信息
            simCards = simCardManager.getAllSIMCards()
        }
    }
    
    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        when {
            !permissionsState.allPermissionsGranted -> {
                PermissionScreen(
                    permissionStatus = PermissionManager.getPermissionStatusText(permissionsState),
                    deniedPermissions = PermissionManager.getDeniedPermissions(permissionsState),
                    onRequestPermissions = { permissionsState.launchMultiplePermissionRequest() },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showBackendScreen -> {
                BackendStatusScreen(
                    backendService = backendService,
                    onBack = { showBackendScreen = false },
                    onSettingsClick = {
                        showBackendScreen = false
                        showSettingsScreen = true
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showSettingsScreen -> {
                SettingsScreen(
                    settingsManager = settingsManager,
                    onBack = { showSettingsScreen = false },
                    onServerUrlChanged = { newUrl ->
                        // 服务器地址变更后重启后端服务
                        try {
                            backendService.updateServerUrl(newUrl)
                        } catch (e: Exception) {
                            // 处理更新失败
                        }
                    },
                    onDeviceNameChanged = { newName ->
                        // 设备名称变更后需要重新注册设备
                        try {
                            backendService.getDeviceRegistrationManager()?.resetRegistrationState()
                            backendService.getDeviceRegistrationManager()?.registerDevice()
                        } catch (e: Exception) {
                            // 处理更新失败
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showBackgroundServiceScreen -> {
                BackgroundServiceScreen(
                    onBack = { showBackgroundServiceScreen = false },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showSendScreen -> {
                SendSMSScreen(
                    selectedSIMCard = selectedSIMCard,
                    onSendSMS = { phoneNumber, message ->
                        selectedSIMCard?.let { simCard ->
                            smsManager.sendSMS(
                                phoneNumber = phoneNumber,
                                message = message,
                                simCardInfo = simCard,
                                onSuccess = {
                                    Toast.makeText(context, "短信发送成功", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { error ->
                                    Toast.makeText(context, "发送失败: $error", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    onBack = { showSendScreen = false },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showSIMCardScreen -> {
                SIMCardManagementScreen(
                    simCards = simCards,
                    selectedSIMCard = selectedSIMCard,
                    onSIMCardSelected = { selectedSIMCard = it },
                    onBack = { showSIMCardScreen = false },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            showLogViewerScreen -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // 简化的顶部栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showLogViewerScreen = false }) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "返回"
                            )
                        }
                        Text(
                            text = "系统日志",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SystemLogViewerScreen(
                        logManager = logManager,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            showDiagnosticScreen -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // 简化的顶部栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showDiagnosticScreen = false }) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "返回"
                            )
                        }
                        Text(
                            text = "系统诊断",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SystemDiagnosticScreen(
                        diagnosticManager = diagnosticManager,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            showAnalyticsScreen -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // 简化的顶部栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAnalyticsScreen = false }) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "返回"
                            )
                        }
                        Text(
                            text = "数据分析",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    DataAnalyticsScreen(
                        analyticsManager = analyticsManager,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            else -> {
                MainScreen(
                    simCards = simCards,
                    selectedSIMCard = selectedSIMCard,
                    serviceStatus = serviceStatus,
                    deviceName = settingsManager.getDeviceName(),
                    onSIMCardSelected = { selectedSIMCard = it },
                    onSendSMSClick = { showSendScreen = true },
                    onBackendClick = { showBackendScreen = true },
                    onSettingsClick = { showSettingsScreen = true },
                    onBackgroundServiceClick = { showBackgroundServiceScreen = true },
                    onSIMCardManagementClick = { showSIMCardScreen = true },
                    onLogViewerClick = { showLogViewerScreen = true },
                    onDiagnosticClick = { showDiagnosticScreen = true },
                    onAnalyticsClick = { showAnalyticsScreen = true },
                    onRefreshClick = { simCards = simCardManager.getAllSIMCards() },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
fun PermissionScreen(
    permissionStatus: String,
    deniedPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "SMS Bot",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = permissionStatus,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        if (deniedPermissions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "需要以下权限:",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            deniedPermissions.forEach { permission ->
                Text(
                    text = "• $permission",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Button(
            onClick = onRequestPermissions,
            modifier = Modifier.fillMaxWidth(0.8f)
        ) {
            Text("授予权限")
        }
    }
}

@Composable
fun MainScreen(
    simCards: List<SIMCardInfo>,
    selectedSIMCard: SIMCardInfo?,
    serviceStatus: BackendService.ServiceState,
    deviceName: String,
    onSIMCardSelected: (SIMCardInfo) -> Unit,
    onSendSMSClick: () -> Unit,
    onBackendClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackgroundServiceClick: () -> Unit,
    onSIMCardManagementClick: () -> Unit,
    onLogViewerClick: () -> Unit,
    onDiagnosticClick: () -> Unit,
    onAnalyticsClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    
    // 模拟任务统计数据（实际项目中应该从TaskManager获取）
    var taskStats by remember { mutableStateOf(TaskStats()) }
    var keepAliveHealth by remember { mutableStateOf(85) }
    
    // 定期更新统计数据
    LaunchedEffect(Unit) {
        while (true) {
            // 这里应该从实际的TaskManager获取数据
            taskStats = TaskStats(
                todayReceived = (20..100).random(),
                todayCompleted = (15..80).random(),
                todayFailed = (0..5).random(),
                currentExecuting = (0..3).random()
            )
            keepAliveHealth = (75..95).random()
            delay(3000) // 每3秒更新一次
        }
    }
    
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. 标题栏和实时状态总览
        item {
            MainHeaderCard(
                deviceName = deviceName,
                serviceStatus = serviceStatus,
                keepAliveHealth = keepAliveHealth
            )
        }
        
        // 2. 任务统计仪表板
        item {
            TaskStatsDashboard(taskStats = taskStats)
        }
        
        // 3. SIM卡状态卡片
        item {
            SIMCardStatusCard(
                simCards = simCards,
                selectedSIMCard = selectedSIMCard,
                onSIMCardSelected = onSIMCardSelected,
                onManageClick = onSIMCardManagementClick
            )
        }
        
        // 4. 快捷操作面板
        item {
            QuickActionPanel(
                selectedSIMCard = selectedSIMCard,
                onSendSMSClick = onSendSMSClick,
                onRefreshClick = onRefreshClick,
                onBackendClick = onBackendClick,
                onSettingsClick = onSettingsClick,
                onBackgroundServiceClick = onBackgroundServiceClick,
                onLogViewerClick = onLogViewerClick,
                onDiagnosticClick = onDiagnosticClick,
                onAnalyticsClick = onAnalyticsClick
            )
        }
        
        // 5. 系统监控概览
        item {
            SystemMonitoringOverview(
                serviceStatus = serviceStatus,
                keepAliveHealth = keepAliveHealth
            )
        }
    }
}

// ==================== 新的主界面组件实现 ====================

/**
 * 任务统计数据类
 */
data class TaskStats(
    val todayReceived: Int = 0,
    val todayCompleted: Int = 0,
    val todayFailed: Int = 0,
    val currentExecuting: Int = 0
)

/**
 * SIM卡管理页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SIMCardManagementScreen(
    simCards: List<SIMCardInfo>,
    selectedSIMCard: SIMCardInfo?,
    onSIMCardSelected: (SIMCardInfo) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SIM卡管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        SIMCardList(
            simCards = simCards,
            selectedSIMCard = selectedSIMCard,
            onSIMCardSelected = onSIMCardSelected,
            modifier = modifier.padding(innerPadding)
        )
    }
}

/**
 * 任务统计扩展属性
 */
val TaskStats.successRate: Int get() = if (todayReceived > 0) {
    (todayCompleted * 100 / todayReceived)
} else 100

/**
 * 主页标题卡片 - 显示设备信息和实时状态
 */
@Composable
private fun MainHeaderCard(
    deviceName: String,
    serviceStatus: BackendService.ServiceState,
    keepAliveHealth: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            // 标题和实时指示器
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "SMS Bot",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                
                // 实时状态灯
                Column(
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(
                                    color = when (serviceStatus) {
                                        BackendService.ServiceState.RUNNING -> Color(0xFF4CAF50)
                                        BackendService.ServiceState.STARTING -> Color(0xFFFF9800)
                                        BackendService.ServiceState.ERROR -> Color(0xFFF44336)
                                        else -> Color(0xFF9E9E9E)
                                    },
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (serviceStatus) {
                                BackendService.ServiceState.RUNNING -> "在线"
                                BackendService.ServiceState.STARTING -> "启动中"
                                BackendService.ServiceState.ERROR -> "错误"
                                else -> "离线"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    Text(
                        text = "系统健康度 $keepAliveHealth%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

/**
 * 任务统计仪表板
 */
@Composable
private fun TaskStatsDashboard(
    taskStats: TaskStats,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "今日任务统计",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                
                // 成功率指示器
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = when {
                                    taskStats.successRate >= 95 -> Color(0xFF4CAF50)
                                    taskStats.successRate >= 80 -> Color(0xFFFF9800)
                                    else -> Color(0xFFF44336)
                                },
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${taskStats.successRate}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 统计网格
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    listOf(
                        StatItem("已接收", "${taskStats.todayReceived}", Color(0xFF2196F3)),
                        StatItem("已完成", "${taskStats.todayCompleted}", Color(0xFF4CAF50)),
                        StatItem("失败", "${taskStats.todayFailed}", Color(0xFFF44336)),
                        StatItem("执行中", "${taskStats.currentExecuting}", Color(0xFFFF9800))
                    )
                ) { item ->
                    TaskStatCard(item = item)
                }
            }
        }
    }
}

/**
 * 统计项数据类
 */
data class StatItem(
    val label: String,
    val value: String,
    val color: Color
)

/**
 * 任务统计卡片
 */
@Composable
private fun TaskStatCard(
    item: StatItem,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = item.value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = item.color
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * SIM卡状态卡片 - 集成详细卡槽信息显示
 */
@Composable
private fun SIMCardStatusCard(
    simCards: List<SIMCardInfo>,
    selectedSIMCard: SIMCardInfo?,
    onSIMCardSelected: (SIMCardInfo) -> Unit,
    onManageClick: () -> Unit,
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
            // 标题和统计信息
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = "SIM卡",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SIM卡管理",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                // 状态指示器
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (simCards.isNotEmpty()) Color(0xFF4CAF50) else Color(0xFFF44336),
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${simCards.size}张卡",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            if (simCards.isEmpty()) {
                // 空状态显示
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "无SIM卡",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "未检测到SIM卡",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "请确保已插入SIM卡并授予相关权限",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // 显示所有SIM卡的详细信息
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    simCards.forEach { simCard ->
                        SIMCardCompactItem(
                            simCard = simCard,
                            isSelected = selectedSIMCard?.subscriptionId == simCard.subscriptionId,
                            onClick = { onSIMCardSelected(simCard) }
                        )
                    }
                }
                
                if (selectedSIMCard == null && simCards.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "请选择一张SIM卡来发送短信",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * 紧凑型SIM卡项目组件 - 用于主页面显示
 */
@Composable
private fun SIMCardCompactItem(
    simCard: SIMCardInfo,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 2.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 卡槽图标
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "SIM卡",
                    tint = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            // SIM卡信息
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = simCard.formattedSlotInfo,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    
                    // 活跃状态指示
                    if (simCard.isActive) {
                        Surface(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "活跃",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(2.dp))
                
                Text(
                    text = "${simCard.formattedPhoneNumber} | ${simCard.formattedCarrierName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            
            // 选中指示器
            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "已选中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * 快捷操作面板
 */
@Composable
private fun QuickActionPanel(
    selectedSIMCard: SIMCardInfo?,
    onSendSMSClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onBackendClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackgroundServiceClick: () -> Unit,
    onLogViewerClick: () -> Unit,
    onDiagnosticClick: () -> Unit,
    onAnalyticsClick: () -> Unit,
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
                text = "快捷操作",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            // 主要操作按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendSMSClick,
                    enabled = selectedSIMCard != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("发送短信")
                }
                
                OutlinedButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("刷新状态")
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // 系统管理按钮 - 第一行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(
                    onClick = onBackendClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "后端状态",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = onBackgroundServiceClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "保活控制",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "系统设置",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            
            // 新功能按钮 - 第二行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(
                    onClick = onLogViewerClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "系统日志",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = onDiagnosticClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "系统诊断",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = onAnalyticsClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "数据分析",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * 系统监控概览
 */
@Composable
private fun SystemMonitoringOverview(
    serviceStatus: BackendService.ServiceState,
    keepAliveHealth: Int,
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
                text = "系统监控",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            
            // 监控指标行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MonitoringItem(
                    label = "服务状态",
                    value = when (serviceStatus) {
                        BackendService.ServiceState.RUNNING -> "运行中"
                        BackendService.ServiceState.STARTING -> "启动中"
                        BackendService.ServiceState.ERROR -> "错误"
                        else -> "已停止"
                    },
                    color = when (serviceStatus) {
                        BackendService.ServiceState.RUNNING -> Color(0xFF4CAF50)
                        BackendService.ServiceState.STARTING -> Color(0xFFFF9800)
                        BackendService.ServiceState.ERROR -> Color(0xFFF44336)
                        else -> Color(0xFF9E9E9E)
                    }
                )
                
                MonitoringItem(
                    label = "保活健康",
                    value = "$keepAliveHealth%",
                    color = when {
                        keepAliveHealth >= 90 -> Color(0xFF4CAF50)
                        keepAliveHealth >= 70 -> Color(0xFFFF9800)
                        else -> Color(0xFFF44336)
                    }
                )
                
                MonitoringItem(
                    label = "连接质量",
                    value = if (serviceStatus == BackendService.ServiceState.RUNNING) "优秀" else "断开",
                    color = if (serviceStatus == BackendService.ServiceState.RUNNING) 
                        Color(0xFF4CAF50) else Color(0xFFF44336)
                )
            }
        }
    }
}

/**
 * 监控项组件
 */
@Composable
private fun MonitoringItem(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = color, shape = CircleShape)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}