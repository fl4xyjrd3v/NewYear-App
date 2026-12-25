package com.flaxbytz.newyear

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Menentukan tahun baru yang sedang dituju, sehingga aplikasi berjalan lagi setiap akhir tahun. */
object NewYearClock {

    fun startOf(year: Int, zone: ZoneId = ZoneId.systemDefault()): Instant =
        LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant()

    /** Tahun dari 1 Januari yang belum lewat pada [epochMillis]. */
    fun upcomingYear(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        Instant.ofEpochMilli(epochMillis).atZone(zone).year + 1

    /**
     * Tahun yang dituju pada [now]. Sepanjang 1 Januari hasilnya tahun berjalan (hitung maju),
     * kecuali perayaan tahun itu sudah ditutup pengguna ([finishedYear]). Selain itu tahun depan.
     */
    fun targetYear(now: Instant, finishedYear: Int = 0, zone: ZoneId = ZoneId.systemDefault()): Int {
        val today = now.atZone(zone).toLocalDate()
        return if (today.dayOfYear == 1 && today.year != finishedYear) today.year else today.year + 1
    }
}
