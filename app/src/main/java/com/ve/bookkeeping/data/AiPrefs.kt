package com.ve.bookkeeping.data

import android.content.Context

/**
 * AI 解析配置。
 *
 * 三种模式：
 * - [Mode.Builtin] 内置免费通道（OpenAI 兼容的公共网关，无需 key，质量一般）
 * - [Mode.Custom]  用户自己的服务商（DeepSeek / 智谱 / Kimi / OneAPI / Ollama…）
 * - [Mode.Off]     关闭，只用本地规则
 */
class AiPrefs(context: Context) {

    enum class Mode { Builtin, Custom, Off }

    private val prefs = context.getSharedPreferences("ai_prefs", Context.MODE_PRIVATE)

    var mode: Mode
        get() = runCatching { Mode.valueOf(prefs.getString("mode", Mode.Builtin.name)!!) }
            .getOrDefault(Mode.Builtin)
        set(value) = prefs.edit().putString("mode", value.name).apply()

    var baseUrl: String
        get() = prefs.getString("base_url", "") ?: ""
        set(value) = prefs.edit().putString("base_url", value.trim()).apply()

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var model: String
        get() = prefs.getString("model", "") ?: ""
        set(value) = prefs.edit().putString("model", value.trim()).apply()

    /** 真正发起请求时用哪套参数。 */
    fun endpoint(): Trio? = when (mode) {
        Mode.Off -> null
        Mode.Builtin -> Trio(BUILTIN_URL, "", BUILTIN_MODEL)
        Mode.Custom -> {
            val url = baseUrl.ifBlank { "" }
            if (url.isBlank()) null else Trio(url, apiKey, model.ifBlank { "gpt-4o-mini" })
        }
    }

    data class Trio(val baseUrl: String, val apiKey: String, val model: String)

    companion object {
        /** 免费公共网关（OpenAI 兼容），不需要 key；质量一般，合适做兜底。 */
        const val BUILTIN_URL = "https://text.pollinations.ai/openai"
        const val BUILTIN_MODEL = "openai"

        /** 常见服务商预设，方便用户一键填。 */
        val PRESETS = listOf(
            "DeepSeek" to "https://api.deepseek.com/v1",
            "智谱 GLM" to "https://open.bigmodel.cn/api/paas/v4",
            "Kimi" to "https://api.moonshot.cn/v1",
            "硅基流动" to "https://api.siliconflow.cn/v1",
            "OpenAI" to "https://api.openai.com/v1",
        )
    }
}
