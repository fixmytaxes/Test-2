package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DuplicatesTest {
    private val existing = listOf(
        Voucher(id = 1, issuer = "Thalia", code = "4711-0815", valueCents = 5000),
        Voucher(id = 2, issuer = "Amazon", barcodeValue = "https://example.com/v/ABC123"),
        Voucher(id = 3, issuer = "Therme", valueCents = 12000, expiryDate = LocalDate.of(2027, 6, 30)),
        Voucher(id = 4, issuer = "Kino", code = "77", status = VoucherStatus.REDEEMED),
    )

    @Test
    fun sameCodeWithDifferentFormattingIsDuplicate() {
        val match = findDuplicate(Voucher(issuer = "Thalia Köln", code = "4711 0815"), existing)
        assertEquals(1L, match?.existing?.id)
        assertEquals(DuplicateReason.CODE, match?.reason)
    }

    @Test
    fun sameBarcodeIsDuplicate() {
        val match = findDuplicate(Voucher(barcodeValue = "https://example.com/v/abc123"), existing)
        assertEquals(2L, match?.existing?.id)
        assertEquals(DuplicateReason.BARCODE, match?.reason)
    }

    @Test
    fun sameDetailsWithoutCodeIsDuplicate() {
        val match = findDuplicate(Voucher(issuer = " therme ", valueCents = 12000, expiryDate = LocalDate.of(2027, 6, 30)), existing)
        assertEquals(DuplicateReason.SAME_DETAILS, match?.reason)
    }

    @Test
    fun editingItselfAndShortCodesAreNoDuplicates() {
        assertNull(findDuplicate(existing[0].copy(notes = "geändert"), existing))
        assertNull(findDuplicate(Voucher(issuer = "Kino", code = "77"), existing))
        assertNull(findDuplicate(Voucher(issuer = "Therme", valueCents = 5000, expiryDate = LocalDate.of(2027, 6, 30)), existing))
    }
}
