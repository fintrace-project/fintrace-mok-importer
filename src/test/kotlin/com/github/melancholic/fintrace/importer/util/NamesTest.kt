package com.github.melancholic.fintrace.importer.util

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NamesTest {

    @Test
    fun `a name inside Core's rules is unchanged`() {
        listOf("Coffee & Tea (home)", "Мои деньги №2", "Dr. Smith", "A/C", "50% off", "Holiday 🏖️ fund")
            .forEach { assertEquals(it, sanitizeName(it)) }
    }

    @Test
    fun `refused characters become single spaces`() {
        assertEquals("Cash box", sanitizeName("Cash\u00A0box"))
        assertEquals("Cash box", sanitizeName("Cash\tbox"))
        assertEquals("Cash box", sanitizeName("Cash \u2028\n box"))
        assertEquals("Cash box", sanitizeName("Cash\u202Ebox"))
        assertEquals("Cash box", sanitizeName("Cash\u200Cbox"))
    }

    @Test
    fun `a leading space, mark or refused character is dropped`() {
        assertEquals("Savings", sanitizeName("\u0301Savings"))
        assertEquals("Savings", sanitizeName("\u00A0\u200B \u0301 Savings"))
        assertEquals("- (Savings", sanitizeName("- (Savings"))
    }

    @Test
    fun `a long name is cut to 60 code points without splitting a pair`() {
        assertEquals("a".repeat(59) + "💳", sanitizeName("a".repeat(59) + "💳b"))
        assertEquals("💳".repeat(60), sanitizeName("💳".repeat(61)))
    }

    @Test
    fun `a cut never leaves a trailing space`() {
        assertEquals("a".repeat(59), sanitizeName("a".repeat(59) + " b"))
    }

    @Test
    fun `nothing usable left is null`() {
        assertNull(sanitizeName(""))
        assertNull(sanitizeName(" \t\u00A0\u200B"))
        assertNull(sanitizeName("\u0301\u0308"))
    }

    @Test
    fun `the result always matches Core's pattern`() {
        val inputs = listOf(
            "Wallet",
            "Кошелёк / наличные",
            "Cafe\u0301 №1",
            "\u0301\u20DD leading marks",
            "💳 card 🇳🇱",
            "👨\u200D👩\u200D👧 family",
            "a\u00A0b\u2007c\u202Fd\u3000e",
            "tab\there\r\nnewline\u0000nul",
            "\u202Eoverride\u202C \u2066isolate\u2069",
            "private \uE000 unassigned \u0378 lone \uD800 surrogate",
            "trailing   ",
            "💳".repeat(70),
            "word ".repeat(30),
        )
        inputs.forEach {
            val name = sanitizeName(it)!!
            assertTrue(CORE_PATTERN.matches(name), "from $it: $name")
            assertTrue(name.codePointCount(0, name.length) <= 60, "from $it: $name")
        }
    }

    private companion object {
        val CORE_PATTERN = Regex("[^\\p{C}\\p{Z}\\p{M}](?:[^\\p{C}\\p{Z}]| )*")
    }
}
