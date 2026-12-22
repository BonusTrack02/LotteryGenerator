package com.bonustrack02.lotterygenerator.di

import android.app.Application
import com.bonustrack02.lotterygenerator.BuildConfig
import com.google.android.gms.ads.MobileAds
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.bonustrack02.lotterygenerator.notification.DrawNotificationChannel
import com.bonustrack02.lotterygenerator.notification.DrawNotificationSubscription
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class App : Application() {
    @Inject lateinit var drawNotificationSubscription: DrawNotificationSubscription
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled =
            false

        DrawNotificationChannel.create(this)
        drawNotificationSubscription.start(applicationScope)

        applicationScope.launch {
            MobileAds.initialize(this@App) {}
        }
    }
}
