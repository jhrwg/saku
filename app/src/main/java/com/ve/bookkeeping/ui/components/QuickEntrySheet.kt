@file:OptIn(ExperimentalMaterial3Api::class)

package com.ve.bookkeeping.ui.components

import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.ve.bookkeeping.data.QuickEntryParser
import com.ve.bookkeeping.data.QuickParsed
import kotlinx.coroutines.launch

/**
 * 一句话记账：说一句或打一句「午饭 32 微信 昨天」，自动拆出金额/分类/账户/日期。
 *
 * 纯本地规则解析；拆不出来时可选让 AI 兜底。识别不准也能改，下面有预览。
 */
@Composable
fun QuickEntrySheet(
    categories: List<Pair<String, String>>,
    accounts: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onConfirm: (QuickParsed) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf<String?>(null) }
    var heard by remember { mutableStateOf(false) }
    var aiParsed by remember { mutableStateOf<QuickParsed?>(null) }
    var aiBusy by remember { mutableStateOf(false) }
    val aiPrefs = remember { AiPrefs(context) }
    val aiScope = rememberCoroutineScope()
    val ruleParsed = remember(text) { QuickEntryParser.parse(text, categories, accounts) }
    val parsed = ruleParsed ?: aiParsed

    // ---- 语音：常驻听写面板（实时显示识别中的文字） ----
    var listening by remember { mutableStateOf(false) }
    var liveText by remember { mutableStateOf("") }
    val speech = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    val listener = remember {
        object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {
                listening = true
                liveText = ""
                hint = null
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                listening = false
            }

            override fun onError(error: Int) {
                listening = false
                hint = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "没听清，再说一次？"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没听到声音，点麦克风再来一次"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "没有麦克风权限"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别忙，稍等一秒"
                    else -> "语音识别出错（$error），也可以直接打字"
                }
            }

            override fun onResults(results: android.os.Bundle?) {
                listening = false
                val words = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!words.isNullOrBlank()) {
                    text = (if (text.isBlank()) "" else text + " ") + words
                    heard = true
                    hint = null
                } else {
                    hint = "没听清，再说一次？"
                }
            }

            override fun onPartialResults(partialResults: android.os.Bundle?) {
                val part = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!part.isNullOrBlank()) liveText = part
            }

            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        }
    }

    DisposableEffect(Unit) {
        runCatching { speech.setRecognitionListener(listener) }
        onDispose { runCatching { speech.destroy() } }
    }

    fun startVoice() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            hint = "这台手机没有语音识别服务，直接打字也一样"
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { speech.startListening(intent) }
            .onFailure { hint = "打不开语音识别：${it.message}" }
    }

    fun stopVoice() {
        runCatching { speech.stopListening() }
        listening = false
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoice() else hint = "没有麦克风权限，先打字吧"
    }

    AppSheet(
        onDismiss = onDismiss,
        footer = {
            AppSheetFooter {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(text = "取消")
                }
                Button(
                    onClick = { parsed?.let(onConfirm) },
                    enabled = parsed != null,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(text = "记下来")
                }
            }
        },
    ) {
        Text(
            text = "一句话记账",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "例如：午饭 32 微信 / 打车 25 支付宝 昨天 / 工资 12000",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(60); heard = false; aiParsed = null },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(text = "想怎么记就怎么写，或点麦克风说一句") },
            minLines = 2,
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
            trailingIcon = {
                IconButton(onClick = {
                    if (listening) {
                        stopVoice()
                    } else {
                        micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "语音输入",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
        if (listening || liveText.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            VoiceListeningPanel(
                listening = listening,
                liveText = liveText,
                onStop = { stopVoice() },
            )
        }
        hint?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (heard) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "识别到：「${text}」，看看下面的结果对不对",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        val categoryLabel = categories.firstOrNull { it.first == parsed?.categoryId }?.second
        val accountLabel = accounts.firstOrNull { it.first == parsed?.accountId }?.second
        if (parsed == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (text.isBlank()) {
                        "输入金额后就能记"
                    } else {
                        "本地没拆出来，可以让 AI 试试"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (text.isNotBlank() && aiPrefs.mode != AiPrefs.Mode.Off) {
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            val trio = aiPrefs.endpoint() ?: return@TextButton
                            aiBusy = true
                            aiScope.launch {
                                val r = AiClient.parse(
                                    text = text,
                                    template = trio,
                                    categories = categories,
                                    accounts = accounts,
                                )
                                aiBusy = false
                                if (r == null) {
                                    hint = "AI 也没拆出来，手动记一笔吧"
                                } else {
                                    aiParsed = r.parsed
                                    hint = "AI 解析结果，确认下再记"
                                }
                            }
                        },
                        enabled = !aiBusy,
                    ) {
                        Text(text = if (aiBusy) "AI 思考中…" else "AI 帮我拆")
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = (if (parsed.isIncome) "+" else "−") + "¥" + trimmed(parsed.amount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (parsed.isIncome) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(if (parsed.isIncome) "收入" else "支出")
                            append(" · ")
                            append(categoryLabel ?: "未分类")
                            append(" · ")
                            append(accountLabel ?: "默认账户")
                            if (parsed.dayOffset > 0) {
                                append(" · ")
                                append(if (parsed.dayOffset == 1) "昨天" else "${parsed.dayOffset} 天前")
                            }
                            if (parsed.note.isNotBlank()) {
                                append(" · ")
                                append(parsed.note)
                            }
                            if (aiParsed != null) append(" · AI")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

private fun trimmed(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(java.util.Locale.CHINA, "%.2f", v)
