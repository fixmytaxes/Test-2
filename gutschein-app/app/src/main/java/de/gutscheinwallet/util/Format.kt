package de.gutscheinwallet.util

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

val GERMAN: Locale = Locale.GERMANY

private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy", GERMAN)

fun LocalDate.formatDe(): String = format(dateFormat)

fun LocalDate.monthNameDe(): String = month.getDisplayName(TextStyle.FULL_STANDALONE, GERMAN)

fun formatEuro(cents: Long): String =
    NumberFormat.getCurrencyInstance(GERMAN).format(cents / 100.0)

/** „12,50“, „12.50“, „12 €“ → 1250 Cent. Leere oder ungültige Eingabe → null. */
fun parseEuroToCents(input: String): Long? {
    val cleaned = input.replace("€", "").replace(" ", "").trim()
    if (cleaned.isEmpty()) return null
    // deutsches Format: Punkt als Tausendertrenner, Komma als Dezimaltrenner
    val normalized = if (cleaned.contains(',')) cleaned.replace(".", "").replace(',', '.') else cleaned
    val value = normalized.toBigDecimalOrNull() ?: return null
    if (value.signum() < 0) return null
    return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
}

/** 1250 → „12,50“ (für Eingabefelder). */
fun centsToInput(cents: Long?): String {
    if (cents == null) return ""
    val euros = cents / 100
    val rest = abs(cents % 100)
    return if (rest == 0L) "$euros" else "$euros," + rest.toString().padStart(2, '0')
}

/** Menschlich lesbarer Abstand zu einer Frist. */
fun relativeDays(days: Long): String = when {
    days < -1 -> "seit ${-days} Tagen abgelaufen"
    days == -1L -> "seit gestern abgelaufen"
    days == 0L -> "läuft heute ab"
    days == 1L -> "läuft morgen ab"
    days < 60 -> "noch $days Tage"
    days < 730 -> "noch ${days / 30} Monate"
    else -> "noch ${days / 365} Jahre"
}
