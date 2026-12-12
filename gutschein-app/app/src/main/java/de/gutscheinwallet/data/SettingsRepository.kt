package de.gutscheinwallet.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
) {
    companion object {
        val DEFAULT_LEAD_DAYS = setOf(90, 30, 7, 1)
        val LEAD_DAY_OPTIONS = listOf(180, 90, 60, 30, 14, 7, 3, 1)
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
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            leadDays = p[Keys.leadDays]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: AppSettings.DEFAULT_LEAD_DAYS,
            reminderHour = p[Keys.reminderHour] ?: 9,
            monthlyEnabled = p[Keys.monthlyEnabled] ?: true,
            monthlyDay = p[Keys.monthlyDay] ?: 1,
            monthlyIncludesGifted = p[Keys.monthlyIncludesGifted] ?: true,
            lastMonthlySummary = p[Keys.lastMonthly] ?: "",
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
}
