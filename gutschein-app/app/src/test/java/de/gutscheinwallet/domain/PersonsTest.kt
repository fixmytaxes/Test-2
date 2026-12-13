package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PersonsTest {
    @Test
    fun groupsCaseInsensitiveAcrossDirections() {
        val vouchers = listOf(
            Voucher(id = 1, person = "Anna", direction = VoucherDirection.RECEIVED, valueCents = 5000,
                issueDate = LocalDate.of(2026, 12, 1), occasion = "Geburtstag", category = "Bücher"),
            Voucher(id = 2, person = "anna ", direction = VoucherDirection.GIFTED, valueCents = 3000,
                issueDate = LocalDate.of(2025, 12, 24), occasion = "Weihnachten", category = "Kino"),
            Voucher(id = 3, person = "Anna", direction = VoucherDirection.GIFTED, valueCents = 2000,
                issueDate = LocalDate.of(2024, 12, 24), status = VoucherStatus.REDEEMED, category = "kino"),
            Voucher(id = 4, person = "Ben", direction = VoucherDirection.RECEIVED, status = VoucherStatus.REDEEMED,
                issueDate = LocalDate.of(2026, 11, 1)),
            Voucher(id = 5, person = "", direction = VoucherDirection.RECEIVED),
        )
        val summaries = personSummaries(vouchers)
        assertEquals(listOf("Anna", "Ben"), summaries.map { it.name })
        val anna = summaries.first()
        assertEquals(1, anna.received.size)
        assertEquals(2, anna.gifted.size)
        assertEquals(1, anna.activeGifted.size)
        assertEquals(5000L, anna.receivedCents)
        assertEquals(5000L, anna.giftedCents)
        assertEquals(listOf("Geburtstag", "Weihnachten"), anna.occasions)
        assertEquals(listOf("Kino"), anna.giftedCategories)
        assertEquals(LocalDate.of(2026, 12, 1), anna.lastDate)
    }
}
