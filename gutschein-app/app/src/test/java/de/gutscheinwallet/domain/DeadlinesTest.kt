package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.withComputedLimitation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DeadlinesTest {

    private val lead = listOf(90, 30, 7, 1)

    @Test
    fun `Verjährung endet am 31_12 des dritten Folgejahres`() {
        assertEquals(LocalDate.of(2029, 12, 31), statutoryLimitation(LocalDate.of(2026, 12, 12)))
        assertEquals(LocalDate.of(2029, 12, 31), statutoryLimitation(LocalDate.of(2026, 1, 1)))
        assertEquals(LocalDate.of(2027, 12, 31), statutoryLimitation(LocalDate.of(2024, 2, 29)))
    }

    @Test
    fun `automatische Verjährung nur mit Kaufdatum`() {
        val withDate = Voucher(issueDate = LocalDate.of(2025, 6, 1)).withComputedLimitation()
        assertEquals(LocalDate.of(2028, 12, 31), withDate.limitationDate)
        assertNull(Voucher(issueDate = null).withComputedLimitation().limitationDate)
        val manual = Voucher(issueDate = LocalDate.of(2025, 6, 1), limitationAuto = false, limitationDate = LocalDate.of(2030, 1, 1))
        assertEquals(LocalDate.of(2030, 1, 1), manual.withComputedLimitation().limitationDate)
    }

    @Test
    fun `relevante Frist ist die nächste noch offene`() {
        val today = LocalDate.of(2026, 12, 12)
        val v = Voucher(expiryDate = LocalDate.of(2026, 12, 1), limitationDate = LocalDate.of(2029, 12, 31))
        assertEquals(DeadlineKind.LIMITATION, v.relevantDeadline(today)?.kind)
        val both = Voucher(expiryDate = LocalDate.of(2027, 3, 1), limitationDate = LocalDate.of(2029, 12, 31))
        assertEquals(DeadlineKind.EXPIRY, both.relevantDeadline(today)?.kind)
        val expired = Voucher(expiryDate = LocalDate.of(2026, 11, 30))
        assertEquals(Urgency.EXPIRED, expired.urgency(today))
        assertEquals(Urgency.NONE, Voucher().urgency(today))
    }

    @Test
    fun `Erinnerungsstufen werden je Frist genau einmal gemeldet`() {
        val deadline = LocalDate.of(2027, 1, 31)
        val epoch = deadline.toEpochDay()
        // 100 Tage vorher: noch nichts
        assertNull(dueReminderLevel(deadline, deadline.minusDays(100), lead, null, null))
        // 80 Tage vorher: Stufe 90
        assertEquals(90, dueReminderLevel(deadline, deadline.minusDays(80), lead, null, null))
        // Stufe 90 schon gemeldet, 40 Tage vorher: nichts Neues
        assertNull(dueReminderLevel(deadline, deadline.minusDays(40), lead, epoch, 90))
        // 25 Tage vorher: Stufe 30
        assertEquals(30, dueReminderLevel(deadline, deadline.minusDays(25), lead, epoch, 90))
        // Gerät war aus, plötzlich nur noch 3 Tage: direkt Stufe 7
        assertEquals(7, dueReminderLevel(deadline, deadline.minusDays(3), lead, epoch, 30))
        // Fristtag
        assertEquals(0, dueReminderLevel(deadline, deadline, lead, epoch, 1))
        // abgelaufen, einmalig
        assertEquals(LEVEL_EXPIRED, dueReminderLevel(deadline, deadline.plusDays(2), lead, epoch, 0))
        assertNull(dueReminderLevel(deadline, deadline.plusDays(3), lead, epoch, LEVEL_EXPIRED))
    }

    @Test
    fun `geänderte Frist setzt die Erinnerungen zurück`() {
        val old = LocalDate.of(2027, 1, 31)
        val new = LocalDate.of(2027, 2, 28)
        assertEquals(30, dueReminderLevel(new, new.minusDays(20), lead, old.toEpochDay(), 1))
    }
}
