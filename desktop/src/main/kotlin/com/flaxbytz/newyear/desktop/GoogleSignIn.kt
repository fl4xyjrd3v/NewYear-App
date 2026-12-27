package com.flaxbytz.newyear.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Login Google untuk aplikasi desktop: dibuka di browser pengguna, hasilnya kembali ke
 * 127.0.0.1, dengan PKCE. ID token hanya dibaca untuk nama, email, dan foto lalu dibuang.
 */
internal class GoogleSignIn(private val clientId: String, private val clientSecret: String) {

    @Volatile
    private var server: ServerSocket? = null

    fun cancel() {
        runCatching { server?.close() }
    }

    /** Memblokir sampai browser kembali atau lima menit berlalu. */
    fun signIn(openBrowser: (String) -> Unit): Account {
        val verifier = randomToken(48)
        val state = randomToken(16)
        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { listener ->
            server = listener
            listener.soTimeout = 300_000
            val redirect = "http://127.0.0.1:${listener.localPort}"
            openBrowser(authorizationUrl(redirect, verifier, state))
            var code: String? = null
            while (code == null) {
                code = listener.accept().use { receive(it, state) }
            }
            return exchange(code, verifier, redirect)
        }
    }

    fun authorizationUrl(redirect: String, verifier: String, state: String): String =
        "https://accounts.google.com/o/oauth2/v2/auth?" + form(
            "client_id" to clientId,
            "redirect_uri" to redirect,
            "response_type" to "code",
            "scope" to "openid email profile",
            "code_challenge" to challenge(verifier),
            "code_challenge_method" to "S256",
            "state" to state,
            "prompt" to "select_account",
        )

    /** Null untuk permintaan lain (favicon, koneksi kosong); pengecualian bila login ditolak. */
    private fun receive(socket: Socket, state: String): String? {
        val request = runCatching {
            socket.soTimeout = 10_000
            socket.getInputStream().bufferedReader().readLine()
        }.getOrNull() ?: return null
        val query = parseQuery(request)
        val matches = query["state"] == state
        val code = query["code"]?.takeIf { matches }
        val error = query["error"]?.takeIf { matches }
        val message = when {
            code != null -> "Login berhasil. Silakan kembali ke aplikasi NewYear."
            error != null -> "Login dibatalkan. Silakan kembali ke aplikasi NewYear."
            else -> "Tidak ada yang bisa ditampilkan."
        }
        runCatching {
            val body = "<!doctype html><meta charset=\"utf-8\"><title>NewYear</title><p>$message</p>"
                .toByteArray()
            val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().apply {
                write(header.toByteArray())
                write(body)
                flush()
            }
        }
        if (error != null) error("Google menolak login: $error")
        return code
    }

    private fun exchange(code: String, verifier: String, redirect: String): Account {
        val connection = URI("https://oauth2.googleapis.com/token").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = form(
                "client_id" to clientId,
                "client_secret" to clientSecret,
                "code" to code,
                "code_verifier" to verifier,
                "grant_type" to "authorization_code",
                "redirect_uri" to redirect,
            )
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            check(status == 200) { "Token ditolak Google (HTTP $status)" }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val token = Json.parseToJsonElement(response).jsonObject.text("id_token")
            return accountFrom(token, clientId)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private fun randomToken(bytes: Int): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(ByteArray(bytes).also(SecureRandom()::nextBytes))

        fun challenge(verifier: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

        private fun form(vararg values: Pair<String, String>): String =
            values.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }

        /** Ambil parameter dari baris pertama permintaan HTTP, mis. "GET /?code=x HTTP/1.1". */
        fun parseQuery(requestLine: String): Map<String, String> =
            requestLine.split(' ').getOrNull(1).orEmpty().substringAfter('?', "").split('&')
                .filter { '=' in it }
                .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

        /**
         * Token diterima langsung dari Google lewat TLS pada pertukaran kode, jadi tanda tangannya
         * tidak diperiksa lagi; audiensnya tetap dicocokkan.
         */
        fun accountFrom(idToken: String, clientId: String): Account {
            val payload = String(Base64.getUrlDecoder().decode(idToken.split('.')[1]), Charsets.UTF_8)
            val claims = Json.parseToJsonElement(payload).jsonObject
            check(claims.text("aud") == clientId) { "ID token bukan untuk aplikasi ini" }
            val email = claims.text("email")
            check(email.isNotBlank() && claims.text("email_verified") != "false") { "Email tidak terverifikasi" }
            return Account(claims.text("name").ifBlank { email.substringBefore('@') }, email, claims.text("picture"))
        }

        private fun JsonObject.text(key: String): String = get(key)?.jsonPrimitive?.content.orEmpty()
    }
}
