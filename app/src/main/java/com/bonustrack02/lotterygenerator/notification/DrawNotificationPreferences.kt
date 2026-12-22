package com.bonustrack02.lotterygenerator.notification

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DrawNotificationPreferences @Inject constructor(
    private val datastore: DataStore<Preferences>,
) {
    val enabled = datastore.data.map { it[ENABLED] ?: false }.distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        datastore.edit { it[ENABLED] = enabled }
    }

    // A transaction also suppresses duplicate deliveries across process restarts.
    suspend fun claimRound(round: Int): Boolean {
        require(round > 0)
        var claimed = false
        datastore.edit { preferences ->
            if (preferences[ENABLED] == true && round > (preferences[LAST_ROUND] ?: 0)) {
                preferences[LAST_ROUND] = round
                claimed = true
            }
        }
        return claimed
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("draw_notifications_enabled")
        val LAST_ROUND = intPreferencesKey("draw_notification_last_round")
    }
}
