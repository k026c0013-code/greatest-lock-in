package io.github.k026c0013code.gli.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.k026c0013code.gli.domain.model.AppSettings
import io.github.k026c0013code.gli.domain.model.LastKnownState
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val store = context.applicationContext.settingsStore

    override val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            onboardingCompleted = p[ONBOARDING_COMPLETED] ?: false,
            lastReconcileAt = p[LAST_RECONCILE_AT]?.let(Instant::ofEpochMilli),
            lastKnown = LastKnownState(
                lockRequired = p[LK_LOCK],
                exactAlarmGranted = p[LK_EXACT],
                accessibilityConnected = p[LK_A11Y],
                alarmAt = p[LK_ALARM_AT]?.let(Instant::ofEpochMilli),
                alarmExact = p[LK_ALARM_EXACT],
            ),
        )
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        store.edit { it[ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setLastReconcileAt(at: Instant) {
        store.edit { it[LAST_RECONCILE_AT] = at.toEpochMilli() }
    }

    override suspend fun setLastKnown(state: LastKnownState) {
        store.edit { p ->
            p.putOrRemove(LK_LOCK, state.lockRequired)
            p.putOrRemove(LK_EXACT, state.exactAlarmGranted)
            p.putOrRemove(LK_A11Y, state.accessibilityConnected)
            p.putOrRemove(LK_ALARM_AT, state.alarmAt?.toEpochMilli())
            p.putOrRemove(LK_ALARM_EXACT, state.alarmExact)
        }
    }

    private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    private companion object {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LAST_RECONCILE_AT = longPreferencesKey("last_reconcile_at")
        val LK_LOCK = booleanPreferencesKey("last_known_lock_required")
        val LK_EXACT = booleanPreferencesKey("last_known_exact_alarm")
        val LK_A11Y = booleanPreferencesKey("last_known_a11y_connected")
        val LK_ALARM_AT = longPreferencesKey("alarm_at")
        val LK_ALARM_EXACT = booleanPreferencesKey("alarm_exact")
    }
}
