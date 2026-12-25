package com.flaxbytz.newyear

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REMINDER -> onReminder(context, intent)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> ReminderScheduler.rearm(context)
        }
    }

    private fun onReminder(context: Context, intent: Intent) {
        if (!Prefs.hasAccount(context)) return
        val year = intent.getIntExtra(EXTRA_YEAR, NewYearClock.upcomingYear(System.currentTimeMillis()))
        // Alarm tidak tepat bisa datang terlambat; "2 menit lagi" tidak berlaku lagi setelah tengah malam.
        val late = System.currentTimeMillis() > NewYearClock.startOf(year).toEpochMilli() + LATE_LIMIT_MILLIS
        if (!late) ReminderScheduler.remind(context, year)
        ReminderScheduler.scheduleYear(context, year + 1)
    }

    companion object {
        const val ACTION_REMINDER = "com.flaxbytz.newyear.ACTION_REMINDER"
        const val EXTRA_YEAR = "com.flaxbytz.newyear.YEAR"
        private const val LATE_LIMIT_MILLIS = 300_000L
    }
}
