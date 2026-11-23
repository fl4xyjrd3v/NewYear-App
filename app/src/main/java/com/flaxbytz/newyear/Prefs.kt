package com.flaxbytz.newyear

import android.content.Context
import androidx.preference.PreferenceManager

/** Akses tunggal ke SharedPreferences yang dipakai layar Setelan. */
object Prefs {
    const val KEY_DYNAMIC_COLOR = "dynamic_color"
    const val KEY_USERNAME = "username"
    const val KEY_TOAST_DURATION = "toast_duration"
    const val KEY_NOTIFICATIONS = "notifications_enabled"
    const val KEY_ABOUT = "about"

    private fun sp(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    fun dynamicColor(context: Context): Boolean =
        sp(context).getBoolean(KEY_DYNAMIC_COLOR, true)

    fun username(context: Context): String =
        sp(context).getString(KEY_USERNAME, "").orEmpty().trim()

    fun toastLong(context: Context): Boolean =
        sp(context).getString(KEY_TOAST_DURATION, "short") == "long"

    fun notificationsEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_NOTIFICATIONS, true)
}
