package de.gutscheinwallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VoucherTextParserTest {
    private val today = LocalDate.of(2026, 12, 13)

    @Test
    fun typicalPrintedVoucher() {
        val text = """
            Buchhandlung Müller
            GESCHENKGUTSCHEIN
            im Wert von 50,00 €
            Gutschein-Nr.: 4711-0815-2233
            PIN: 9381
            Ausgestellt am 02.12.2026
            Gültig bis 31.12.2029
            www.buch-mueller.de
        """.trimIndent()
        val hints = VoucherTextParser.parse(text, today)
        assertEquals(5000L, hints.amountCents)
        assertEquals("4711-0815-2233", hints.code)
        assertEquals("9381", hints.pin)
        assertEquals(LocalDate.of(2026, 12, 2), hints.issueDate)
        assertEquals(LocalDate.of(2029, 12, 31), hints.expiryDate)
        assertEquals("www.buch-mueller.de", hints.website)
        assertEquals("Buchhandlung Müller", hints.merchant)
    }

    @Test
    fun monthYearExpiryMeansEndOfMonth() {
        val hints = VoucherTextParser.parse("Wert: EUR 25\nGültig bis 06/2028\nCode ABCD 1234 EFGH", today)
        assertEquals(2500L, hints.amountCents)
        assertEquals(LocalDate.of(2028, 6, 30), hints.expiryDate)
        assertEquals("ABCD 1234 EFGH", hints.code)
    }

    @Test
    fun writtenMonthAndCodeOnNextLine() {
        val text = "Einlösbar bis März 2027\nGutscheincode\nXMAS-26-QX81Z\n100 € Guthaben"
        val hints = VoucherTextParser.parse(text, today)
        assertEquals(LocalDate.of(2027, 3, 31), hints.expiryDate)
        assertEquals("XMAS-26-QX81Z", hints.code)
        assertEquals(10000L, hints.amountCents)
    }

    @Test
    fun singleFutureDateWithoutKeywordIsExpiry() {
        val hints = VoucherTextParser.parse("Wellness für Zwei\n15.08.2027", today)
        assertEquals(LocalDate.of(2027, 8, 15), hints.expiryDate)
        assertNull(hints.code)
    }

    @Test
    fun ignoresNoiseAndImplausibleAmounts() {
        val hints = VoucherTextParser.parse("Alles Gute zum Geburtstag!\nVon Oma\nTel. 0221 12345", today)
        assertNull(hints.amountCents)
        assertNull(hints.expiryDate)
        assertNull(hints.code)
        assertTrue(hints.merchant == null || hints.merchant == "Von Oma")
    }

    @Test
    fun normalizeCodeIgnoresSeparatorsAndCase() {
        assertEquals("AB12CD", normalizeCode(" ab-12 cd "))
        assertEquals("", normalizeCode(null))
    }
}
