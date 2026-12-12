package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Regelmäßige Verjährung nach §§ 195, 199 Abs. 1 BGB: drei Jahre, beginnend mit dem Schluss des
 * Jahres, in dem der Anspruch entstanden ist (in der Regel der Kauf des Gutscheins).
 * Ein Gutschein vom 12.12.2026 verjährt also mit Ablauf des 31.12.2029.
 */
fun statutoryLimitation(issueDate: LocalDate): LocalDate =
    LocalDate.of(issueDate.year + 3, 12, 31)

enum class DeadlineKind(val label: String) {
    EXPIRY("Gültig bis"),
    LIMITATION("Verjährung"),
}

data class Deadline(val date: LocalDate, val kind: DeadlineKind)

/** Alle eingetragenen Fristen eines Gutscheins, chronologisch. */
fun Voucher.deadlines(): List<Deadline> = buildList {
    expiryDate?.let { add(Deadline(it, DeadlineKind.EXPIRY)) }
    limitationDate?.let { add(Deadline(it, DeadlineKind.LIMITATION)) }
}.sortedBy { it.date }

/**
 * Die Frist, auf die es heute ankommt: die nächste noch nicht verstrichene, sonst die zuletzt
 * verstrichene (dann ist der Gutschein abgelaufen). Null, wenn keine Frist eingetragen ist.
 */
fun Voucher.relevantDeadline(today: LocalDate): Deadline? {
    val all = deadlines()
    return all.firstOrNull { !it.date.isBefore(today) } ?: all.lastOrNull()
}

fun daysUntil(date: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, date)

enum class Urgency { EXPIRED, CRITICAL, SOON, LATER, NONE }

/** Einstufung für Farben und Gruppierung. */
fun Voucher.urgency(today: LocalDate): Urgency {
    val deadline = relevantDeadline(today) ?: return Urgency.NONE
    val days = daysUntil(deadline.date, today)
    return when {
        days < 0 -> Urgency.EXPIRED
        days <= 30 -> Urgency.CRITICAL
        days <= 90 -> Urgency.SOON
        else -> Urgency.LATER
    }
}

/** Stufe „abgelaufen“ für die Erinnerungslogik. */
const val LEVEL_EXPIRED = -1

/**
 * Entscheidet, ob heute eine Fristerinnerung fällig ist.
 *
 * @param leadDays Vorlaufzeiten in Tagen, z. B. [90, 30, 7, 1]
 * @param notifiedDeadline Epoch-Tag der Frist, für die zuletzt erinnert wurde
 * @param notifiedLevel kleinste Vorlaufstufe, die für diese Frist schon gemeldet wurde
 * @return die zu meldende Stufe (Tage bzw. [LEVEL_EXPIRED]) oder null
 */
fun dueReminderLevel(
    deadline: LocalDate,
    today: LocalDate,
    leadDays: Collection<Int>,
    notifiedDeadline: Long?,
    notifiedLevel: Int?,
): Int? {
    val days = daysUntil(deadline, today)
    val level: Int = if (days < 0) {
        LEVEL_EXPIRED
    } else {
        // kleinste Vorlaufstufe, in die wir bereits hineingelaufen sind (0 = Fristtag selbst)
        val reached = leadDays.filter { it.toLong() >= days } + if (days == 0L) listOf(0) else emptyList()
        reached.minOrNull() ?: return null
    }
    val sameDeadline = notifiedDeadline == deadline.toEpochDay()
    if (sameDeadline && notifiedLevel != null && notifiedLevel <= level) return null
    return level
}
