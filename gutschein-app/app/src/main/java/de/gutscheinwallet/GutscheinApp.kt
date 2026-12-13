package de.gutscheinwallet

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import de.gutscheinwallet.data.AppDatabase
import de.gutscheinwallet.data.BackupManager
import de.gutscheinwallet.data.PhotoStorage
import de.gutscheinwallet.data.SettingsRepository
import de.gutscheinwallet.data.VoucherRepository
import de.gutscheinwallet.info.CompanyInfoLookup
import de.gutscheinwallet.info.CompanyInfoWorker
import de.gutscheinwallet.nearby.NearbyReminders
import de.gutscheinwallet.places.AddressSearch
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.reminders.ReminderWorker
import de.gutscheinwallet.security.AppLock
import de.gutscheinwallet.share.SharedContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Einfache manuelle Abhängigkeitsverwaltung. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val photos = PhotoStorage(context)
    private val database = AppDatabase.create(context)
    val repository = VoucherRepository(database.voucherDao(), photos)
    val settings = SettingsRepository(context)
    val backup = BackupManager(context, repository, photos)
    val addressSearch by lazy { AddressSearch(context) }
    val companyInfo = CompanyInfoLookup()
    val appLock = AppLock()

    /** Per „Teilen“ empfangener Inhalt, den das nächste neue Gutscheinformular übernimmt. */
    val pendingShare = MutableStateFlow<SharedContent?>(null)

    /** Anzahl überwachter Orte der Nähe-Erinnerung (-1 = Fehler, null = unbekannt). */
    val nearbyWatched = MutableStateFlow<Int?>(null)

    /** Website/Infos im Hintergrund recherchieren, sobald Internet da ist. */
    fun scheduleInfoLookup(voucherId: Long) = CompanyInfoWorker.enqueue(appContext, voucherId)

    fun takePendingShare(): SharedContent? = pendingShare.value.also { pendingShare.value = null }

    /** Nähe-Erinnerung sofort neu abgleichen (z. B. nach erteilter Standort-Berechtigung). */
    suspend fun resyncNearby() {
        nearbyWatched.value = NearbyReminders.sync(appContext, repository.getActive(), settings.current())
    }
}

class GutscheinApp : Application() {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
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

        // App-Sperre: Einstellungen beobachten und Vorder-/Hintergrund verfolgen
        appScope.launch {
            container.settings.settings
                .map { it.appLockEnabled to it.lockTimeoutSeconds }
                .distinctUntilChanged()
                .collect { (enabled, timeout) -> container.appLock.configure(enabled, timeout) }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = container.appLock.onForeground()
            override fun onStop(owner: LifecycleOwner) = container.appLock.onBackground()
        })

        // Nähe-Erinnerung: Geofences bei Änderungen an Gutscheinen oder Einstellungen abgleichen
        appScope.launch {
            combine(container.repository.vouchers, container.settings.settings) { vouchers, s ->
                Triple(NearbyReminders.candidates(vouchers).map { Triple(it.id, it.latitude, it.longitude) }, s.nearbyEnabled, s.nearbyRadiusMeters)
            }
                .distinctUntilChanged()
                .debounce(1500)
                .collect { container.resyncNearby() }
        }
    }
}
