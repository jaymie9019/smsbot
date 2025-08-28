package com.example.smsbot.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.smsbot.data.SIMCardInfo

@Composable
fun SendSMSScreen(
    selectedSIMCard: SIMCardInfo?,
    onSendSMS: (String, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var phoneNumber by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isPhoneNumberError by remember { mutableStateOf(false) }
    var isMessageError by remember { mutableStateOf(false) }
    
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
                text = "发送短信",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 当前选中的SIM卡信息
        selectedSIMCard?.let { simCard ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "使用 ${simCard.formattedSlotInfo}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "号码: ${simCard.formattedPhoneNumber}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "运营商: ${simCard.formattedCarrierName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 接收方手机号码输入
        OutlinedTextField(
            value = phoneNumber,
            onValueChange = { 
                phoneNumber = it
                isPhoneNumberError = false
            },
            label = { Text("接收方手机号码") },
            placeholder = { Text("请输入手机号码") },
            modifier = Modifier.fillMaxWidth(),
            isError = isPhoneNumberError,
            supportingText = if (isPhoneNumberError) {
                { Text("请输入有效的手机号码") }
            } else null,
            singleLine = true
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // 短信内容输入
        OutlinedTextField(
            value = message,
            onValueChange = { 
                message = it
                isMessageError = false
            },
            label = { Text("短信内容") },
            placeholder = { Text("请输入要发送的短信内容") },
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            isError = isMessageError,
            supportingText = if (isMessageError) {
                { Text("短信内容不能为空") }
            } else {
                { Text("${message.length}/70 字符") }
            },
            maxLines = 4
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 发送按钮
        Button(
            onClick = {
                // 验证输入
                var hasError = false
                
                if (phoneNumber.isBlank()) {
                    isPhoneNumberError = true
                    hasError = true
                }
                
                if (message.isBlank()) {
                    isMessageError = true
                    hasError = true
                }
                
                if (!hasError && selectedSIMCard != null) {
                    onSendSMS(phoneNumber, message)
                    // 清空输入框
                    phoneNumber = ""
                    message = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = selectedSIMCard != null
        ) {
            Text(
                text = "发送短信",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        
        if (selectedSIMCard == null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "请先选择一张SIM卡",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}