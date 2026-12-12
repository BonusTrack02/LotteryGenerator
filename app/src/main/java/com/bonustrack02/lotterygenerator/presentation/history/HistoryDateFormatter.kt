package com.bonustrack02.lotterygenerator.presentation.history

import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun historyDatePattern(locale: Locale): String =
    if (locale.language == Locale.KOREAN.language) {
        "yyyy년 M월 d일"
    } else {
        DateFormat.getBestDateTimePattern(locale, "yMMMd")
    }

fun Long.toFormattedDateString(locale: Locale): String =
    SimpleDateFormat("${historyDatePattern(locale)} HH:mm:ss", locale).format(Date(this * 1000))
