package com.example.smsbot.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smsbot.manager.AnalyticsManager
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun DataAnalyticsScreen(
    analyticsManager: AnalyticsManager,
    modifier: Modifier = Modifier
) {
    val taskAnalytics by analyticsManager.taskAnalytics.collectAsState()
    val keepAliveAnalytics by analyticsManager.keepAliveAnalytics.collectAsState()
    val networkAnalytics by analyticsManager.networkAnalytics.collectAsState()
    val performanceAnalytics by analyticsManager.performanceAnalytics.collectAsState()
    val isDataCollectionEnabled by analyticsManager.isDataCollectionEnabled.collectAsState()
    
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 标题和控制栏
        item {
            AnalyticsHeaderCard(
                isDataCollectionEnabled = isDataCollectionEnabled,
                onToggleDataCollection = analyticsManager::setDataCollectionEnabled,
                onClearData = analyticsManager::clearAllAnalyticsData
            )
        }
        
        // 综合概览卡片
        item {
            OverviewSummaryCard(
                taskAnalytics = taskAnalytics,
                keepAliveAnalytics = keepAliveAnalytics,
                networkAnalytics = networkAnalytics,
                performanceAnalytics = performanceAnalytics
            )
        }
        
        // 任务执行统计
        item {
            TaskAnalyticsCard(taskAnalytics = taskAnalytics)
        }
        
        // 保活策略效果分析
        item {
            KeepAliveAnalyticsCard(keepAliveAnalytics = keepAliveAnalytics)
        }
        
        // 网络连接稳定性
        item {
            NetworkAnalyticsCard(networkAnalytics = networkAnalytics)
        }
        
        // 性能影响评估
        item {
            PerformanceAnalyticsCard(performanceAnalytics = performanceAnalytics)
        }
    }
}

