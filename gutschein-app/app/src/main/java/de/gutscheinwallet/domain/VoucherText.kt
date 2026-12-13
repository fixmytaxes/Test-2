package de.gutscheinwallet.domain

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Aus einem Gutscheintext (Foto-Texterkennung, geteilter Text, PDF) gelesene Angaben. */
data class VoucherTextHints(
    val amountCents: Long? = null,
    val expiryDate: LocalDate? = null,
    val issueDate: LocalDate? = null,
    val code: String? = null,
    val pin: String? = null,
    val website: String? = null,
    /** Größte/erste markante Zeile – nur ein Vorschlag für den Händler. */
    val merchant: String? = null,
) {
    val isEmpty: Boolean
        get() = amountCents == null && expiryDate == null && issueDate == null && code == null &&
            pin == null && website == null && merchant == null
}

/**
 * Liest typische Angaben aus deutschem Gutscheintext. Bewusst vorsichtig:
 * lieber nichts erkennen als etwas Falsches – der Nutzer bestätigt alles im Dialog.
 */
object VoucherTextParser {

    private const val DATE = """(\d{1,2})\s?[./-]\s?(\d{1,2})\s?[./-]\s?(\d{4}|\d{2})(?!\d)"""
    private val dateRegex = Regex(DATE)
    private val monthYearRegex = Regex("""(?<![\d.])(\d{1,2})\s?[./]\s?(\d{4})(?!\d)""")
    private val monthNames = mapOf(
        "januar" to 1, "jan" to 1, "februar" to 2, "feb" to 2, "märz" to 3, "maerz" to 3, "mär" to 3, "mrz" to 3,
        "april" to 4, "apr" to 4, "mai" to 5, "juni" to 6, "jun" to 6, "juli" to 7, "jul" to 7,
        "august" to 8, "aug" to 8, "september" to 9, "sep" to 9, "sept" to 9, "oktober" to 10, "okt" to 10,
        "november" to 11, "nov" to 11, "dezember" to 12, "dez" to 12,
    )
    private val textDateRegex = Regex(
        """(?:(\d{1,2})\.?\s+)?(januar|februar|märz|maerz|april|mai|juni|juli|august|september|oktober|november|dezember|jan|feb|mär|mrz|apr|jun|jul|aug|sept|sep|okt|nov|dez)\.?\s+(\d{4})""",
        RegexOption.IGNORE_CASE,
    )

    private val expiryWords = Regex(
        """gültig\s*bis|gueltig\s*bis|gilt\s*bis|einlösbar\s*bis|einzulösen\s*bis|verwendbar\s*bis|""" +
            """ablaufdatum|läuft\s*ab|verfällt|verfall|haltbar\s*bis|valid\s*until|expires?|expiry|exp\.|""" +
            """gültigkeit|gültig\s*bis\s*zum|bis\s*zum""",
        RegexOption.IGNORE_CASE,
    )
    private val issueWords = Regex(
        """ausgestellt|ausstellungsdatum|kaufdatum|gekauft|verkauft\s*am|erstellt|datum\s*:|issued|purchase""",
        RegexOption.IGNORE_CASE,
    )

