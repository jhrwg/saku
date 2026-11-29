@file:OptIn(ExperimentalMaterial3Api::class)

package com.ve.bookkeeping.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ve.bookkeeping.ui.components.PageScaffold
import com.ve.bookkeeping.ui.components.SectionCard
import kotlinx.coroutines.launch

/**
 * AI 解析设置：内置免费通道 / 自定义服务商 / 关闭。
 *
 * 和其它二级页一样用 [PageScaffold]：不显示左上角返回箭头，靠系统返回手势/键返回。
 */
@Composable
fun AiPage(onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val context = LocalContext.current
    val prefs = remember { AiPrefs(context) }
    var mode by remember { mutableStateOf(prefs.mode) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var model by remember { mutableStateOf(prefs.model) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    PageScaffold(
        title = "AI 记账",
        subtitle = "复杂句子交给 AI 拆，正常记账不联网",
        onBack = onBack,
    ) {
        SectionCard(title = "使用方式") {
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
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "只有在「一句话记账」本地规则拆不出金额时，才会调用 AI；" +
                    "正常记账、语音、OCR 都不联网。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (mode) {
            AiPrefs.Mode.Builtin -> SectionCard(title = "内置免费通道") {
                Bullet("服务：公共 AI 网关（OpenAI 兼容，不需要 Key）")
                Bullet("优点：装好就能用，零配置")
                Bullet("缺点：速度和质量一般，句子会发到第三方")
            }

            AiPrefs.Mode.Custom -> SectionCard(title = "自定义服务商") {
                Text(
                    text = "点一下自动填地址",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AiPrefs.PRESETS.take(3).forEach { (name, url) ->
                        TextButton(onClick = { baseUrl = url; prefs.baseUrl = url }) {
                            Text(text = name, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AiPrefs.PRESETS.drop(3).forEach { (name, url) ->
                        TextButton(onClick = { baseUrl = url; prefs.baseUrl = url }) {
                            Text(text = name, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; prefs.baseUrl = it },
                    label = { Text(text = "Base URL") },
                    placeholder = { Text(text = "https://api.deepseek.com/v1") },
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
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Key 只存在本机，请求直连你填的服务商，不经过我们的服务器。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AiPrefs.Mode.Off -> SectionCard(title = "已关闭") {
                Bullet("只用本地规则解析，不联网、不发送任何内容。")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionCard(title = "测试连接") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val trio = prefs.endpoint()
                        if (trio == null) {
                            status = "先选模式或填 Base URL"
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
            }
            status?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun Bullet(text: String) {
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
