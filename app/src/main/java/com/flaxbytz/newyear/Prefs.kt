package com.flaxbytz.newyear

import android.content.Context
import androidx.preference.PreferenceManager

object Prefs {
    private const val KEY_ACCOUNT_EMAIL = "google_account_email"
    private const val KEY_ACCOUNT_NAME = "google_account_name"
    private const val KEY_ACCOUNT_PHOTO = "google_account_photo"
    private const val KEY_DEV_MODE = "developer_mode"
    private const val KEY_REMINDER_SENT = "new_year_reminder_sent"

    private fun preferences(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context)

    fun accountEmail(context: Context): String =
        preferences(context).getString(KEY_ACCOUNT_EMAIL, "").orEmpty()

    fun accountName(context: Context): String =
        preferences(context).getString(KEY_ACCOUNT_NAME, "").orEmpty()

    fun accountPhoto(context: Context): String =
        preferences(context).getString(KEY_ACCOUNT_PHOTO, "").orEmpty()

    fun hasAccount(context: Context): Boolean = accountEmail(context).isNotBlank()

    fun saveAccount(context: Context, name: String, email: String, photo: String?) {
        preferences(context).edit()
            .putString(KEY_ACCOUNT_NAME, name)
            .putString(KEY_ACCOUNT_EMAIL, email)
            .putString(KEY_ACCOUNT_PHOTO, photo.orEmpty())
            .apply()
    }

    fun clearAccount(context: Context) {
        preferences(context).edit()
            .remove(KEY_ACCOUNT_NAME)
            .remove(KEY_ACCOUNT_EMAIL)
            .remove(KEY_ACCOUNT_PHOTO)
            .remove(KEY_DEV_MODE)
            .apply()
    }

    fun isDeveloper(context: Context): Boolean {
        val configuredOwner = context.getString(R.string.dev_owner_email).trim()
        return configuredOwner.isNotBlank() &&
            !configuredOwner.contains("example.com", ignoreCase = true) &&
            accountEmail(context).equals(configuredOwner, ignoreCase = true)
    }

    fun developerMode(context: Context): Boolean =
        isDeveloper(context) && preferences(context).getBoolean(KEY_DEV_MODE, false)

    fun setDeveloperMode(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_DEV_MODE, enabled).apply()
    }

    fun reminderSent(context: Context): Boolean =
        preferences(context).getBoolean(KEY_REMINDER_SENT, false)

    fun markReminderSent(context: Context) {
        preferences(context).edit().putBoolean(KEY_REMINDER_SENT, true).apply()
    }
}
