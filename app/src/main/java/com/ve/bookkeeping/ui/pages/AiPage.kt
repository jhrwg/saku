@file:OptIn(ExperimentalMaterial3Api::class)

package com.ve.bookkeeping.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ve.bookkeeping.data.AiClient
import com.ve.bookkeeping.data.AiPrefs
import kotlinx.coroutines.launch

/**
 * AI 解析设置：内置免费通道 / 自定义服务商 / 关闭。
 */
@Composable
fun AiPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AiPrefs(context) }
    var mode by remember { mutableStateOf(prefs.mode) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var model by remember { mutableStateOf(prefs.model) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "AI 记账", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = "遇到「上周和同事吃饭 AA 后我付了 386」这种句子，本地规则拆不出来时，交给 AI 解析。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AiPrefs.Mode.Builtin to "内置免费",
                    AiPrefs.Mode.Custom to "自定义",
                    AiPrefs.Mode.Off to "关闭",
                ).forEach { (m, label) ->
                    FilterChip(
                        selected = mode == m,
                        onClick = {
                            mode = m
                            prefs.mode = m
                            status = null
                        },
                        label = { Text(text = label) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (mode) {
                AiPrefs.Mode.Builtin -> {
                    InfoCard(
                        title = "内置免费通道",
                        lines = listOf(
                            "服务：公共 AI 网关（OpenAI 兼容，不需要 key）",
                            "优点：开箱即用，零配置",
                            "缺点：速度和质量一般，句子会被发到第三方",
                        ),
                    )
                }

                AiPrefs.Mode.Custom -> {
                    Text(
                        text = "常用服务商（点一下自动填地址）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiPrefs.PRESETS.take(3).forEach { (name, url) ->
                            TextButton(onClick = { baseUrl = url }) { Text(text = name) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiPrefs.PRESETS.drop(3).forEach { (name, url) ->
                            TextButton(onClick = { baseUrl = url }) { Text(text = name) }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it; prefs.baseUrl = it },
                        label = { Text(text = "Base URL（例如 https://api.deepseek.com/v1）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it; prefs.apiKey = it },
                        label = { Text(text = "API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it; prefs.model = it },
                        label = { Text(text = "模型名（留空默认 gpt-4o-mini）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Key 只保存在本机，请求直接发给你填的服务商，不经过我们的服务器。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AiPrefs.Mode.Off -> {
                    InfoCard(
                        title = "已关闭",
                        lines = listOf("只使用本地规则解析，不联网、不发送任何内容。"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val trio = prefs.endpoint() ?: run {
                            status = "先选择模式或填写 Base URL"
                            return@Button
                        }
                        testing = true
                        status = "正在测试…"
                        scope.launch {
                            val result = AiClient.parse(
                                text = "午饭 32 微信",
                                template = trio,
                                categories = listOf("c1" to "餐饮", "c2" to "交通"),
                                accounts = listOf("a1" to "微信零钱", "a2" to "支付宝"),
                            )
                            testing = false
                            status = if (result == null) {
                                "测试失败：检查地址 / Key / 网络"
                            } else {
                                "测试通过：金额 ${result.parsed.amount}，备注「${result.parsed.note}」"
                            }
                        }
                    },
                    enabled = !testing,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(text = if (testing) "测试中…" else "测试连接")
                }
                Spacer(modifier = Modifier.padding(6.dp))
                status?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "提示：AI 只在本地规则解析失败时才会被调用，正常记账不联网。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                RoundedCornerShape(16.dp),
            )
            .padding(14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        lines.forEach {
            Text(
                text = "· $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