    private val euroRegex = Regex(
        """(?:€|eur(?:o)?)\s*(\d{1,4}(?:[.\s]\d{3})*(?:[,.]\d{1,2})?)(?:\s*,-)?|""" +
            """(\d{1,4}(?:[.\s]\d{3})*(?:[,.]\d{1,2})?)\s*(?:,-\s*)?(?:€|eur(?:o)?\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val amountWords = Regex("""wert|betrag|guthaben|gutschein\s*über|im\s*wert\s*von|value""", RegexOption.IGNORE_CASE)

    private val codeLabel = Regex(
        """(?:gutschein[-\s]?code|gutschein[-\s]?nr\.?|gutschein[-\s]?nummer|code|karten[-\s]?nr\.?|""" +
            """kartennummer|nummer|nr\.?|seriennummer|serial|voucher|coupon|card\s*number|no\.)""",
        RegexOption.IGNORE_CASE,
    )
    private val pinLabel = Regex("""\b(?:pin|sicherheitscode|security\s*code|rubbelcode|prüfcode)\b""", RegexOption.IGNORE_CASE)
    private val urlRegex = Regex("""(?:https?://)?(?:www\.)[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:/[^\s]*)?|https?://[^\s]+""", RegexOption.IGNORE_CASE)

    fun parse(text: String, today: LocalDate = LocalDate.now()): VoucherTextHints {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return VoucherTextHints()
        return VoucherTextHints(
            amountCents = findAmount(lines),
            expiryDate = findDate(lines, expiryWords, today, endOfMonth = true) ?: fallbackExpiry(lines, today),
            issueDate = findDate(lines, issueWords, today, endOfMonth = false)?.takeIf { !it.isAfter(today) },
            code = findLabeled(lines, codeLabel, minLength = 4)?.takeUnless { looksLikeDateOrAmount(it) },
            pin = findLabeled(lines, pinLabel, minLength = 3, maxLength = 12),
            website = findWebsite(text),
            merchant = findMerchant(lines),
        )
    }

    // ---------- Betrag ----------

    private fun findAmount(lines: List<String>): Long? {
        data class Hit(val cents: Long, val labeled: Boolean)
        val hits = mutableListOf<Hit>()
        lines.forEachIndexed { i, line ->
            val labeled = amountWords.containsMatchIn(line) || (i > 0 && amountWords.containsMatchIn(lines[i - 1]))
            euroRegex.findAll(line).forEach { m ->
                val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
                parseAmount(raw)?.let { hits += Hit(it, labeled) }
            }
        }
        val plausible = hits.filter { it.cents in 100..500_000 }
        return (plausible.firstOrNull { it.labeled } ?: plausible.maxByOrNull { it.cents })?.cents
    }

    private fun parseAmount(raw: String): Long? {
        var s = raw.replace(" ", "")
        // "1.000" (Tausender) vs. "12.50" (Dezimalpunkt)
        s = when {
            s.contains(',') -> s.replace(".", "").replace(',', '.')
            Regex("""\d+\.\d{3}$""").matches(s) -> s.replace(".", "")
            else -> s
        }
        val value = s.toBigDecimalOrNull() ?: return null
        return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    // ---------- Datum ----------

    private fun findDate(lines: List<String>, words: Regex, today: LocalDate, endOfMonth: Boolean): LocalDate? {
        lines.forEachIndexed { i, line ->
            val m = words.find(line) ?: return@forEachIndexed
            val after = line.substring(m.range.last + 1)
            val candidates = listOf(after, line) + lines.getOrNull(i + 1).orEmpty()
            for (c in candidates) {
                firstDate(c, endOfMonth)?.let { return it }
            }
        }
        return null
    }

    /** Ohne Stichwort: ein einzelnes Datum in der Zukunft gilt als Ablaufdatum. */
    private fun fallbackExpiry(lines: List<String>, today: LocalDate): LocalDate? {
        val dates = lines.flatMap { line -> dateRegex.findAll(line).mapNotNull { toDate(it) }.toList() }.distinct()
        val future = dates.filter { it.isAfter(today) }
        return future.singleOrNull()
    }

    private fun firstDate(text: String, endOfMonth: Boolean): LocalDate? {
        dateRegex.find(text)?.let { m -> toDate(m)?.let { return it } }
        textDateRegex.find(text)?.let { m ->
            val month = monthNames[m.groupValues[2].lowercase(Locale.GERMAN)] ?: return@let
            val year = m.groupValues[3].toInt()
            val day = m.groupValues[1].toIntOrNull()
            return runCatching {
                if (day != null) LocalDate.of(year, month, day)
                else YearMonth.of(year, month).let { if (endOfMonth) it.atEndOfMonth() else it.atDay(1) }
            }.getOrNull()
        }
        monthYearRegex.find(text)?.let { m ->
            val month = m.groupValues[1].toInt()
            val year = m.groupValues[2].toInt()
            if (month in 1..12) {
                val ym = YearMonth.of(year, month)
                return if (endOfMonth) ym.atEndOfMonth() else ym.atDay(1)
            }
        }
        return null
    }

    private fun toDate(m: MatchResult): LocalDate? {
        val day = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        var year = m.groupValues[3].toInt()
        if (year < 100) year += 2000
        if (year !in 2000..2100) return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    // ---------- Code & PIN ----------

    private fun findLabeled(lines: List<String>, label: Regex, minLength: Int, maxLength: Int = 40): String? {
        lines.forEachIndexed { i, line ->
            val m = label.find(line) ?: return@forEachIndexed
            val rest = line.substring(m.range.last + 1).trimStart(':', '.', '#', ' ', '-', '\t')
            val sameLine = token(rest, minLength, maxLength)
            if (sameLine != null) return sameLine
            if (rest.isBlank()) {
                lines.getOrNull(i + 1)?.let { next -> token(next, minLength, maxLength)?.let { return it } }
            }
        }
        return null
    }

    /** Zusammenhängender Code aus Buchstaben/Ziffern (Gruppen mit Leerzeichen oder Bindestrich erlaubt). */
    private fun token(text: String, minLength: Int, maxLength: Int): String? {
        val m = Regex("""^[A-Za-z0-9](?:[A-Za-z0-9]|[ -](?=[A-Za-z0-9])){2,60}""").find(text.trim()) ?: return null
        var candidate = m.value.trim()
        // Gruppen nur übernehmen, wenn sie wie ein Code aussehen (enthält Ziffern) – keine Wörter
        val groups = candidate.split(' ', '-')
        if (groups.size > 1) {
            val codeLike = groups.takeWhile { g -> g.any(Char::isDigit) || g.all { it.isUpperCase() || it.isDigit() } }
            candidate = candidate.take(codeLike.joinToString(" ").length).trim().trimEnd('-', ' ')
        }
        val compact = candidate.filter(Char::isLetterOrDigit)
        if (compact.length < minLength || compact.length > maxLength) return null
        if (!compact.any(Char::isDigit)) return null
        return candidate
    }

    private fun looksLikeDateOrAmount(s: String): Boolean =
        dateRegex.containsMatchIn(s) || Regex("""^\d{1,4}([.,]\d{2})?$""").matches(s.trim())

    // ---------- Website & Händler ----------

    private fun findWebsite(text: String): String? =
        urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ';')
            ?.takeUnless { it.contains("@") }

    private fun findMerchant(lines: List<String>): String? {
        val noise = Regex(
            """gutschein|geschenk|voucher|gift|wert|gültig|code|pin|nr\.|€|eur\b|www\.|http|datum|einlösbar|""" +
                """vielen dank|für dich|herzlichen|alles gute|happy|danke""",
            RegexOption.IGNORE_CASE,
        )
        return lines.take(6).firstOrNull { line ->
            line.length in 3..40 && !noise.containsMatchIn(line) && line.count(Char::isLetter) >= 3 &&
                line.count(Char::isDigit) <= 2
        }
    }
}

/** Code für den Vergleich: nur Buchstaben/Ziffern, Großschreibung. */
fun normalizeCode(code: String?): String =
    code.orEmpty().filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
