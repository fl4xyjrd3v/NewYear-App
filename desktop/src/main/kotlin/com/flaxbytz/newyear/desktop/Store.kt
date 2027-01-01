package com.flaxbytz.newyear.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

internal data class Account(val name: String, val email: String, val photoUrl: String)

/** Padanan Prefs Android, disimpan sebagai berkas properties di folder konfigurasi pengguna. */
internal class Store(val directory: File = defaultDirectory()) {

    private val file = File(directory, "settings.properties")
    private val values = Properties().also { properties ->
        if (file.isFile) runCatching { file.inputStream().use(properties::load) }
    }

    val account: Account?
        get() = text(EMAIL).takeIf { it.isNotBlank() }?.let { Account(text(NAME), it, text(PHOTO)) }

    fun saveAccount(account: Account) = edit {
        setProperty(NAME, account.name)
        setProperty(EMAIL, account.email)
        setProperty(PHOTO, account.photoUrl)
    }

    fun clearAccount() = edit {
        remove(NAME)
        remove(EMAIL)
        remove(PHOTO)
        remove(DEV_MODE)
    }

    var developerMode: Boolean
        get() = text(DEV_MODE).toBoolean()
        set(value) = edit { setProperty(DEV_MODE, value.toString()) }

    // Semua penanda disimpan per tahun supaya berlaku lagi pada akhir tahun berikutnya.
    var reminderYear: Int
        get() = number(REMINDER_YEAR)
        set(value) = edit { setProperty(REMINDER_YEAR, value.toString()) }

    var celebratedYear: Int
        get() = number(CELEBRATED_YEAR)
        set(value) = edit { setProperty(CELEBRATED_YEAR, value.toString()) }

    // Mode Developer punya penanda sendiri, supaya uji coba tidak menyentuh status asli.
    var finishedYear: Int
        get() = number(finishedKey())
        set(value) = edit { setProperty(finishedKey(), value.toString()) }

    private fun finishedKey() = if (developerMode) DEV_FINISHED_YEAR else FINISHED_YEAR

    private fun text(key: String): String = values.getProperty(key).orEmpty()

    private fun number(key: String): Int = text(key).toIntOrNull() ?: 0

    /** Tulis ke berkas sementara lalu ganti, supaya tidak rusak bila aplikasi mati di tengah jalan. */
    private fun edit(change: Properties.() -> Unit) {
        values.change()
        runCatching {
            directory.mkdirs()
            val temporary = File(directory, "settings.tmp")
            temporary.outputStream().use { values.store(it, null) }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val NAME = "account_name"
        const val EMAIL = "account_email"
        const val PHOTO = "account_photo"
        const val DEV_MODE = "developer_mode"
        const val REMINDER_YEAR = "reminder_year"
        const val CELEBRATED_YEAR = "celebrated_year"
        const val FINISHED_YEAR = "finished_year"
        const val DEV_FINISHED_YEAR = "developer_finished_year"

        fun defaultDirectory(): File {
            val appData = System.getenv("APPDATA")
            if (isWindows && !appData.isNullOrBlank()) return File(appData, "NewYear")
            val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                ?: File(System.getProperty("user.home"), ".config").path
            return File(config, "newyear")
        }
    }
}
