package de.gutscheinwallet.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.gutscheinwallet.GutscheinApp
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.dueReminderLevel
import de.gutscheinwallet.domain.relevantDeadline
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit

/**
 * Läuft einmal täglich (zur eingestellten Uhrzeit) und
 *  1. erinnert an Gutscheine, deren Frist in eine der Vorlaufstufen fällt,
 *  2. zeigt ab dem eingestellten Tag einmal pro Monat die Monatsübersicht.
 * WorkManager übersteht Neustarts des Geräts; die genaue Uhrzeit kann um einige Minuten schwanken.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as GutscheinApp).container
        val settings = container.settings.current()
        val today = LocalDate.now()
        val active = container.repository.getActive()
        val canPost = Notifications.canPost(applicationContext)

        if (canPost) {
            active.filter { it.remindersEnabled }.forEach { voucher ->
                val deadline = voucher.relevantDeadline(today) ?: return@forEach
                val level = dueReminderLevel(
                    deadline = deadline.date,
                    today = today,
                    leadDays = settings.leadDays,
                    notifiedDeadline = voucher.notifiedDeadline,
                    notifiedLevel = voucher.notifiedLevel,
                ) ?: return@forEach
                Notifications.showDeadline(applicationContext, voucher, deadline, level, today)
                container.repository.markNotified(voucher.id, deadline.date, level)
            }
        }

        val month = YearMonth.from(today).toString()
        if (settings.monthlyEnabled && today.dayOfMonth >= settings.monthlyDay && settings.lastMonthlySummary != month) {
            val list = active.filter { settings.monthlyIncludesGifted || it.direction == VoucherDirection.RECEIVED }
            val shown = list.isEmpty() || Notifications.showMonthly(applicationContext, list, today)
            if (shown) container.settings.setLastMonthlySummary(month)
        }
        return Result.success()
    }

    companion object {
        private const val DAILY = "daily-reminders"
        private const val NOW = "reminders-now"

        /** Plant die tägliche Prüfung zur gewünschten Stunde. */
        fun schedule(context: Context, hour: Int, replace: Boolean) {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(hour, 0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMinutes()
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                DAILY,
                if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        /** Sofortige Prüfung, z. B. nach dem Speichern eines Gutscheins. */
        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ReminderWorker>().build(),
            )
        }
    }
}
