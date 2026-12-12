package de.gutscheinwallet

import android.app.Application
import android.content.Context
import de.gutscheinwallet.data.AppDatabase
import de.gutscheinwallet.data.BackupManager
import de.gutscheinwallet.data.PhotoStorage
import de.gutscheinwallet.data.SettingsRepository
import de.gutscheinwallet.data.VoucherRepository
import de.gutscheinwallet.info.CompanyInfoLookup
import de.gutscheinwallet.info.CompanyInfoWorker
import de.gutscheinwallet.places.AddressSearch
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.reminders.ReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Einfache manuelle Abhängigkeitsverwaltung. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext
    val photos = PhotoStorage(context)
    private val database = AppDatabase.create(context)
    val repository = VoucherRepository(database.voucherDao(), photos)
    val settings = SettingsRepository(context)
    val backup = BackupManager(context, repository, photos)
    val addressSearch by lazy { AddressSearch(context) }
    val companyInfo = CompanyInfoLookup()

    /** Website/Infos im Hintergrund recherchieren, sobald Internet da ist. */
    fun scheduleInfoLookup(voucherId: Long) = CompanyInfoWorker.enqueue(appContext, voucherId)
}

class GutscheinApp : Application() {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        appScope.launch {
            val settings = container.settings.current()
            // Bei der ersten Installation nicht sofort eine Monatsübersicht zeigen,
            // sondern erst zum nächsten Monatsbeginn.
            if (settings.lastMonthlySummary.isEmpty()) {
                container.settings.setLastMonthlySummary(YearMonth.now().toString())
            }
            ReminderWorker.schedule(this@GutscheinApp, settings.reminderHour, replace = false)
            container.photos.cleanupTemp()
        }
    }
}
