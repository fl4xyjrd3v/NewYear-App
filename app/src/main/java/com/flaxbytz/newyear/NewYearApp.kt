package com.flaxbytz.newyear

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

class NewYearApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Selalu gelap. Dengan begitu skema dynamic color yang dipakai juga varian gelap.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)

        // Material You: warna diambil dari wallpaper (Android 12+),
        // warna emas pada perangkat yang belum mendukung Dynamic Colors.
        DynamicColors.applyToActivitiesIfAvailable(this)

        NotificationHelper.createChannel(this)
    }
}
