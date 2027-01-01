package com.flaxbytz.newyear

import android.content.Context
import androidx.preference.PreferenceManager

object Prefs {
    private const val KEY_ACCOUNT_EMAIL = "google_account_email"
    private const val KEY_ACCOUNT_NAME = "google_account_name"
    private const val KEY_ACCOUNT_PHOTO = "google_account_photo"
    private const val KEY_DEV_MODE = "developer_mode"
    private const val KEY_REMINDER_YEAR = "new_year_reminder_year"
    private const val KEY_CELEBRATED_YEAR = "new_year_celebrated_year"
    private const val KEY_FINISHED_YEAR = "new_year_finished_year"
    private const val KEY_DEV_FINISHED_YEAR = "developer_finished_year"
    private const val KEY_VIDEO_URI = "video_uri"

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

    fun isDeveloper(context: Context): Boolean = DeveloperAccounts.isDeveloper(accountEmail(context))

    fun developerMode(context: Context): Boolean =
        isDeveloper(context) && preferences(context).getBoolean(KEY_DEV_MODE, false)

    fun setDeveloperMode(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_DEV_MODE, enabled).apply()
    }

    /** File video pilihan pengguna; kosong berarti memakai YouTube. */
    fun videoUri(context: Context): String =
        preferences(context).getString(KEY_VIDEO_URI, "").orEmpty()

    fun setVideoUri(context: Context, uri: String) {
        preferences(context).edit().putString(KEY_VIDEO_URI, uri).apply()
    }

    // Semua penanda disimpan per tahun supaya berlaku lagi pada akhir tahun berikutnya.
    fun reminderSent(context: Context, year: Int): Boolean =
        preferences(context).getInt(KEY_REMINDER_YEAR, 0) == year

    fun markReminderSent(context: Context, year: Int) {
        preferences(context).edit().putInt(KEY_REMINDER_YEAR, year).apply()
    }

    /** Tahun yang perayaannya sudah tampil di perangkat ini. */
    fun celebratedYear(context: Context): Int = preferences(context).getInt(KEY_CELEBRATED_YEAR, 0)

    fun setCelebratedYear(context: Context, year: Int) {
        preferences(context).edit().putInt(KEY_CELEBRATED_YEAR, year).apply()
    }

    /** Tahun yang sudah ditutup pengguna dengan tombol "Oke"; hitung mundur pindah ke tahun depan. */
    fun finishedYear(context: Context): Int = preferences(context).getInt(finishedKey(context), 0)

    fun setFinishedYear(context: Context, year: Int) {
        preferences(context).edit().putInt(finishedKey(context), year).apply()
    }

    // Mode Developer punya penanda sendiri, supaya uji coba tidak menyentuh status asli.
    private fun finishedKey(context: Context) =
        if (developerMode(context)) KEY_DEV_FINISHED_YEAR else KEY_FINISHED_YEAR
}
