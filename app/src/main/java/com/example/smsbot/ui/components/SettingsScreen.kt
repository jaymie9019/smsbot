package com.example.smsbot.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smsbot.data.ServerConfig
import com.example.smsbot.manager.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 设置界面
 */
@Composable
fun SettingsScreen(
    settingsManager: SettingsManager,
    onBack: () -> Unit,
    onServerUrlChanged: (String) -> Unit,
    onDeviceNameChanged: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // 收集状态
    val serverConfigs by settingsManager.serverConfigs.collectAsState()
    val activeServerConfig by settingsManager.activeServerConfig.collectAsState()
    
    // 设备名称状态
    var deviceName by remember { mutableStateOf(settingsManager.getDeviceName()) }
    var isEditingDevice by remember { mutableStateOf(false) }
    
    // 服务器管理对话框状态
    var showAddServerDialog by remember { mutableStateOf(false) }
    var showEditServerDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var editingServerConfig by remember { mutableStateOf<ServerConfig?>(null) }
    var deletingServerConfig by remember { mutableStateOf<ServerConfig?>(null) }
    
    // 其他状态
    var showResetDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    // 服务器操作函数
    val handleServerSelect = { config: ServerConfig ->
        if (activeServerConfig?.id != config.id) {
            try {
                if (settingsManager.setActiveServerConfig(config.id)) {
                    // 通知后端服务更新地址
                    onServerUrlChanged(config.url)
                    errorMessage = "正在切换到服务器: ${config.name}"
                    
                    // 3秒后清除成功信息
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(3000)
                        errorMessage = null
                    }
                } else {
                    errorMessage = "切换服务器失败：配置错误"
                }
            } catch (e: Exception) {
                errorMessage = "切换服务器失败：${e.message}"
            }
        }
    }
    
    val handleServerEdit = { config: ServerConfig ->
        editingServerConfig = config
        showEditServerDialog = true
    }
    
    val handleServerDelete = { config: ServerConfig ->
        deletingServerConfig = config
        showDeleteConfirmDialog = true
    }
    
    val handleAddServer = {
        editingServerConfig = null
        showAddServerDialog = true
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 返回按钮和标题
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("← 返回")
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        // 设备名称设置卡片
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "设备信息",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 设备名称输入
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    label = { Text("设备名称") },
                    placeholder = { Text("我的SMS设备") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = isEditingDevice,
                    supportingText = {
                        Text("此名称将显示在服务器端，便于识别设备")
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 设备名称操作按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEditingDevice) {
                        OutlinedButton(
                            onClick = {
                                deviceName = settingsManager.getDeviceName()
                                isEditingDevice = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("取消")
                        }

                        Button(
                            onClick = {
                                if (deviceName.trim().isNotEmpty()) {
                                    android.util.Log.i("SettingsScreen", "保存设备名称: '$deviceName'")
                                    settingsManager.setDeviceName(deviceName)
                                    onDeviceNameChanged?.invoke(deviceName)
                                    isEditingDevice = false
                                    android.util.Log.i("SettingsScreen", "设备名称保存完成，当前值: '${settingsManager.getDeviceName()}'")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { isEditingDevice = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("编辑")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 服务器列表区域
        ServerListSection(
            servers = serverConfigs,
            activeServer = activeServerConfig,
            onServerSelect = handleServerSelect,
            onServerEdit = handleServerEdit,
            onServerDelete = handleServerDelete,
            onAddServer = handleAddServer
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // 显示状态信息
        if (errorMessage != null) {
            val isSuccessMessage = errorMessage!!.contains("正在切换")
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSuccessMessage) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                )
            ) {
                Text(
                    text = errorMessage!!,
                    modifier = Modifier.padding(16.dp),
                    color = if (isSuccessMessage) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // 快捷服务器设置卡片（兼容性）
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "快捷操作",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 当前服务器信息显示
                activeServerConfig?.let { config ->
                    Text(
                        text = "当前服务器：${config.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = config.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } ?: run {
                    Text(
                        text = "未选中服务器",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 快捷操作按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = handleAddServer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("添加服务器")
                    }

                    OutlinedButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("重置设置")
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 使用说明卡片
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "使用说明",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "• 服务器地址格式：ws://IP地址:端口/ws\n" +
                          "• 例如：ws://192.168.1.100:3000/ws\n" +
                          "• 支持HTTPS：wss://域名:端口/ws\n" +
                          "• 修改地址后需要重启后端服务",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 当前配置信息
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "当前配置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = settingsManager.getSettingsSummary(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    
    // 重置确认对话框
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("重置设置") },
            text = { Text("确定要重置所有设置为默认值吗？这将清除您的自定义配置。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        settingsManager.resetToDefaults()
                        deviceName = settingsManager.getDeviceName()
                        val newServerUrl = settingsManager.getServerUrl()
                        onServerUrlChanged(newServerUrl)
                        onDeviceNameChanged?.invoke(deviceName)
                        showResetDialog = false
                        isEditingDevice = false
                        errorMessage = null
                    }
                ) {
                    Text("重置")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
    
    // 添加/编辑服务器对话框
    if (showAddServerDialog || showEditServerDialog) {
        AddEditServerDialog(
            config = editingServerConfig,
            onDismiss = {
                showAddServerDialog = false
                showEditServerDialog = false
                editingServerConfig = null
            },
            onConfirm = { newConfig ->
                val success = if (editingServerConfig == null) {
                    // 添加新服务器
                    settingsManager.addServerConfig(newConfig)
                } else {
                    // 更新服务器
                    settingsManager.updateServerConfig(newConfig)
                }
                
                if (success) {
                    showAddServerDialog = false
                    showEditServerDialog = false
                    editingServerConfig = null
                    errorMessage = null
                } else {
                    errorMessage = if (editingServerConfig == null) {
                        "添加失败：服务器地址已存在"
                    } else {
                        "更新失败：服务器地址与其他配置冲突"
                    }
                }
            }
        )
    }
    
    // 删除确认对话框
    if (showDeleteConfirmDialog && deletingServerConfig != null) {
        DeleteConfirmDialog(
            serverName = deletingServerConfig!!.name,
            onDismiss = {
                showDeleteConfirmDialog = false
                deletingServerConfig = null
            },
            onConfirm = {
                if (settingsManager.deleteServerConfig(deletingServerConfig!!.id)) {
                    // 如果删除的是当前活动服务器，更新URL
                    val newActiveServer = settingsManager.getActiveServerConfig()
                    if (newActiveServer != null) {
                        onServerUrlChanged(newActiveServer.url)
                    }
                    errorMessage = null
                } else {
                    errorMessage = "删除失败：不能删除最后一个服务器"
                }
                showDeleteConfirmDialog = false
                deletingServerConfig = null
            }
        )
    }
}

/**
 * 服务器配置卡片组件
 */
@Composable
fun ServerConfigCard(
    config: ServerConfig,
    isActive: Boolean,
    onSelect: (ServerConfig) -> Unit,
    onEdit: (ServerConfig) -> Unit,
    onDelete: (ServerConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect(config) },
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isActive) 8.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // 顶部：名称和选择状态
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isActive) {
                            Icons.Default.Check
                        } else {
                            Icons.Default.Settings
                        },
                        contentDescription = if (isActive) "已选中" else "未选中",
                        tint = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = config.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        
                        if (config.isDefault) {
                            Text(
                                text = "默认服务器",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                
                // 操作按钮
                Row {
                    IconButton(
                        onClick = { onEdit(config) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "编辑",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    if (!config.isDefault) {
                        IconButton(
                            onClick = { onDelete(config) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // 服务器地址
            Text(
                text = config.url,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            
            // 描述信息
            if (config.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = config.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 服务器列表区域组件
 */
@Composable
fun ServerListSection(
    servers: List<ServerConfig>,
    activeServer: ServerConfig?,
    onServerSelect: (ServerConfig) -> Unit,
    onServerEdit: (ServerConfig) -> Unit,
    onServerDelete: (ServerConfig) -> Unit,
    onAddServer: () -> Unit,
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
            // 标题和添加按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "服务器列表",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                IconButton(
                    onClick = onAddServer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "添加服务器",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 当前选中的服务器信息
            if (activeServer != null) {
                Text(
                    text = "当前选中: ${activeServer.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            
            // 服务器列表
            servers.forEach { server ->
                ServerConfigCard(
                    config = server,
                    isActive = activeServer?.id == server.id,
                    onSelect = onServerSelect,
                    onEdit = onServerEdit,
                    onDelete = onServerDelete
                )
                
                Spacer(modifier = Modifier.height(8.dp))
            }
            
            // 使用说明
            if (servers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "点击服务器卡片可切换到该服务器，切换后需要重新连接",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * 添加/编辑服务器对话框
 */
@Composable
fun AddEditServerDialog(
    config: ServerConfig?,
    onDismiss: () -> Unit,
    onConfirm: (ServerConfig) -> Unit
) {
    var name by remember(config) { mutableStateOf(config?.name ?: "") }
    var url by remember(config) { mutableStateOf(config?.url ?: "") }
    var description by remember(config) { mutableStateOf(config?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    
    // 清除验证错误当输入改变时
    LaunchedEffect(name, url) {
        validationError = null
    }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (config == null) "添加服务器" else "编辑服务器")
        },
        text = {
            Column {
                // 服务器名称
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("服务器名称") },
                    placeholder = { Text("例如：本地服务器") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // 服务器地址
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("WebSocket地址") },
                    placeholder = { Text("ws://192.168.1.100:3000/ws") },
                    modifier = Modifier.fillMaxWidth(),
                    isError = validationError != null,
                    supportingText = {
                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text("格式: ws://IP地址:端口/路径")
                        }
                    }
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // 描述(可选)
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("描述（可选）") },
                    placeholder = { Text("服务器描述信息") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    // 验证输入
                    when {
                        name.trim().isBlank() -> {
                            validationError = "服务器名称不能为空"
                        }
                        url.trim().isBlank() -> {
                            validationError = "服务器地址不能为空"
                        }
                        else -> {
                            val urlValidation = ServerConfig.validateUrl(url)
                            if (!urlValidation.isValid) {
                                validationError = urlValidation.errorMessage
                            } else {
                                // 创建或更新配置
                                val newConfig = if (config == null) {
                                    ServerConfig(
                                        id = ServerConfig.generateId(),
                                        name = name.trim(),
                                        url = url.trim(),
                                        description = description.trim()
                                    )
                                } else {
                                    config.copy(
                                        name = name.trim(),
                                        url = url.trim(),
                                        description = description.trim()
                                    )
                                }
                                onConfirm(newConfig)
                            }
                        }
                    }
                }
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

/**
 * 删除确认对话框
 */
@Composable
fun DeleteConfirmDialog(
    serverName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除服务器") },
        text = {
            Text("确定要删除服务器 \"$serverName\" 吗？\n\n此操作不可撤销。")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("删除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
