package com.flaxbytz.newyear

/** Akun yang boleh memakai Fitur Developer. Dipakai Android dan desktop. */
object DeveloperAccounts {

    /** Tambah atau hapus developer di sini. */
    private val emails = listOf(
        "syaamilmaulana2755@gmail.com",
        "robloxcatcraft35@gmail.com",
    )

    fun isDeveloper(email: String?): Boolean {
        val account = email?.trim().orEmpty()
        return emails.any { it.equals(account, ignoreCase = true) }
    }
}
