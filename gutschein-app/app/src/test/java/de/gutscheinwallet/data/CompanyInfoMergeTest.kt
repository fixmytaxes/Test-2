package de.gutscheinwallet.data

import de.gutscheinwallet.info.CompanyInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanyInfoMergeTest {
    private val info = CompanyInfo(
        website = "https://www.thalia.de",
        phone = "+49 221 123456",
        openingHours = "Mo–Sa 09:30–20:00",
        description = "Buchhandelskette.",
        source = "OpenStreetMap, Wikipedia",
        sourceUrl = "https://de.wikipedia.org/wiki/Thalia",
    )

    @Test
    fun fillsOnlyEmptyFields() {
        val v = Voucher(issuer = "Thalia", website = "https://meine-filiale.de").withCompanyInfo(info)
        assertEquals("https://meine-filiale.de", v.website)
        assertEquals("+49 221 123456", v.phone)
        assertEquals("Buchhandelskette.", v.companyInfo)
        assertEquals("OpenStreetMap, Wikipedia", v.infoSource)
        assertTrue(v.infoLookedUp)
    }

    @Test
    fun fillsCategoryOnlyWhenEmpty() {
        val withCategory = info.copy(category = "Bücher")
        assertEquals("Bücher", Voucher(issuer = "Thalia").withCompanyInfo(withCategory).category)
        assertEquals("Geschenke", Voucher(issuer = "Thalia", category = "Geschenke").withCompanyInfo(withCategory).category)
    }

    @Test
    fun keepsOwnDescriptionAndSource() {
        val v = Voucher(issuer = "Thalia", companyInfo = "Eigene Notiz", infoSource = "manuell").withCompanyInfo(info)
        assertEquals("Eigene Notiz", v.companyInfo)
        assertEquals("manuell", v.infoSource)
    }

    @Test
    fun lookupNeededOnlyForMerchantsWithGaps() {
        assertTrue(Voucher(issuer = "Thalia").needsInfoLookup)
        assertFalse(Voucher(issuer = "").needsInfoLookup)
        assertFalse(Voucher(issuer = "Oma", type = VoucherType.PERSONAL).needsInfoLookup)
        assertFalse(Voucher(issuer = "Thalia", infoLookedUp = true).needsInfoLookup)
        assertFalse(Voucher(issuer = "Thalia", website = "x.de", companyInfo = "y", category = "Bücher").needsInfoLookup)
        assertTrue(Voucher(issuer = "Thalia", website = "x.de", companyInfo = "y").needsInfoLookup)
    }
}
