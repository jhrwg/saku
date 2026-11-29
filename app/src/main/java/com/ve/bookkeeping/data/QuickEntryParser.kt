package com.ve.bookkeeping.data

/**
 * 一句话记账解析：把「午饭 32 微信 昨天」这类文本拆成金额 / 分类 / 账户 / 日期 / 备注。
 *
 * 纯本地规则，不联网、不需要权限。识别不准时用户仍可手动改。
 */
data class QuickParsed(
    val amount: Double,
    val categoryId: String?,
    val accountId: String?,
    val note: String,
    val dayOffset: Int,
    val isIncome: Boolean,
)

object QuickEntryParser {

    /** 分类口头叫法 → 关键词 */
    private val CATEGORY_HINTS = mapOf(
        "餐饮" to listOf("饭", "餐", "早点", "午饭", "晚饭", "早餐", "夜宵", "外卖", "吃", "奶茶", "咖啡"),
        "交通" to listOf("打车", "地铁", "公交", "滴滴", "高铁", "火车", "机票", "加油", "停车", "单车"),
        "购物" to listOf("买", "购物", "超市", "淘宝", "京东", "拼多多"),
        "居住" to listOf("房租", "水电", "物业", "宽带", "燃气"),
        "医疗" to listOf("医院", "看病", "药", "体检"),
        "教育" to listOf("学费", "书", "课程", "培训"),
        "娱乐" to listOf("电影", "游戏", "KTV", "唱歌", "演出", "门票"),
        "通讯" to listOf("话费", "流量", "宽带"),
        "工资" to listOf("工资", "薪水", "奖金", "报销", "红包"),
    )

    private val INCOME_HINTS = listOf("收入", "收到", "进账", "工资", "奖金", "报销", "退款", "红包", "利息")

    private val ACCOUNT_HINTS = mapOf(
        "支付宝" to listOf("支付宝", "余额宝"),
        "微信" to listOf("微信", "零钱"),
        "现金" to listOf("现金"),
        "信用卡" to listOf("信用卡", "花呗", "白条"),
    )

    private val AMOUNT_REGEX = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:元|块|人民币|rmb|¥|￥)?""", RegexOption.IGNORE_CASE)

    fun parse(
        text: String,
        categories: List<Pair<String, String>>,   // id to label
        accounts: List<Pair<String, String>>,     // id to name
    ): QuickParsed? {
        val raw = text.trim()
        if (raw.isEmpty()) return null

        // 日期
        var dayOffset = 0
        var rest = raw
        val dateWords = listOf("大前天" to 3, "前天" to 2, "昨天" to 1, "今天" to 0)
        dateWords.firstOrNull { rest.contains(it.first) }?.let {
            dayOffset = it.second
            rest = rest.replace(it.first, " ")
        }

        // 金额：先把日期/时间/订单号这类"假数字"剔掉，再按可信度打分
        var cleaned = rest
        cleaned = cleaned.replace(Regex("""\d{4}-\d{1,2}-\d{1,2}"""), " ")   // 2026-11-28
        cleaned = cleaned.replace(Regex("""\d{1,2}:\d{2}(:\d{2})?"""), " ")   // 12:31
        cleaned = cleaned.replace(Regex("""\d{8,}"""), " ")                    // 长订单号
        cleaned = cleaned.replace(Regex("""\d{4}年"""), " ")
        cleaned = cleaned.replace(Regex("""\d{1,2}月\d{1,2}[日号]"""), " ")

        data class Cand(val value: Double, val score: Int)

        val candidates = mutableListOf<Cand>()
        Regex("""(?<![\d.])(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)(?![\d])""")
            .findAll(cleaned)
            .forEach { m ->
                val raw = m.value.replace(",", "")
                val value = raw.toDoubleOrNull() ?: return@forEach
                if (value <= 0.0 || value > 1_000_000) return@forEach
                val intLen = raw.substringBefore(".").length
                if (intLen > 7) return@forEach
                val start = (m.range.first - 1).coerceAtLeast(0)
                val before = if (start < m.range.first) cleaned[start].toString() else ""
                val after = cleaned.getOrNull(m.range.last + 1)?.toString() ?: ""
                val tail = cleaned.substring((m.range.last + 1).coerceAtMost(cleaned.length))
                    .take(3)
                var score = 0
                if (before in listOf("¥", "￥", "-", "−", "+")) score += 4
                if (tail.contains("元") || tail.contains("块")) score += 4
                if (raw.contains(".")) score += 2
                if (intLen <= 5) score += 1
                if (before.isNotEmpty() && before[0].isDigit()) score -= 2
                candidates += Cand(value, score)
            }
        if (candidates.isEmpty()) return null
        val best = candidates.maxWithOrNull(
            compareBy<Cand> { it.score }.thenBy { it.value },
        )!!
        val amount = best.value
        if (amount <= 0.0) return null

        // 备注：去掉日期与金额后的剩余文字
        var note = cleaned.replace(Regex("""[\d,]+(?:\.\d{1,2})?"""), " ").trim()

        // 分类：先按分类名精确匹配，再按关键词
        var categoryId: String? = null
        categories.firstOrNull { rest.contains(it.second) }?.let {
            categoryId = it.first
            note = note.replace(it.second, " ").trim()
        }
        if (categoryId == null) {
            outer@ for ((label, hints) in CATEGORY_HINTS) {
                val cat = categories.firstOrNull { it.second.contains(label.take(2)) } ?: continue
                if (hints.any { rest.contains(it) }) {
                    categoryId = cat.first
                    break@outer
                }
            }
        }

        // 账户
        var accountId: String? = null
        accounts.firstOrNull { rest.contains(it.second) }?.let {
            accountId = it.first
            note = note.replace(it.second, " ").trim()
        }
        if (accountId == null) {
            outer2@ for ((keyword, aliases) in ACCOUNT_HINTS) {
                val acc = accounts.firstOrNull { it.second.contains(keyword) } ?: continue
                if (aliases.any { rest.contains(it) }) {
                    accountId = acc.first
                    break@outer2
                }
            }
        }

        val isIncome = INCOME_HINTS.any { rest.contains(it) } ||
            categories.firstOrNull { it.first == categoryId }?.second?.contains("工资") == true

        note = note.replace(Regex("""\s+"""), " ").trim().take(30)
        return QuickParsed(
            amount = amount,
            categoryId = categoryId,
            accountId = accountId,
            note = note,
            dayOffset = dayOffset,
            isIncome = isIncome,
        )
    }
}

/** 简单表达式求值：支持 + − × ÷ 与括号，非法时返回 null。 */
object SimpleCalc {

    fun eval(expr: String): Double? {
        val cleaned = expr.replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (cleaned.any { it !in "0123456789.+-*/()" }) return null
        return runCatching { Parser(cleaned).parse() }.getOrNull()?.takeIf { it.isFinite() }
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Double {
            val v = expr()
            if (i != s.length) throw IllegalStateException("多余字符")
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val r = factor()
                v = if (op == '*') v * r else if (r == 0.0) throw IllegalStateException("除零") else v / r
            }
            return v
        }

        private fun factor(): Double {
            if (i < s.length && s[i] == '-') {
                i++
                return -factor()
            }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i < s.length && s[i] == ')') i++ else throw IllegalStateException("括号")
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (start == i) throw IllegalStateException("缺数字")
            return s.substring(start, i).toDouble()
        }
    }
}
