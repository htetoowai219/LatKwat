package me.htetoowai.latkwat.updater

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.updaterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "latkwat_updater",
)

/** Persists the last authoritative `/latest` update check timestamp for 24-hour throttling. */
interface UpdateThrottleStore {
    suspend fun isCheckDue(): Boolean
    suspend fun recordCheckCompleted()
    suspend fun getLastCheckedEpochMs(): Long
}

class DataStoreUpdateThrottleStore(
    private val dataStore: DataStore<Preferences>,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val throttleWindowMs: Long = TWENTY_FOUR_HOURS_MS,
) : UpdateThrottleStore {

    override suspend fun isCheckDue(): Boolean {
        val lastCheckedMs = getLastCheckedEpochMs()
        if (lastCheckedMs <= 0L) return true
        val nowMs = clockMs()
        if (nowMs < lastCheckedMs) return true
        return (nowMs - lastCheckedMs) >= throttleWindowMs
    }

    override suspend fun recordCheckCompleted() {
        val timestamp = clockMs().coerceAtLeast(1L)
        dataStore.edit { prefs ->
            prefs[KEY_LAST_CHECK_EPOCH_MS] = timestamp
        }
    }

    override suspend fun getLastCheckedEpochMs(): Long {
        val prefs = dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        return prefs[KEY_LAST_CHECK_EPOCH_MS] ?: 0L
    }

    companion object {
        const val TWENTY_FOUR_HOURS_MS: Long = 24L * 60L * 60L * 1000L
        private val KEY_LAST_CHECK_EPOCH_MS = longPreferencesKey("last_update_check_epoch_ms")

        fun fromContext(
            context: Context,
            clockMs: () -> Long = System::currentTimeMillis,
            throttleWindowMs: Long = TWENTY_FOUR_HOURS_MS,
        ): DataStoreUpdateThrottleStore = DataStoreUpdateThrottleStore(
            dataStore = context.applicationContext.updaterDataStore,
            clockMs = clockMs,
            throttleWindowMs = throttleWindowMs,
        )
    }
}
