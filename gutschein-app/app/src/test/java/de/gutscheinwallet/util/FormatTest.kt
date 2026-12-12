package de.gutscheinwallet.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test
    fun `Beträge in deutscher Schreibweise`() {
        assertEquals(2500L, parseEuroToCents("25"))
        assertEquals(2550L, parseEuroToCents("25,50"))
        assertEquals(2550L, parseEuroToCents("25.50"))
        assertEquals(123450L, parseEuroToCents("1.234,50 €"))
        assertNull(parseEuroToCents(""))
        assertNull(parseEuroToCents("abc"))
        assertNull(parseEuroToCents("-5"))
    }

    @Test
    fun `Eingabetext aus Cent`() {
        assertEquals("25", centsToInput(2500))
        assertEquals("25,05", centsToInput(2505))
        assertEquals("", centsToInput(null))
    }

    @Test
    fun `relative Tage`() {
        assertEquals("läuft heute ab", relativeDays(0))
        assertEquals("läuft morgen ab", relativeDays(1))
        assertEquals("noch 12 Tage", relativeDays(12))
        assertEquals("seit 3 Tagen abgelaufen", relativeDays(-3))
    }
}
