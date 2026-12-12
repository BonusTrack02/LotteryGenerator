package com.bonustrack02.lotterygenerator.util

import android.os.SystemClock
import javax.inject.Inject

class ElapsedRealtimeClock @Inject constructor() {
    fun nowMillis(): Long = SystemClock.elapsedRealtime()
}
