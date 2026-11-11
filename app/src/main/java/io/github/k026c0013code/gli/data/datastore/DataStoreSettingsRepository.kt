package io.github.k026c0013code.gli.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.k026c0013code.gli.domain.model.AppSettings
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
        )
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        store.edit { it[ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setLastReconcileAt(at: Instant) {
        store.edit { it[LAST_RECONCILE_AT] = at.toEpochMilli() }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    private companion object {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LAST_RECONCILE_AT = longPreferencesKey("last_reconcile_at")
    }
}
