package pl.submt.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import pl.submt.domain.validation.SubscriptionValidator
import javax.inject.Inject

private val Context.settingsStore by preferencesDataStore(name = "settings")

enum class AppTheme { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val baseCurrency: String = "PLN",
    val defaultReminderDays: Int = 3,
    val theme: AppTheme = AppTheme.SYSTEM,
    val lockRequested: Boolean = false,
)

class SettingsRepository internal constructor(private val store: DataStore<Preferences>) {
    @Inject constructor(@ApplicationContext context: Context) : this(context.applicationContext.settingsStore)

    private val defaults = AppSettings()

    val settings = store.data.map { preferences ->
        AppSettings(
            baseCurrency = preferences[CURRENCY]?.takeIf { it in supportedCurrencies } ?: defaults.baseCurrency,
            defaultReminderDays = preferences[REMINDER_DAYS]?.takeIf { it in SubscriptionValidator.REMINDER_DAYS_RANGE }
                ?: defaults.defaultReminderDays,
            theme = AppTheme.entries.find { it.name == preferences[THEME] } ?: defaults.theme,
            lockRequested = preferences[LOCK] ?: defaults.lockRequested,
        )
    }

    // Każda zmiana dotyczy jednego klucza, dzięki czemu równoległy zapis nie nadpisuje innych ustawień.
    suspend fun setCurrency(currency: String) {
        require(currency in supportedCurrencies)
        store.edit { it[CURRENCY] = currency }
    }

    suspend fun setReminderDays(days: Int) {
        require(days in SubscriptionValidator.REMINDER_DAYS_RANGE)
        store.edit { it[REMINDER_DAYS] = days }
    }

    suspend fun setTheme(theme: AppTheme) { store.edit { it[THEME] = theme.name } }
    suspend fun setLockRequested(enabled: Boolean) { store.edit { it[LOCK] = enabled } }

    companion object {
        val supportedCurrencies = listOf("PLN", "EUR", "USD")
        private val CURRENCY = stringPreferencesKey("base_currency")
        private val REMINDER_DAYS = intPreferencesKey("default_reminder_days")
        private val THEME = stringPreferencesKey("theme")
        private val LOCK = booleanPreferencesKey("lock_requested")
    }
}
