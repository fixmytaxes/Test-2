package de.gutscheinwallet.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.gutscheinwallet.MainActivity
import de.gutscheinwallet.R
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.domain.Deadline
import de.gutscheinwallet.domain.LEVEL_EXPIRED
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.daysUntil
import de.gutscheinwallet.domain.relevantDeadline
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.util.formatDe
import de.gutscheinwallet.util.formatEuro
import de.gutscheinwallet.util.monthNameDe
import de.gutscheinwallet.util.relativeDays
import java.time.LocalDate

object Notifications {
    const val CHANNEL_DEADLINES = "deadlines"
    const val CHANNEL_MONTHLY = "monthly"
    const val CHANNEL_NEARBY = "nearby"
    private const val MONTHLY_ID = 1

    const val EXTRA_VOUCHER_ID = "voucher_id"
    const val EXTRA_OPEN = "open"
    const val OPEN_SUMMARY = "summary"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DEADLINES,
                context.getString(R.string.channel_deadlines),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.channel_deadlines_desc) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MONTHLY,
                context.getString(R.string.channel_monthly),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.channel_monthly_desc) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_NEARBY,
                context.getString(R.string.channel_nearby),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.channel_nearby_desc) },
        )
    }

    fun canPost(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun showDeadline(context: Context, voucher: Voucher, deadline: Deadline, level: Int, today: LocalDate) {
        if (!canPost(context)) return
        val days = daysUntil(deadline.date, today)
        val name = voucher.displayTitle
        val title = when {
            level == LEVEL_EXPIRED -> "Abgelaufen: $name"
            days == 0L -> "Heute letzter Tag: $name"
            days == 1L -> "Morgen letzter Tag: $name"
            else -> "Noch $days Tage: $name"
        }
        val lines = buildList {
            add("${deadline.kind.label}: ${deadline.date.formatDe()} (${relativeDays(days)})")
            voucher.currentCents?.let { add("Wert: ${formatEuro(it)}") }
            when {
                voucher.direction == VoucherDirection.GIFTED && voucher.type == VoucherType.PERSONAL ->
                    add("Dein Versprechen an ${voucher.person.ifBlank { "jemanden" }} ist noch offen.")
                voucher.direction == VoucherDirection.GIFTED ->
                    add("Verschenkt an ${voucher.person.ifBlank { "–" }} – vielleicht kurz erinnern?")
                voucher.address.isNotBlank() -> add(voucher.address)
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_DEADLINES)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openVoucher(context, voucher.id))
            .build()
        post(context, (NOTIFICATION_BASE + voucher.id).toInt(), notification)
    }

    /** Hinweis „Du bist in der Nähe von …“ mit Wert und Frist. */
    fun showNearby(context: Context, voucher: Voucher, today: LocalDate) {
        if (!canPost(context)) return
        val place = voucher.placeName.ifBlank { voucher.issuer.ifBlank { voucher.displayTitle } }
        val details = listOfNotNull(
            voucher.displayTitle.takeIf { it != place },
            voucher.currentCents?.let { "${formatEuro(it)} Guthaben" },
            voucher.relevantDeadline(today)?.let { "bis ${it.date.formatDe()}" },
        ).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL_NEARBY)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle("Gutschein in der Nähe: $place")
            .setContentText(details.ifBlank { "Du hast hier noch einen Gutschein." })
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                listOf(details, voucher.address).filter { it.isNotBlank() }.joinToString("\n"),
            ))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(openVoucher(context, voucher.id))
            .build()
        post(context, (NEARBY_BASE + voucher.id).toInt(), notification)
    }

    fun showMonthly(context: Context, active: List<Voucher>, today: LocalDate): Boolean {
        if (!canPost(context)) return false
        val sorted = active.sortedWith(
            compareBy<Voucher> { it.relevantDeadline(today)?.date ?: LocalDate.MAX }.thenBy { it.displayTitle },
        )
        val received = sorted.filter { it.direction == VoucherDirection.RECEIVED }
        val totalCents = received.sumOf { it.currentCents ?: 0L }
        val urgent = sorted.count { it.urgency(today) in setOf(Urgency.CRITICAL, Urgency.EXPIRED) }
        val month = today.monthNameDe()
        val title = if (sorted.isEmpty()) "Deine Gutscheine im $month" else "Deine ${sorted.size} aktiven Gutscheine im $month"
        val summary = buildString {
            append(if (totalCents > 0) "${formatEuro(totalCents)} Guthaben" else "${received.size} erhalten")
            val gifted = sorted.size - received.size
            if (gifted > 0) append(" · $gifted verschenkt offen")
            if (urgent > 0) append(" · $urgent dringend")
        }
        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title).setSummaryText(summary)
        sorted.take(6).forEach { v ->
            val deadline = v.relevantDeadline(today)
            val parts = listOfNotNull(
                v.displayTitle,
                v.currentCents?.let(::formatEuro),
                deadline?.let { "bis ${it.date.formatDe()}" },
                if (v.direction == VoucherDirection.GIFTED) "→ ${v.person.ifBlank { "verschenkt" }}" else null,
            )
            inbox.addLine(parts.joinToString(" · "))
        }
        if (sorted.size > 6) inbox.addLine("… und ${sorted.size - 6} weitere")

        val notification = NotificationCompat.Builder(context, CHANNEL_MONTHLY)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(title)
            .setContentText(if (sorted.isEmpty()) "Keine aktiven Gutscheine." else summary)
            .setStyle(if (sorted.isEmpty()) null else inbox)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openSummary(context))
            .build()
        post(context, MONTHLY_ID, notification)
        return true
    }

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Berechtigung wurde zwischenzeitlich entzogen
        }
    }

    private fun openVoucher(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_VOUCHER_ID, id)
        return PendingIntent.getActivity(
            context, (NOTIFICATION_BASE + id).toInt(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openSummary(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN, OPEN_SUMMARY)
        return PendingIntent.getActivity(
            context, MONTHLY_ID, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private const val NOTIFICATION_BASE = 1000L
    private const val NEARBY_BASE = 500_000L
}
