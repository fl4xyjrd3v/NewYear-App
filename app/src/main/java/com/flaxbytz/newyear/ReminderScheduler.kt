package com.flaxbytz.newyear

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

object ReminderScheduler {

    private const val REQUEST_CODE = 1701
    private const val LEAD_MILLIS = 120_000L

    fun canSchedule(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun triggerAt(year: Int): Long = NewYearClock.startOf(year).toEpochMilli() - LEAD_MILLIS

    /** Dipakai saat app terbuka: waktu server membuat alarm tepat walau jam HP meleset. */
    fun scheduleFromServerTime(context: Context, serverEpochMillis: Long) {
        val year = NewYearClock.upcomingYear(serverEpochMillis)
        val delay = triggerAt(year) - serverEpochMillis
        if (delay <= 0L) return
        set(context, year, AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay)
    }

    /** Pasang alarm untuk 1 Januari [year] memakai jam HP. */
    fun scheduleYear(context: Context, year: Int) {
        set(context, year, AlarmManager.RTC_WAKEUP, triggerAt(year))
    }

    /** Pasang ulang setelah restart, update app, atau perubahan jam, saat waktu server belum ada. */
    fun rearm(context: Context) {
        if (!Prefs.hasAccount(context) || Prefs.developerMode(context)) return
        val now = System.currentTimeMillis()
        val year = NewYearClock.upcomingYear(now)
        if (now >= triggerAt(year)) {
            // HP baru menyala di antara 23:58 dan 00:00.
            remind(context, year)
            scheduleYear(context, year + 1)
        } else {
            scheduleYear(context, year)
        }
    }

    fun remind(context: Context, year: Int) {
        if (Prefs.reminderSent(context, year) || !NotificationHelper.hasPermission(context)) return
        NotificationHelper.showReminder(context, year)
        Prefs.markReminderSent(context, year)
    }

    private fun set(context: Context, year: Int, type: Int, at: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_REMINDER)
                .putExtra(ReminderReceiver.EXTRA_YEAR, year),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching {
            if (canSchedule(context)) {
                alarmManager.setExactAndAllowWhileIdle(type, at, pendingIntent)
            } else {
                // Tanpa izin alarm tepat: tetap dipasang, tetapi bisa terlambat.
                alarmManager.setAndAllowWhileIdle(type, at, pendingIntent)
            }
        }
    }

    fun cancel(context: Context) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_REMINDER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent)
        pendingIntent.cancel()
    }
}
