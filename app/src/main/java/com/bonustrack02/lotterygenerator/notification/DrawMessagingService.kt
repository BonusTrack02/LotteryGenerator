package com.bonustrack02.lotterygenerator.notification

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.activities.SplashActivity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class DrawMessagingService : FirebaseMessagingService() {
    @Inject lateinit var preferences: DrawNotificationPreferences
    @Inject lateinit var subscription: DrawNotificationSubscription

    override fun onNewToken(token: String) {
        subscription.onNewToken()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val result = DrawResultMessage.fromData(message.data) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!DrawNotificationChannel.canPost(this)) return

        try {
            // FCM invokes this callback off the main thread. Only local preferences are read;
            // no network requests or detached work outlive the service callback.
            val claimed = runBlocking(Dispatchers.IO) { preferences.claimRound(result.round) }
            if (!claimed) return

            DrawNotificationChannel.create(this)
            val intent = Intent(this, SplashActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra(DrawNotificationChannel.OPEN_HISTORY, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                this, 221, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val text = getString(R.string.draw_notification_body)
            val notification = NotificationCompat.Builder(this, DrawNotificationChannel.ID)
                .setSmallIcon(R.drawable.ic_draw_notification)
                .setContentTitle(getString(R.string.draw_notification_title, result.round))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            getSystemService(NotificationManager::class.java).notify(221, notification)
        } catch (error: Exception) {
            Log.w("DrawNotifications", "Could not show draw result notification", error)
        }
    }
}
