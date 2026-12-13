package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.ui.components.categoryOptions
import de.gutscheinwallet.ui.components.withCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoriesTest {

    @Test
    fun sameCategoryAlwaysSamePictogram() {
        assertEquals(Category.BOOKS, Category.of("Bücher"))
        assertEquals(Category.BOOKS, Category.of("bücher "))
        assertEquals(Category.BOOKS, Category.of("Buchhandlung"))
        assertEquals(Category.BOOKS, Category.of("Kinderbücher"))
        assertEquals(Category.WELLNESS, Category.of("Wellness"))
        assertEquals(Category.WELLNESS, Category.of("Therme"))
        assertEquals(Category.WELLNESS, Category.of("Day Spa"))
        assertEquals(Category.RESTAURANT, Category.of("Restaurant"))
        assertEquals(Category.RESTAURANT, Category.of("Pizzeria"))
        assertEquals(Category.CINEMA, Category.of("Kino"))
        assertEquals(Category.HAIR, Category.of("Barbershop"))
        assertEquals(Category.BAR, Category.of("Bar"))
        assertEquals(Category.CONCERT, Category.of("Konzert"))
        assertEquals(Category.FURNITURE, Category.of("Möbel"))
        assertEquals(Category.SHOPPING, Category.of("Onlineshop"))
        assertEquals(Category.WINE, Category.of("Wein & Getränke"))
        assertEquals(Category.OTHER, Category.of("Spaß")) // kein „spa“
        assertEquals(Category.OTHER, Category.of("Irgendwas"))
        assertNull(Category.of("  "))
    }

    @Test
    fun fallbackByVoucherType() {
        assertEquals(Category.GIFT, Category.forVoucher(Voucher(type = VoucherType.VALUE)))
        assertEquals(Category.EXPERIENCE, Category.forVoucher(Voucher(type = VoucherType.SERVICE)))
        assertEquals(Category.PERSONAL, Category.forVoucher(Voucher(type = VoucherType.PERSONAL)))
        assertEquals(Category.CINEMA, Category.forVoucher(Voucher(type = VoucherType.PERSONAL, category = "Kino")))
    }

    @Test
    fun categoryFromMerchant() {
        assertEquals("Bücher", Category.fromOsm("shop", "books"))
        assertEquals("Restaurant", Category.fromOsm("amenity", "restaurant"))
        assertEquals("Wellness", Category.fromOsm("leisure", "sauna"))
        assertEquals("Hotel", Category.fromOsm("tourism", "hotel"))
        assertEquals("Shopping", Category.fromOsm("shop", "something_new"))
        assertEquals("", Category.fromOsm("highway", "residential"))
        assertEquals("", Category.fromOsm("leisure", "park"))
        assertEquals("Kino", Category.fromGoogleTypes(listOf("movie_theater", "point_of_interest", "establishment")))
        assertEquals("Café", Category.fromGoogleTypes(listOf("cafe", "food", "store")))
        assertEquals("", Category.fromGoogleTypes(listOf("route")))
        // jede vorgeschlagene/abgeleitete Kategorie führt wieder zu sich selbst
        Category.entries.forEach { assertEquals(it, Category.of(it.label)) }
    }

    @Test
    fun filterOptionsGroupSpellings() {
        val vouchers = listOf(
            Voucher(id = 1, category = "Wellness"),
            Voucher(id = 2, category = "wellness "),
            Voucher(id = 3, category = "Bücher"),
            Voucher(id = 4, category = ""),
        )
        val options = categoryOptions(vouchers)
        assertEquals(listOf("wellness", "bücher", ""), options.map { it.key })
        assertEquals("Wellness", options.first().label)
        assertEquals(2, options.first().count)
        assertEquals(Category.WELLNESS, options.first().category)
        assertEquals("Ohne Kategorie", options.last().label)
        assertEquals(listOf(1L, 2L), vouchers.withCategory("wellness").map { it.id })
        assertEquals(listOf(4L), vouchers.withCategory("").map { it.id })
        assertEquals(4, vouchers.withCategory(null).size)
    }
}
