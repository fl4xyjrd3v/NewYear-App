package com.flaxbytz.newyear

import java.security.MessageDigest

/** Akun yang boleh memakai Fitur Developer. Dipakai Android dan desktop. */
object DeveloperAccounts {

    /** Developer tetap selain pemilik, ditulis sebagai SHA-256 email. */
    private val builtInHashes = setOf(
        "b146e6f034521106ceeafe443b310f998f473ea9feec046956be0a1cd0c5dc3d",
    )

    /** SHA-256 dari email huruf kecil; rumus yang sama dipakai script Gradle. */
    fun hash(email: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(email.trim().lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }

    /**
     * [hashes] berasal dari secret DEVELOPER_EMAILS, dipisah koma. [ownerEmail] dan akun di
     * [builtInHashes] selalu developer.
     */
    fun isDeveloper(email: String?, ownerEmail: String, hashes: String): Boolean {
        val account = email?.trim().orEmpty()
        if (account.isEmpty()) return false
        if (account.equals(ownerEmail.trim(), ignoreCase = true)) return true
        val accountHash = hash(account)
        return accountHash in builtInHashes || accountHash in hashes.split(',')
    }
}
