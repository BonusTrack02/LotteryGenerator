package com.bonustrack02.lotterygenerator.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.bonustrack02.lotterygenerator.R

object DrawNotificationChannel {
    const val ID = "draw_results"
    const val OPEN_HISTORY = "com.bonustrack02.lotterygenerator.OPEN_DRAW_HISTORY"

    fun create(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                ID,
                context.getString(R.string.draw_notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.settings_draw_notification_description) }
        )
    }

    fun canPost(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            manager.getNotificationChannel(ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }
}
