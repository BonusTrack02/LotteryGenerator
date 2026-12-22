package com.bonustrack02.lotterygenerator.notification

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DrawNotificationPreferencesTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun defaultsOffAndKeepsDailyAlarmIndependent() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) {
                temporaryFolder.root.resolve("settings.preferences_pb")
            }
            val preferences = DrawNotificationPreferences(store)
            assertFalse(preferences.enabled.first())
            assertFalse(preferences.claimRound(1250))
            val alarmHour = intPreferencesKey("alarm_hour")
            store.edit { it[alarmHour] = 9 }
            preferences.setEnabled(true)
            assertTrue(preferences.enabled.first())
            assertEquals(9, store.data.first()[alarmHour])
            preferences.setEnabled(false)
            assertFalse(preferences.enabled.first())
            assertFalse(preferences.claimRound(1250))
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    @Test
    fun suppressesConcurrentDuplicatesAndOlderRoundsAcrossRestarts() = runBlocking {
        val file = temporaryFolder.root.resolve("settings.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val preferences = DrawNotificationPreferences(PreferenceDataStoreFactory.create(scope = scope) { file })
            preferences.setEnabled(true)
            val claimed = List(8) { async(Dispatchers.IO) { preferences.claimRound(1250) } }.awaitAll()
            assertEquals(1, claimed.count { it })
            assertFalse(preferences.claimRound(1249))
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
        val restoredScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val restored = DrawNotificationPreferences(PreferenceDataStoreFactory.create(scope = restoredScope) { file })
            assertTrue(restored.enabled.first())
            assertFalse(restored.claimRound(1250))
            assertTrue(restored.claimRound(1251))
            restored.setEnabled(false)
            assertFalse(restored.claimRound(1252))
            restored.setEnabled(true)
            assertTrue(restored.claimRound(1252))
        } finally {
            restoredScope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }
}