@Composable
private fun AnalyticsHeaderCard(
    isDataCollectionEnabled: Boolean,
    onToggleDataCollection: (Boolean) -> Unit,
    onClearData: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "数据统计分析中心",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "深度洞察应用使用数据",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 清除数据按钮
                    OutlinedButton(
                        onClick = onClearData,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "清除数据",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("清除")
                    }
                    
                    // 数据收集开关
                    FilterChip(
                        selected = isDataCollectionEnabled,
                        onClick = { onToggleDataCollection(!isDataCollectionEnabled) },
                        label = { 
                            Text(if (isDataCollectionEnabled) "收集中" else "已暂停") 
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isDataCollectionEnabled) Icons.Default.PlayArrow else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSummaryCard(
    taskAnalytics: AnalyticsManager.TaskAnalytics,
    keepAliveAnalytics: AnalyticsManager.KeepAliveAnalytics,
    networkAnalytics: AnalyticsManager.NetworkAnalytics,
    performanceAnalytics: AnalyticsManager.PerformanceAnalytics
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Text(
                text = "系统健康概览",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 任务成功率
                OverviewMetric(
                    title = "任务成功率",
                    value = "${(taskAnalytics.successRate * 100).roundToInt()}%",
                    icon = Icons.Default.List,
                    color = getPerformanceColor(taskAnalytics.successRate),
                    modifier = Modifier.weight(1f)
                )
                
                // 保活稳定性
                OverviewMetric(
                    title = "保活稳定性",
                    value = "${keepAliveAnalytics.stabilityScore.roundToInt()}%",
                    icon = Icons.Default.Favorite,
                    color = getPerformanceColor(keepAliveAnalytics.stabilityScore / 100.0),
                    modifier = Modifier.weight(1f)
                )
                
                // 网络稳定性
                OverviewMetric(
                    title = "网络稳定性",
                    value = "${networkAnalytics.connectionStabilityScore.roundToInt()}%",
                    icon = Icons.Default.Settings,
                    color = getPerformanceColor(networkAnalytics.connectionStabilityScore / 100.0),
                    modifier = Modifier.weight(1f)
                )
                
                // 性能评分
                OverviewMetric(
                    title = "性能评分",
                    value = "${performanceAnalytics.performanceScore.roundToInt()}",
                    icon = Icons.Default.Settings,
                    color = getPerformanceColor(performanceAnalytics.performanceScore / 100.0),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OverviewMetric(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = color,
                modifier = Modifier.size(28.dp)
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
        
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TaskAnalyticsCard(
    taskAnalytics: AnalyticsManager.TaskAnalytics
) {
    ExpandableAnalyticsCard(
        title = "任务执行统计",
        icon = Icons.Default.List,
        summary = "24小时: ${taskAnalytics.tasksLast24Hours}个任务 | 成功率: ${(taskAnalytics.successRate * 100).roundToInt()}%"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 关键指标
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MetricCard(
                    title = "总任务数",
                    value = taskAnalytics.totalTasks.toString(),
                    icon = Icons.Default.List,
                    modifier = Modifier.weight(1f)
                )
                
                MetricCard(
                    title = "平均执行时间",
                    value = "${taskAnalytics.averageExecutionTime.roundToInt()}ms",
                    icon = Icons.Default.Info,
                    modifier = Modifier.weight(1f)
                )
            }
            
            // 任务类型分布
            if (taskAnalytics.taskTypeDistribution.isNotEmpty()) {
                Text(
                    text = "任务类型分布",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(taskAnalytics.taskTypeDistribution.toList()) { (type, count) ->
                        TaskTypeItem(
                            taskType = type,
                            count = count,
                            total = taskAnalytics.totalTasks
                        )
                    }
                }
            }
            
            // 每日趋势
            if (taskAnalytics.dailyTrend.isNotEmpty()) {
                Text(
                    text = "最近7天趋势",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                SimpleTrendChart(
                    data = taskAnalytics.dailyTrend.map { it.successRate.toFloat() },
                    labels = taskAnalytics.dailyTrend.map { it.date.substring(5) } // MM-dd
                )
            }
            
            // 高峰时段
            if (taskAnalytics.peakHours.isNotEmpty()) {
                Text(
                    text = "高峰时段: ${taskAnalytics.peakHours.joinToString(", ") { "${it}时" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun KeepAliveAnalyticsCard(
    keepAliveAnalytics: AnalyticsManager.KeepAliveAnalytics
) {
    ExpandableAnalyticsCard(
        title = "保活策略效果分析",
        icon = Icons.Default.Favorite,
        summary = "稳定性评分: ${keepAliveAnalytics.stabilityScore.roundToInt()}% | ${keepAliveAnalytics.optimalStrategyCombination.size}个最佳策略"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 策略有效性排行
            if (keepAliveAnalytics.strategyEffectiveness.isNotEmpty()) {
                Text(
                    text = "策略效果排行",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    keepAliveAnalytics.strategyEffectiveness
                        .toList()
                        .sortedByDescending { it.second }
                        .take(5)
                        .forEach { (strategy, effectiveness) ->
                            StrategyEffectivenessItem(
                                strategy = strategy,
                                effectiveness = effectiveness
                            )
                        }
                }
            }
            
            // 最佳策略组合
            if (keepAliveAnalytics.optimalStrategyCombination.isNotEmpty()) {
                Text(
                    text = "推荐策略组合",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(keepAliveAnalytics.optimalStrategyCombination) { strategy ->
                        AssistChip(
                            onClick = { },
                            label = { Text(strategy.displayName) },
                            leadingIcon = {
                                Icon(
                                    imageVector = getStrategyIcon(strategy),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
            
            // 优化建议
            if (keepAliveAnalytics.strategyRecommendations.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "优化建议",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        keepAliveAnalytics.strategyRecommendations.forEach { suggestion ->
                            Text(
                                text = "• $suggestion",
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

@Composable
private fun NetworkAnalyticsCard(
    networkAnalytics: AnalyticsManager.NetworkAnalytics
) {
    ExpandableAnalyticsCard(
        title = "网络连接稳定性",
        icon = Icons.Default.Settings,
        summary = "稳定性: ${networkAnalytics.connectionStabilityScore.roundToInt()}% | 平均延迟: ${networkAnalytics.averageLatency.roundToInt()}ms"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 关键网络指标
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MetricCard(
                    title = "断线频率",
                    value = "${String.format("%.1f", networkAnalytics.disconnectionFrequency)}/时",
                    icon = Icons.Default.Settings,
                    modifier = Modifier.weight(1f)
                )
                
                MetricCard(
                    title = "重连成功率",
                    value = "${(networkAnalytics.reconnectionSuccessRate * 100).roundToInt()}%",
                    icon = Icons.Default.Refresh,
                    modifier = Modifier.weight(1f)
                )
            }
            
            // 网络类型偏好
            if (networkAnalytics.networkTypePreference.isNotEmpty()) {
                Text(
                    text = "网络类型使用分布",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    networkAnalytics.networkTypePreference.forEach { (type, percentage) ->
                        NetworkTypeUsageItem(
                            networkType = type,
                            percentage = percentage
                        )
                    }
                }
            }
            
            // 24小时稳定性趋势
            if (networkAnalytics.stabilityTrend.isNotEmpty()) {
                Text(
                    text = "24小时稳定性趋势",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                HourlyStabilityChart(
                    stabilityData = networkAnalytics.stabilityTrend
                )
            }
        }
    }
}

@Composable
private fun PerformanceAnalyticsCard(
    performanceAnalytics: AnalyticsManager.PerformanceAnalytics
) {
    ExpandableAnalyticsCard(
        title = "设备性能影响评估",
        icon = Icons.Default.Settings,
        summary = "性能评分: ${performanceAnalytics.performanceScore.roundToInt()} | 内存: ${String.format("%.1f", performanceAnalytics.averageMemoryUsage)}MB"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 性能关键指标
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MetricCard(
                    title = "电池影响",
                    value = "${performanceAnalytics.batteryImpactScore.roundToInt()}分",
                    icon = Icons.Default.Info,
                    modifier = Modifier.weight(1f)
                )
                
                MetricCard(
                    title = "网络使用",
                    value = formatDataSize(performanceAnalytics.networkUsageTotal),
                    icon = Icons.Default.Info,
                    modifier = Modifier.weight(1f)
                )
            }
            
            // 内存使用趋势
            if (performanceAnalytics.memoryTrend.isNotEmpty()) {
                Text(
                    text = "内存使用趋势",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                MemoryTrendChart(
                    memoryData = performanceAnalytics.memoryTrend
                )
            }
            
            // 性能优化建议
            if (performanceAnalytics.optimizationSuggestions.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "性能优化建议",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        performanceAnalytics.optimizationSuggestions.forEach { suggestion ->
                            Text(
                                text = "• $suggestion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
            
            // 与同类应用对比
            val comparison = performanceAnalytics.comparisonWithSimilarApps
            if (comparison.memoryUsageRanking != "未知") {
                Text(
                    text = "与同类应用对比",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "内存使用: ${comparison.memoryUsageRanking}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "电池使用: ${comparison.batteryUsageRanking}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "网络使用: ${comparison.networkUsageRanking}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

// 辅助组件
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun ExpandableAnalyticsCard(
    title: String,
    icon: ImageVector,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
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
private fun MetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TaskTypeItem(
    taskType: AnalyticsManager.TaskType,
    count: Int,
    total: Int
) {
    val percentage = if (total > 0) (count * 100) / total else 0
    
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = taskType.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$count ($percentage%)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun StrategyEffectivenessItem(
    strategy: AnalyticsManager.KeepAliveStrategy,
    effectiveness: Double
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = getStrategyIcon(strategy),
            contentDescription = null,
            tint = getPerformanceColor(effectiveness / 100.0),
            modifier = Modifier.size(20.dp)
        )
        
        Spacer(modifier = Modifier.width(8.dp))
        
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = strategy.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            LinearProgressIndicator(
                progress = (effectiveness / 100.0).toFloat().coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                color = getPerformanceColor(effectiveness / 100.0),
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )
        }
        
        Spacer(modifier = Modifier.width(8.dp))
        
        Text(
            text = "${effectiveness.roundToInt()}%",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = getPerformanceColor(effectiveness / 100.0)
        )
    }
}

@Composable
private fun NetworkTypeUsageItem(
    networkType: String,
    percentage: Double
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = when (networkType) {
                "WiFi" -> Icons.Default.Settings
                "移动数据" -> Icons.Default.Phone
                else -> Icons.Default.Settings
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        
        Spacer(modifier = Modifier.width(8.dp))
        
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = networkType,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            LinearProgressIndicator(
                progress = percentage.toFloat().coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )
        }
        
        Spacer(modifier = Modifier.width(8.dp))
        
        Text(
            text = "${(percentage * 100).roundToInt()}%",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

// 简化的图表组件
@Composable
private fun SimpleTrendChart(
    data: List<Float>,
    labels: List<String>
) {
    // 简化版本的趋势图表
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "趋势图表 (简化版)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { index, label ->
                    if (index < data.size) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((data[index] * 40).dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyStabilityChart(
    stabilityData: List<AnalyticsManager.HourlyStability>
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "24小时稳定性分布",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(stabilityData) { hourData ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height((hourData.stabilityScore * 0.4).dp.coerceAtLeast(2.dp))
                                .background(
                                    getPerformanceColor(hourData.stabilityScore / 100.0),
                                    RoundedCornerShape(1.dp)
                                )
                        )
                        if (hourData.hour % 6 == 0) {
                            Text(
                                text = "${hourData.hour}",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTrendChart(
    memoryData: List<Double>
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "最近内存使用变化",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            val maxMemory = memoryData.maxOrNull() ?: 1.0
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                memoryData.forEach { memory ->
                    val normalizedHeight = (memory / maxMemory) * 30
                    
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(normalizedHeight.dp.coerceAtLeast(2.dp))
                            .background(
                                MaterialTheme.colorScheme.secondary,
                                RoundedCornerShape(1.dp)
                            )
                    )
                }
            }
        }
    }
}

// 辅助函数
@Composable
private fun getPerformanceColor(ratio: Double): Color {
    return when {
        ratio >= 0.8 -> Color(0xFF4CAF50)
        ratio >= 0.6 -> Color(0xFF8BC34A)
        ratio >= 0.4 -> Color(0xFFFF9800)
        ratio >= 0.2 -> Color(0xFFFF5722)
        else -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun getStrategyIcon(strategy: AnalyticsManager.KeepAliveStrategy): ImageVector {
    return when (strategy) {
        AnalyticsManager.KeepAliveStrategy.WAKE_LOCK -> Icons.Default.Lock
        AnalyticsManager.KeepAliveStrategy.NETWORK_KEEPALIVE -> Icons.Default.Settings
        AnalyticsManager.KeepAliveStrategy.AUDIO_FOCUS -> Icons.Default.Person
        AnalyticsManager.KeepAliveStrategy.SENSOR_KEEPALIVE -> Icons.Default.Settings
        AnalyticsManager.KeepAliveStrategy.LOCATION_KEEPALIVE -> Icons.Default.LocationOn
        AnalyticsManager.KeepAliveStrategy.JOB_SCHEDULER -> Icons.Default.Info
        AnalyticsManager.KeepAliveStrategy.SYSTEM_API -> Icons.Default.Build
        AnalyticsManager.KeepAliveStrategy.BATTERY_OPTIMIZATION -> Icons.Default.Info
    }
}

private fun formatDataSize(sizeInKB: Long): String {
    return when {
        sizeInKB < 1024 -> "${sizeInKB}KB"
        sizeInKB < 1024 * 1024 -> "${String.format("%.1f", sizeInKB / 1024.0)}MB"
        else -> "${String.format("%.2f", sizeInKB / (1024.0 * 1024.0))}GB"
    }
}