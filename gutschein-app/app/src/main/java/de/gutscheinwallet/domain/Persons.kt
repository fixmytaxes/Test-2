package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Alles, was mit einer Person zu tun hat: von ihr erhalten und an sie verschenkt. */
data class PersonSummary(
    val key: String,
    val name: String,
    /** Von dieser Person erhalten. */
    val received: List<Voucher>,
    /** An diese Person verschenkt. */
    val gifted: List<Voucher>,
) {
    val all: List<Voucher> get() = received + gifted
    val activeReceived: List<Voucher> get() = received.filter { it.isActive }
    val activeGifted: List<Voucher> get() = gifted.filter { it.isActive }

    /** Nennwert aller erhaltenen bzw. verschenkten Gutscheine (Historie). */
    val receivedCents: Long get() = received.sumOf { it.valueCents ?: 0L }
    val giftedCents: Long get() = gifted.sumOf { it.valueCents ?: 0L }

    /** Offenes Guthaben von dieser Person. */
    val openReceivedCents: Long get() = activeReceived.sumOf { it.currentCents ?: 0L }

    val occasions: List<String>
        get() = all.map { it.occasion.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.GERMAN) }

    /** Bereits verschenkte Kategorien – hilft, nicht zweimal dasselbe zu schenken. */
    val giftedCategories: List<String>
        get() = gifted.map { it.category.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.GERMAN) }

    /** Letzter Kontakt (Kauf-/Ausstellungsdatum, sonst Erfassungsdatum). */
    val lastDate: LocalDate? get() = all.maxOfOrNull { it.eventDate }
}

/** Datum, an dem der Gutschein geschenkt wurde (Kaufdatum, sonst Erfassung). */
val Voucher.eventDate: LocalDate
    get() = issueDate ?: Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDate()

fun personKey(name: String): String = name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.GERMAN)

/**
 * Gruppiert alle Gutscheine nach Person (Groß-/Kleinschreibung und Leerzeichen egal).
 * Sortiert: Personen mit offenen Gutscheinen zuerst, dann nach letztem Kontakt.
 */
fun personSummaries(vouchers: List<Voucher>): List<PersonSummary> =
    vouchers.filter { it.person.isNotBlank() }
        .groupBy { personKey(it.person) }
        .map { (key, list) ->
            val name = list.groupingBy { it.person.trim() }.eachCount().maxByOrNull { it.value }!!.key
            val sorted = list.sortedByDescending { it.eventDate }
            PersonSummary(
                key = key,
                name = name,
                received = sorted.filter { it.direction == VoucherDirection.RECEIVED },
                gifted = sorted.filter { it.direction == VoucherDirection.GIFTED },
            )
        }
        .sortedWith(
            compareByDescending<PersonSummary> { it.activeReceived.size + it.activeGifted.size > 0 }
                .thenByDescending { it.lastDate }
                .thenBy { it.name.lowercase(Locale.GERMAN) },
        )
