package com.flaxbytz.newyear

import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** Waktu internet berketelitian milidetik lewat SNTP, dengan cadangan header HTTP Date. */
object ServerTime {

    /** [epochMillis] berlaku pada saat SystemClock.elapsedRealtime() bernilai [elapsedMillis]. */
    data class Sample(val epochMillis: Long, val elapsedMillis: Long)

    private const val NTP_HOST = "time.google.com"
    private const val NTP_PORT = 123
    private const val NTP_TO_UNIX_SECONDS = 2_208_988_800L

    fun fetch(): Sample? = fromNtp() ?: fromHttp()

    private fun fromNtp(): Sample? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = 3_000
            socket.connect(InetAddress.getByName(NTP_HOST), NTP_PORT)
            val buffer = ByteArray(48)
            buffer[0] = 0x1B // versi 3, mode klien
            val sentAt = SystemClock.elapsedRealtime()
            socket.send(DatagramPacket(buffer, buffer.size))
            socket.receive(DatagramPacket(buffer, buffer.size))
            val receivedAt = SystemClock.elapsedRealtime()
            val mode = buffer[0].toInt() and 0x07
            val stratum = buffer[1].toInt() and 0xFF
            check(mode == 4 && stratum in 1..15)
            val serverReceived = ntpMillis(buffer, 32)
            val serverSent = ntpMillis(buffer, 40)
            val networkDelay = (receivedAt - sentAt) - (serverSent - serverReceived)
            Sample(serverSent + networkDelay / 2, receivedAt)
        }
    }.getOrNull()

    /** Cap waktu NTP 64 bit menjadi epoch milidetik, termasuk era setelah 2036. */
    fun ntpMillis(buffer: ByteArray, offset: Int): Long {
        fun uint32(at: Int): Long =
            (0 until 4).fold(0L) { value, i -> (value shl 8) or (buffer[at + i].toLong() and 0xFF) }

        var seconds = uint32(offset)
        if (seconds < 0x80000000L) seconds += 0x100000000L
        val fraction = uint32(offset + 4)
        return (seconds - NTP_TO_UNIX_SECONDS) * 1_000L + (fraction * 1_000L shr 32)
    }

    // Jaringan yang memblokir UDP 123 masih bisa memakai ini. Header hanya berketelitian detik,
    // jadi ditambah rata-rata setengah detik dan setengah waktu tempuh.
    private fun fromHttp(): Sample? {
        val connection = URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.connect()
            val sentAt = SystemClock.elapsedRealtime()
            if (connection.responseCode !in 200..399) return null
            val receivedAt = SystemClock.elapsedRealtime()
            val date = connection.getHeaderFieldDate("Date", -1L)
            if (date <= 0L) null else Sample(date + 500L + (receivedAt - sentAt) / 2, receivedAt)
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
