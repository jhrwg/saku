package com.ve.bookkeeping.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * 把一句话交给模型，让它输出结构化 JSON，再转成 [QuickParsed]。
 *
 * 兼容任何 OpenAI 风格的 `/chat/completions`，所以「内置免费通道」和「用户自己的服务商」共用一套代码。
 */
object AiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private const val PROMPT = """你是记账助手。把用户的一句话解析成 JSON，只输出 JSON，不要解释。
字段：
- amount: 数字（必填）
- type: "expense" 或 "income"
- category_id: 从给定分类里选一个 id，选不到就给 null
- account_id: 从给定账户里选一个 id，选不到就给 null
- note: 简短备注（中文，最多 12 字）
- day_offset: 0=今天，1=昨天，2=前天，其他按实际天数

示例输入：午饭 32 微信
示例输出：{"amount":32,"type":"expense","category_id":"餐饮","account_id":"微信","note":"午饭","day_offset":0}"""

    data class Result(val parsed: QuickParsed, val raw: String)

    suspend fun parse(
        text: String,
        template: AiPrefs.Trio,
        categories: List<Pair<String, String>>,
        accounts: List<Pair<String, String>>,
    ): Result? = withContext(Dispatchers.IO) {
        runCatching {
            val userPrompt = buildString {
                append("分类（id:名称）：")
                append(categories.take(40).joinToString("，") { "${it.first}:${it.second}" })
                append("\n账户（id:名称）：")
                append(accounts.take(20).joinToString("，") { "${it.first}:${it.second}" })
                append("\n输入：")
                append(text)
            }
            val body = JSONObject().apply {
                put("model", template.model)
                put("temperature", 0)
                put("max_tokens", 300)
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().put("role", "system").put("content", PROMPT))
                        put(JSONObject().put("role", "user").put("content", userPrompt))
                    },
                )
            }.toString()

            val url = template.baseUrl.trimEnd('/') + "/chat/completions"
            val req = Request.Builder()
                .url(url)
                .post(body.toRequestBody("application/json".toMediaType()))
                .apply {
                    if (template.apiKey.isNotBlank()) {
                        header("Authorization", "Bearer " + template.apiKey)
                    }
                }
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val payload = resp.body?.string() ?: return@withContext null
                val content = JSONObject(payload)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content", "")
                val json = extractJson(content) ?: return@withContext null
                val obj = runCatching { JSONObject(json) }.getOrNull() ?: return@withContext null
                val amount = obj.optDouble("amount", 0.0)
                if (amount <= 0.0) return@withContext null
                Result(
                    parsed = QuickParsed(
                        amount = amount,
                        categoryId = matchId(obj.optString("category_id", ""), categories),
                        accountId = matchId(obj.optString("account_id", ""), accounts),
                        note = obj.optString("note", "").take(30),
                        dayOffset = obj.optInt("day_offset", 0).coerceIn(0, 30),
                        isIncome = obj.optString("type", "expense") == "income",
                    ),
                    raw = content.take(200),
                )
            }
        }.getOrNull()
    }

    /** 模型有时会包 ```json 代码块，或者前后带解释文字。 */
    private fun extractJson(content: String): String? {
        val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(content)
        val body = fenced?.groupValues?.get(1)?.trim() ?: content.trim()
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return body.substring(start, end + 1)
    }

    /** 模型返回的可能是 id、也可能是名字，这里都兜一下。 */
    private fun matchId(value: String, options: List<Pair<String, String>>): String? {
        if (value.isBlank() || value == "null") return null
        options.firstOrNull { it.first == value }?.let { return it.first }
        options.firstOrNull { it.second == value }?.let { return it.first }
        options.firstOrNull { it.second.contains(value) }?.let { return it.first }
        options.firstOrNull { value.contains(it.second) }?.let { return it.first }
        return null
    }
}
