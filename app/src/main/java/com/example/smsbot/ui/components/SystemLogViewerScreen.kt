package com.example.smsbot.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smsbot.manager.LogManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun SystemLogViewerScreen(
    logManager: LogManager,
    modifier: Modifier = Modifier
) {
    val logs by logManager.filteredLogs.collectAsState()
    val selectedLevels by logManager.selectedLevels.collectAsState()
    val selectedCategories by logManager.selectedCategories.collectAsState()
    val searchKeyword by logManager.searchKeyword.collectAsState()
    val isRealTimeEnabled by logManager.isRealTimeEnabled.collectAsState()
    val logStatistics by remember { derivedStateOf { logManager.getLogStatistics() } }
    
    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    
    // 实时日志自动滚动
    LaunchedEffect(logs.size, isRealTimeEnabled) {
        if (isRealTimeEnabled && logs.isNotEmpty()) {
            scope.launch {
                lazyListState.animateScrollToItem(0)
            }
        }
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 顶部控制栏
        LogControlBar(
            searchKeyword = searchKeyword,
            onSearchChanged = logManager::setSearchKeyword,
            isRealTimeEnabled = isRealTimeEnabled,
            onRealTimeToggle = logManager::setRealTimeMode,
            onClearLogs = logManager::clearAllLogs,
            onExportLogs = { /* TODO: 实现导出功能 */ },
            logStatistics = logStatistics
        )
        
        // 过滤器区域
        LogFilterSection(
            selectedLevels = selectedLevels,
            selectedCategories = selectedCategories,
            onLevelsChanged = logManager::setLevelFilter,
            onCategoriesChanged = logManager::setCategoryFilter
        )
        
        // 日志列表
        Box(
            modifier = Modifier.weight(1f)
        ) {
            if (logs.isEmpty()) {
                LogEmptyState()
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs) { logEntry ->
                        LogEntryItem(
                            logEntry = logEntry,
                            searchKeyword = searchKeyword
                        )
                    }
                }
            }
            
            // 滚动到顶部按钮
            if (lazyListState.firstVisibleItemIndex > 5) {
                FloatingActionButton(
                    onClick = {
                        scope.launch {
                            lazyListState.animateScrollToItem(0)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "滚动到顶部"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogControlBar(
    searchKeyword: String,
    onSearchChanged: (String) -> Unit,
    isRealTimeEnabled: Boolean,
    onRealTimeToggle: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
    onExportLogs: () -> Unit,
    logStatistics: LogManager.LogStatistics
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 标题和统计信息
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "系统日志查看器",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "共 ${logStatistics.totalLogs} 条日志",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                // 错误和警告计数
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (logStatistics.errorCount > 0) {
                        LogLevelBadge(
                            count = logStatistics.errorCount,
                            color = MaterialTheme.colorScheme.error,
                            label = "错误"
                        )
                    }
                    if (logStatistics.warningCount > 0) {
                        LogLevelBadge(
                            count = logStatistics.warningCount,
                            color = Color(0xFFFF9800),
                            label = "警告"
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // 控制按钮行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 搜索框
                OutlinedTextField(
                    value = searchKeyword,
                    onValueChange = onSearchChanged,
                    placeholder = { Text("搜索日志...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "搜索"
                        )
                    },
                    trailingIcon = if (searchKeyword.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "清除搜索"
                                )
                            }
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                
                // 实时模式开关
                FilterChip(
                    selected = isRealTimeEnabled,
                    onClick = { onRealTimeToggle(!isRealTimeEnabled) },
                    label = { 
                        Text(if (isRealTimeEnabled) "实时中" else "实时") 
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isRealTimeEnabled) Icons.Default.PlayArrow else Icons.Default.PlayArrow,
                            contentDescription = "实时模式",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                
                // 清除按钮
                IconButton(
                    onClick = onClearLogs,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "清除日志"
                    )
                }
                
                // 导出按钮
                IconButton(onClick = onExportLogs) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "导出日志"
                    )
                }
            }
        }
    }
}

@Composable
private fun LogLevelBadge(
    count: Int,
    color: Color,
    label: String
) {
    Surface(
        color = color,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = count.toString(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun LogFilterSection(
    selectedLevels: Set<LogManager.LogLevel>,
    selectedCategories: Set<LogManager.LogCategory>,
    onLevelsChanged: (Set<LogManager.LogLevel>) -> Unit,
    onCategoriesChanged: (Set<LogManager.LogCategory>) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            // 日志级别过滤器
            Text(
                text = "日志级别",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(LogManager.LogLevel.values()) { level ->
                    LogLevelFilterChip(
                        level = level,
                        isSelected = level in selectedLevels,
                        onToggle = { isSelected ->
                            val newLevels = if (isSelected) {
                                selectedLevels + level
                            } else {
                                selectedLevels - level
                            }
                            onLevelsChanged(newLevels)
                        }
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // 日志分类过滤器
            Text(
                text = "日志分类",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(LogManager.LogCategory.values()) { category ->
                    LogCategoryFilterChip(
                        category = category,
                        isSelected = category in selectedCategories,
                        onToggle = { isSelected ->
                            val newCategories = if (isSelected) {
                                selectedCategories + category
                            } else {
                                selectedCategories - category
                            }
                            onCategoriesChanged(newCategories)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogLevelFilterChip(
    level: LogManager.LogLevel,
    isSelected: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val chipColor = when (level) {
        LogManager.LogLevel.ERROR -> MaterialTheme.colorScheme.error
        LogManager.LogLevel.WARN -> Color(0xFFFF9800)
        LogManager.LogLevel.INFO -> MaterialTheme.colorScheme.primary
        LogManager.LogLevel.DEBUG -> Color(0xFF4CAF50)
        LogManager.LogLevel.VERBOSE -> MaterialTheme.colorScheme.outline
    }
    
    FilterChip(
        selected = isSelected,
        onClick = { onToggle(!isSelected) },
        label = { Text(level.displayName) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = chipColor,
            selectedLabelColor = Color.White
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogCategoryFilterChip(
    category: LogManager.LogCategory,
    isSelected: Boolean,
    onToggle: (Boolean) -> Unit
) {
    FilterChip(
        selected = isSelected,
        onClick = { onToggle(!isSelected) },
        label = { Text(category.displayName) },
        leadingIcon = {
            Icon(
                imageVector = getCategoryIcon(category),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    )
}

@Composable
private fun getCategoryIcon(category: LogManager.LogCategory): ImageVector {
    return when (category) {
        LogManager.LogCategory.WEBSOCKET -> Icons.Default.Share
        LogManager.LogCategory.KEEPALIVE -> Icons.Default.Favorite
        LogManager.LogCategory.SMS -> Icons.Default.Email
        LogManager.LogCategory.DEVICE -> Icons.Default.Phone
        LogManager.LogCategory.NETWORK -> Icons.Default.Settings
        LogManager.LogCategory.SERVICE -> Icons.Default.Settings
        LogManager.LogCategory.ERROR -> Icons.Default.Warning
        LogManager.LogCategory.SYSTEM -> Icons.Default.Info
    }
}

@Composable
private fun LogEntryItem(
    logEntry: LogManager.LogEntry,
    searchKeyword: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = getLogLevelBackgroundColor(logEntry.level)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            // 顶部信息行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 时间戳
                Text(
                    text = logEntry.formattedTimestamp,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                // 级别和分类标签
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 级别标签
                    Surface(
                        color = getLogLevelColor(logEntry.level),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = logEntry.level.displayName,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    
                    // 分类标签
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = getCategoryIcon(logEntry.category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = logEntry.category.displayName,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            // Tag
            Text(
                text = logEntry.tag,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            // 日志消息
            Text(
                text = highlightSearchKeyword(logEntry.message, searchKeyword),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            // 异常信息（如果有）
            logEntry.throwable?.let { throwable ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Text(
                            text = "异常: ${throwable.message}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = android.util.Log.getStackTraceString(throwable),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEmptyState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.List,
                contentDescription = "无日志",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "暂无日志记录",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "开启实时模式或执行应用操作以生成日志",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun getLogLevelColor(level: LogManager.LogLevel): Color {
    return when (level) {
        LogManager.LogLevel.ERROR -> MaterialTheme.colorScheme.error
        LogManager.LogLevel.WARN -> Color(0xFFFF9800)
        LogManager.LogLevel.INFO -> MaterialTheme.colorScheme.primary
        LogManager.LogLevel.DEBUG -> Color(0xFF4CAF50)
        LogManager.LogLevel.VERBOSE -> MaterialTheme.colorScheme.outline
    }
}

@Composable
private fun getLogLevelBackgroundColor(level: LogManager.LogLevel): Color {
    return when (level) {
        LogManager.LogLevel.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.1f)
        LogManager.LogLevel.WARN -> Color(0xFFFFF3E0)
        LogManager.LogLevel.INFO -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
        LogManager.LogLevel.DEBUG -> Color(0xFFE8F5E8)
        LogManager.LogLevel.VERBOSE -> MaterialTheme.colorScheme.surfaceVariant
    }
}

// TODO: 实现搜索关键词高亮功能
@Composable
private fun highlightSearchKeyword(text: String, keyword: String): String {
    // 简化版本，后续可以实现真正的高亮
    return text
}