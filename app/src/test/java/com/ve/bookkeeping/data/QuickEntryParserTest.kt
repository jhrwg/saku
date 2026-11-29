package com.ve.bookkeeping.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickEntryParserTest {

    private val categories = listOf(
        "c1" to "餐饮",
        "c2" to "交通",
        "c3" to "购物",
        "c4" to "工资",
    )
    private val accounts = listOf(
        "a1" to "微信零钱",
        "a2" to "支付宝",
        "a3" to "现金",
    )

    private fun parse(text: String) = QuickEntryParser.parse(text, categories, accounts)

    @Test
    fun shortSentenceWithAccount() {
        val p = parse("午饭 32 微信")!!
        assertEquals(32.0, p.amount, 0.001)
        assertEquals("c1", p.categoryId)
        assertEquals("a1", p.accountId)
        assertTrue(!p.isIncome)
        assertEquals(0, p.dayOffset)
    }

    @Test
    fun salaryIsIncome() {
        val p = parse("工资 12000")!!
        assertEquals(12000.0, p.amount, 0.001)
        assertTrue(p.isIncome)
    }

    @Test
    fun yesterdayOffset() {
        val p = parse("打车 25 支付宝 昨天")!!
        assertEquals(25.0, p.amount, 0.001)
        assertEquals(1, p.dayOffset)
        assertEquals("a2", p.accountId)
        assertEquals("c2", p.categoryId)
    }

    @Test
    fun prefersAmountWithUnit() {
        val p = parse("超市 2 件 128.5 元 现金")!!
        assertEquals(128.5, p.amount, 0.001)
        assertEquals("a3", p.accountId)
    }

    @Test
    fun nullWhenNoAmount() {
        assertNull(parse("今天心情不错"))
    }

    @Test
    fun billScreenshotTextIgnoresOrderNumber() {
        val text = "商户名称 沙县小吃（人民路店） 付款金额 -32.00 付款方式 微信零钱 " +
            "交易时间 2026-11-28 12:31 订单号 2026112822001234567890"
        val p = parse(text)!!
        assertEquals(32.0, p.amount, 0.001)
        assertEquals("a1", p.accountId)
    }

    @Test
    fun calculatorExpressions() {
        assertEquals(28.5, SimpleCalc.eval("12.5+8×2")!!, 0.001)
        assertEquals(6.0, SimpleCalc.eval("10-4")!!, 0.001)
        assertEquals(2.0, SimpleCalc.eval("(1+3)/2")!!, 0.001)
    }

    @Test
    fun invalidExpressionsReturnNull() {
        assertNull(SimpleCalc.eval("1/0"))
        assertNull(SimpleCalc.eval("12++"))
        assertNull(SimpleCalc.eval("abc"))
    }
}
