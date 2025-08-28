package com.example.smsbot.manager

import android.content.Context
import android.util.Log
import com.example.smsbot.data.*
import com.example.smsbot.network.WebSocketManager
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 任务管理器
 * 负责处理从后端接收的任务并执行相应操作
 */
class TaskManager(
    private val context: Context,
    private val webSocketManager: WebSocketManager
) {
    
    companion object {
        private const val TAG = "TaskManager"
    }
    
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private val smsManager = SMSManager(context)
    private val simCardManager = SIMCardManager(context)
    
    // 当前任务状态
    private val _currentTasks = MutableStateFlow<List<TaskInfo>>(emptyList())
    val currentTasks: StateFlow<List<TaskInfo>> = _currentTasks.asStateFlow()
    
    // 任务统计
    private val _taskStats = MutableStateFlow(TaskStats())
    val taskStats: StateFlow<TaskStats> = _taskStats.asStateFlow()
    
    /**
     * 任务信息
     */
    data class TaskInfo(
        val taskId: String,
        val type: String,
        val status: TaskStatus,
        val phoneNumber: String = "",
        val message: String = "",
        val simSlot: Int = -1,
        val createdAt: Long = System.currentTimeMillis(),
        val completedAt: Long? = null,
        val errorMessage: String? = null
    )
    
    /**
     * 任务状态
     */
    enum class TaskStatus {
        RECEIVED,    // 已接收
        EXECUTING,   // 执行中
        COMPLETED,   // 已完成
        FAILED       // 失败
    }
    
    /**
     * 任务统计
     */
    data class TaskStats(
        val totalReceived: Int = 0,
        val totalCompleted: Int = 0,
        val totalFailed: Int = 0,
        val currentExecuting: Int = 0
    )
    
    /**
     * 初始化任务管理器
     */
    fun initialize() {
        Log.i(TAG, "任务管理器已初始化")

        // 添加WebSocket消息监听器（使用addMessageListener而不是setMessageListener）
        webSocketManager.addMessageListener { message ->
            Log.d(TAG, "TaskManager收到WebSocket消息: type=${message.type}")
            handleIncomingMessage(message)
        }

        Log.i(TAG, "任务管理器消息监听器已设置")
    }
    
    /**
     * 处理接收到的WebSocket消息
     */
    private fun handleIncomingMessage(message: WebSocketMessage) {
        Log.i(TAG, "TaskManager处理消息: type=${message.type}")
        
        when (message.type) {
            MessageType.SMS_SEND_COMMAND -> {
                Log.i(TAG, "处理SMS发送命令")
                handleSMSSendTask(message)
            }
            else -> {
                Log.d(TAG, "未处理的消息类型: ${message.type}")
            }
        }
    }
    
    /**
     * 处理短信发送任务
     */
    private fun handleSMSSendTask(message: WebSocketMessage) {
        try {
            Log.d(TAG, "开始处理SMS发送任务，原始消息数据: ${message.data}")

            // 解析任务数据
            val taskDataJson = gson.toJson(message.data)
            Log.d(TAG, "任务数据JSON: $taskDataJson")

            val taskData = gson.fromJson(taskDataJson, SMSSendTaskData::class.java)
            Log.d(TAG, "解析后的任务数据: $taskData")

            // 清理手机号码格式（去除空格和其他特殊字符）
            val cleanPhoneNumber = cleanPhoneNumber(taskData.phoneNumber)
            
            Log.i(TAG, "收到短信发送任务: ${taskData.taskId}")
            Log.d(TAG, "原始号码: ${taskData.phoneNumber}")
            Log.d(TAG, "清理后号码: $cleanPhoneNumber")
            Log.d(TAG, "任务详情: 号码=$cleanPhoneNumber, 内容=${taskData.message}, SIM卡槽=${taskData.simSlot}")
            
            // 创建任务信息
            val taskInfo = TaskInfo(
                taskId = taskData.taskId,
                type = MessageType.SMS_SEND_COMMAND,
                status = TaskStatus.RECEIVED,
                phoneNumber = cleanPhoneNumber, // 使用清理后的号码
                message = taskData.message,
                simSlot = taskData.simSlot
            )
            
            // 添加到任务列表
            addTask(taskInfo)
            
            // 更新统计
            updateStats { it.copy(totalReceived = it.totalReceived + 1) }
            
            // 异步执行任务（传递清理后的手机号）
            scope.launch {
                val cleanTaskData = taskData.copy(phoneNumber = cleanPhoneNumber)
                executeSMSTask(taskInfo, cleanTaskData)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "处理短信发送任务失败: ${e.message}", e)
        }
    }
    
    /**
     * 执行短信发送任务
     */
    private suspend fun executeSMSTask(taskInfo: TaskInfo, taskData: SMSSendTaskData) {
        Log.i(TAG, "开始执行短信任务: ${taskInfo.taskId}")
        
        // 更新任务状态为执行中
        updateTask(taskInfo.taskId) { task ->
            task.copy(status = TaskStatus.EXECUTING)
        }
        updateStats { it.copy(currentExecuting = it.currentExecuting + 1) }
        
        try {
            // 获取SIM卡信息
            val simCards = simCardManager.getAllSIMCards()
            val targetSimCard = simCards.find { it.slotIndex == taskData.simSlot }
            
            if (targetSimCard == null) {
                throw Exception("未找到指定的SIM卡槽: ${taskData.simSlot}")
            }
            
            Log.i(TAG, "使用SIM卡: 卡槽${targetSimCard.slotIndex}, ${targetSimCard.formattedCarrierName}")
            
            // 执行短信发送 (在主线程中执行，因为SMS API需要在主线程)
            withContext(Dispatchers.Main) {
                var taskCompleted = false
                
                smsManager.sendSMS(
                    phoneNumber = taskData.phoneNumber,
                    message = taskData.message,
                    simCardInfo = targetSimCard,
                    onSuccess = {
                        if (!taskCompleted) {
                            taskCompleted = true
                            Log.i(TAG, "短信发送成功: ${taskInfo.taskId}")
                            
                            // 更新任务状态为完成
                            updateTask(taskInfo.taskId) { task ->
                                task.copy(
                                    status = TaskStatus.COMPLETED,
                                    completedAt = System.currentTimeMillis()
                                )
                            }
                            
                            // 发送确认消息到后端
                            sendTaskConfirmation(taskData.taskId, "success", null)
                            
                            // 更新统计
                            updateStats { stats ->
                                stats.copy(
                                    totalCompleted = stats.totalCompleted + 1,
                                    currentExecuting = stats.currentExecuting - 1
                                )
                            }
                        }
                    },
                    onFailure = { error ->
                        if (!taskCompleted) {
                            taskCompleted = true
                            Log.e(TAG, "短信发送失败: ${taskInfo.taskId}, 错误: $error")
                            
                            // 更新任务状态为失败
                            updateTask(taskInfo.taskId) { task ->
                                task.copy(
                                    status = TaskStatus.FAILED,
                                    completedAt = System.currentTimeMillis(),
                                    errorMessage = error
                                )
                            }
                            
                            // 发送确认消息到后端
                            sendTaskConfirmation(taskData.taskId, "failed", error)
                            
                            // 更新统计
                            updateStats { stats ->
                                stats.copy(
                                    totalFailed = stats.totalFailed + 1,
                                    currentExecuting = stats.currentExecuting - 1
                                )
                            }
                        }
                    }
                )
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "执行短信任务失败: ${taskInfo.taskId}, 错误: ${e.message}", e)
            
            // 更新任务状态为失败
            updateTask(taskInfo.taskId) { task ->
                task.copy(
                    status = TaskStatus.FAILED,
                    completedAt = System.currentTimeMillis(),
                    errorMessage = e.message
                )
            }
            
            // 发送确认消息到后端
            sendTaskConfirmation(taskData.taskId, "failed", e.message)
            
            // 更新统计
            updateStats { stats ->
                stats.copy(
                    totalFailed = stats.totalFailed + 1,
                    currentExecuting = stats.currentExecuting - 1
                )
            }
        }
    }
    
    /**
     * 发送任务完成确认到后端
     */
    private fun sendTaskConfirmation(taskId: String, status: String, errorMessage: String?) {
        val confirmData = SMSSentConfirmData(
            taskId = taskId,
            status = status,
            errorMessage = errorMessage
        )
        
        val message = WebSocketMessage(
            type = MessageType.SMS_SENT_CONFIRM,
            data = confirmData
        )
        
        // 调试：打印序列化前的数据
        Log.d(TAG, "准备发送确认消息 - taskId: $taskId, status: $status, errorMessage: $errorMessage")
        Log.d(TAG, "确认数据对象: $confirmData")
        
        val success = webSocketManager.sendMessage(message)
        Log.d(TAG, "任务确认消息发送${if (success) "成功" else "失败"}: $taskId, 状态: $status")
    }
    
    /**
     * 添加任务到列表
     */
    private fun addTask(task: TaskInfo) {
        val currentList = _currentTasks.value.toMutableList()
        currentList.add(0, task) // 添加到列表头部
        
        // 保持任务列表不超过50个
        if (currentList.size > 50) {
            currentList.removeAt(currentList.size - 1)
        }
        
        _currentTasks.value = currentList
    }
    
    /**
     * 更新指定任务
     */
    private fun updateTask(taskId: String, updateFn: (TaskInfo) -> TaskInfo) {
        val currentList = _currentTasks.value.toMutableList()
        val index = currentList.indexOfFirst { it.taskId == taskId }
        
        if (index != -1) {
            currentList[index] = updateFn(currentList[index])
            _currentTasks.value = currentList
        }
    }
    
    /**
     * 更新统计信息
     */
    private fun updateStats(updateFn: (TaskStats) -> TaskStats) {
        _taskStats.value = updateFn(_taskStats.value)
    }
    
    /**
     * 清理资源
     */
    fun cleanup() {
        Log.i(TAG, "清理任务管理器资源")
        scope.cancel()
    }
    
    /**
     * 获取任务状态文本
     */
    fun getTaskStatusText(status: TaskStatus): String {
        return when (status) {
            TaskStatus.RECEIVED -> "已接收"
            TaskStatus.EXECUTING -> "执行中"
            TaskStatus.COMPLETED -> "已完成"
            TaskStatus.FAILED -> "失败"
        }
    }
    
    /**
     * 清理手机号码格式
     * 去除空格、短横线等格式字符，保留纯数字
     */
    private fun cleanPhoneNumber(phoneNumber: String): String {
        return phoneNumber
            .replace("\\s+".toRegex(), "") // 去除所有空格
            .replace("-", "")              // 去除短横线
            .replace("(", "")              // 去除左括号
            .replace(")", "")              // 去除右括号
            .replace("+", "")              // 去除加号
            .trim()                        // 去除首尾空格
    }
}