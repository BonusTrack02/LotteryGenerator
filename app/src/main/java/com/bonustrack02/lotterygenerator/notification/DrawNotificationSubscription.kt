package com.bonustrack02.lotterygenerator.notification

import android.util.Log
import com.bonustrack02.lotterygenerator.BuildConfig
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DrawNotificationSubscription @Inject constructor(
    private val preferences: DrawNotificationPreferences,
) {
    private val tokenVersion = MutableStateFlow(0L)

    fun onNewToken() {
        tokenVersion.update { it + 1 }
    }

    fun start(scope: CoroutineScope) {
        scope.launch {
            val enabled = preferences.enabled.catch { error ->
                Log.w("DrawNotifications", "Could not read draw notification preference", error)
                emit(false)
            }
            combine(enabled, tokenVersion) { subscribed, _ -> subscribed }
                .collectLatest { enabled ->
                    try {
                        val messaging = FirebaseMessaging.getInstance()
                        // FCM persists pending topic operations and retries offline failures.
                        if (enabled) messaging.subscribeToTopic(TOPIC).await()
                        else messaging.unsubscribeFromTopic(TOPIC).await()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("DrawNotifications", "Could not update draw topic subscription", error)
                    }
                }
        }
    }

    companion object {
        val TOPIC = if (BuildConfig.DEBUG) "lotto_draw_results_v1_debug" else "lotto_draw_results_v1"
    }
}
