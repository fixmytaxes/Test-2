package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import java.util.Locale

/** Warum zwei Gutscheine vermutlich derselbe sind. */
enum class DuplicateReason(val label: String) {
    BARCODE("gleicher QR-/Strichcode"),
    CODE("gleiche Gutscheinnummer"),
    SAME_DETAILS("gleicher Händler, Wert und Ablaufdatum"),
}

data class DuplicateMatch(val existing: Voucher, val reason: DuplicateReason)

/**
 * Sucht unter [all] einen Gutschein, der [candidate] sehr wahrscheinlich entspricht.
 * Codes zählen nur ab 4 Zeichen (kurze Nummern wie „1“ wären Zufallstreffer).
 */
fun findDuplicate(candidate: Voucher, all: List<Voucher>): DuplicateMatch? {
    val others = all.filter { it.id != candidate.id }
    val barcode = normalizeCode(candidate.barcodeValue)
    if (barcode.length >= 4) {
        others.firstOrNull { normalizeCode(it.barcodeValue) == barcode }
            ?.let { return DuplicateMatch(it, DuplicateReason.BARCODE) }
    }
    val code = normalizeCode(candidate.code)
    if (code.length >= 4) {
        others.firstOrNull { normalizeCode(it.code) == code || normalizeCode(it.barcodeValue) == code }
            ?.let { return DuplicateMatch(it, DuplicateReason.CODE) }
    }
    if (barcode.length >= 4) {
        others.firstOrNull { normalizeCode(it.code) == barcode }
            ?.let { return DuplicateMatch(it, DuplicateReason.CODE) }
    }
    // Ohne Code: gleicher Händler + gleicher Wert + gleiches Ablaufdatum, beide ohne eigene Nummer
    val issuer = candidate.issuer.trim().lowercase(Locale.GERMAN)
    if (issuer.isNotEmpty() && candidate.valueCents != null && candidate.expiryDate != null && code.isEmpty() && barcode.isEmpty()) {
        others.firstOrNull {
            it.isActive && it.issuer.trim().lowercase(Locale.GERMAN) == issuer &&
                it.valueCents == candidate.valueCents && it.expiryDate == candidate.expiryDate &&
                it.direction == candidate.direction && normalizeCode(it.code).isEmpty() && normalizeCode(it.barcodeValue).isEmpty()
        }?.let { return DuplicateMatch(it, DuplicateReason.SAME_DETAILS) }
    }
    return null
}
