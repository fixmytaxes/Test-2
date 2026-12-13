package de.gutscheinwallet.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.gutscheinwallet.domain.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    /** Vorlaufzeiten für Fristerinnerungen in Tagen. */
    val leadDays: Set<Int> = DEFAULT_LEAD_DAYS,
    /** Uhrzeit (Stunde), zu der täglich geprüft und ggf. erinnert wird. */
    val reminderHour: Int = 9,
    val monthlyEnabled: Boolean = true,
    /** Tag im Monat für die Monatsübersicht (1 = Monatsanfang). */
    val monthlyDay: Int = 1,
    val monthlyIncludesGifted: Boolean = true,
    /** Zuletzt gezeigte Monatsübersicht, z. B. „2026-12“. */
    val lastMonthlySummary: String = "",
    /** Einrichtungs-Assistent beim ersten Start abgeschlossen. */
    val onboardingDone: Boolean = false,
    /** Hinweis-Banner „Einrichtung unvollständig“ ausgeblendet. */
    val setupBannerDismissed: Boolean = false,
    /** App-Sperre per Fingerabdruck / Gesichtserkennung / Geräte-PIN. */
    val appLockEnabled: Boolean = false,
    /** Sekunden im Hintergrund, nach denen wieder entsperrt werden muss (0 = sofort). */
    val lockTimeoutSeconds: Int = 60,
    /** Hinweis, wenn man in der Nähe eines Geschäfts mit Gutschein ist. */
    val nearbyEnabled: Boolean = false,
    val nearbyRadiusMeters: Int = 200,
    /** Selbst gewählte Piktogramme: Kategorie-Schlüssel (klein geschrieben) → Piktogramm. */
    val iconOverrides: Map<String, Category> = emptyMap(),
) {
    companion object {
        val DEFAULT_LEAD_DAYS = setOf(90, 30, 7, 1)
        val LEAD_DAY_OPTIONS = listOf(180, 90, 60, 30, 14, 7, 3, 1)
        val LOCK_TIMEOUT_OPTIONS = listOf(0, 60, 300, 900)
        val NEARBY_RADIUS_OPTIONS = listOf(100, 200, 500, 1000)
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val leadDays = stringSetPreferencesKey("lead_days")
        val reminderHour = intPreferencesKey("reminder_hour")
        val monthlyEnabled = booleanPreferencesKey("monthly_enabled")
        val monthlyDay = intPreferencesKey("monthly_day")
        val monthlyIncludesGifted = booleanPreferencesKey("monthly_gifted")
        val lastMonthly = stringPreferencesKey("last_monthly")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val setupBannerDismissed = booleanPreferencesKey("setup_banner_dismissed")
        val appLock = booleanPreferencesKey("app_lock")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val nearby = booleanPreferencesKey("nearby")
        val nearbyRadius = intPreferencesKey("nearby_radius")
        val iconOverrides = stringSetPreferencesKey("icon_overrides")
        val nearbyNotified = stringSetPreferencesKey("nearby_notified")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            leadDays = p[Keys.leadDays]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: AppSettings.DEFAULT_LEAD_DAYS,
            reminderHour = p[Keys.reminderHour] ?: 9,
            monthlyEnabled = p[Keys.monthlyEnabled] ?: true,
            monthlyDay = p[Keys.monthlyDay] ?: 1,
            monthlyIncludesGifted = p[Keys.monthlyIncludesGifted] ?: true,
            lastMonthlySummary = p[Keys.lastMonthly] ?: "",
            onboardingDone = p[Keys.onboardingDone] ?: false,
            setupBannerDismissed = p[Keys.setupBannerDismissed] ?: false,
            appLockEnabled = p[Keys.appLock] ?: false,
            lockTimeoutSeconds = p[Keys.lockTimeout] ?: 60,
            nearbyEnabled = p[Keys.nearby] ?: false,
            nearbyRadiusMeters = p[Keys.nearbyRadius] ?: 200,
            iconOverrides = decodeOverrides(p[Keys.iconOverrides].orEmpty()),
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setLeadDays(days: Set<Int>) =
        context.dataStore.edit { it[Keys.leadDays] = days.map(Int::toString).toSet() }

    suspend fun setReminderHour(hour: Int) =
        context.dataStore.edit { it[Keys.reminderHour] = hour.coerceIn(0, 23) }

    suspend fun setMonthlyEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.monthlyEnabled] = enabled }

    suspend fun setMonthlyDay(day: Int) =
        context.dataStore.edit { it[Keys.monthlyDay] = day.coerceIn(1, 28) }

    suspend fun setMonthlyIncludesGifted(include: Boolean) =
        context.dataStore.edit { it[Keys.monthlyIncludesGifted] = include }

    suspend fun setLastMonthlySummary(month: String) =
        context.dataStore.edit { it[Keys.lastMonthly] = month }

    suspend fun setOnboardingDone(done: Boolean) =
        context.dataStore.edit { it[Keys.onboardingDone] = done }

    suspend fun setSetupBannerDismissed(dismissed: Boolean) =
        context.dataStore.edit { it[Keys.setupBannerDismissed] = dismissed }

    suspend fun setAppLock(enabled: Boolean) =
        context.dataStore.edit { it[Keys.appLock] = enabled }

    suspend fun setLockTimeout(seconds: Int) =
        context.dataStore.edit { it[Keys.lockTimeout] = seconds.coerceAtLeast(0) }

    suspend fun setNearby(enabled: Boolean) =
        context.dataStore.edit { it[Keys.nearby] = enabled }

    suspend fun setNearbyRadius(meters: Int) =
        context.dataStore.edit { it[Keys.nearbyRadius] = meters.coerceIn(100, 2000) }

    /** Piktogramm für eine Kategorie festlegen; null = wieder automatisch. */
    suspend fun setIconOverride(categoryKey: String, category: Category?) =
        context.dataStore.edit { p ->
            val map = decodeOverrides(p[Keys.iconOverrides].orEmpty()).toMutableMap()
            if (category == null) map.remove(categoryKey) else map[categoryKey] = category
            p[Keys.iconOverrides] = map.map { (k, v) -> "${v.name}=$k" }.toSet()
        }

    suspend fun resetIconOverrides() = context.dataStore.edit { it.remove(Keys.iconOverrides) }

    /**
     * Nähe-Hinweis höchstens alle [minDays] Tage pro Gutschein. Gibt true zurück,
     * wenn jetzt gemeldet werden darf, und merkt sich den Zeitpunkt.
     */
    suspend fun claimNearbyNotification(voucherId: Long, todayEpochDay: Long, minDays: Int = 7): Boolean {
        var allowed = false
        context.dataStore.edit { p ->
            val entries = p[Keys.nearbyNotified].orEmpty().mapNotNull { e ->
                val (id, day) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                (id.toLongOrNull() ?: return@mapNotNull null) to (day.toLongOrNull() ?: return@mapNotNull null)
            }.toMap().toMutableMap()
            val last = entries[voucherId]
            allowed = last == null || todayEpochDay - last >= minDays
            if (allowed) entries[voucherId] = todayEpochDay
            // Alte Einträge (> 60 Tage) aufräumen
            p[Keys.nearbyNotified] = entries.filterValues { todayEpochDay - it < 60 }.map { (k, v) -> "$k:$v" }.toSet()
        }
        return allowed
    }

    private fun decodeOverrides(raw: Set<String>): Map<String, Category> =
        raw.mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val category = runCatching { Category.valueOf(entry.substring(0, idx)) }.getOrNull() ?: return@mapNotNull null
            entry.substring(idx + 1) to category
        }.toMap()
}
