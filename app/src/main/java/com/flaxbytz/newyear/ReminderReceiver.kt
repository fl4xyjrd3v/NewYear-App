package com.flaxbytz.newyear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMINDER) return
        val year = intent.getIntExtra(EXTRA_YEAR, NewYearClock.targetYear(Instant.now()))
        if (Prefs.reminderSent(context, year)) return
        if (NotificationHelper.hasPermission(context)) NotificationHelper.showReminder(context, year)
        Prefs.markReminderSent(context, year)
    }

    companion object {
        const val ACTION_REMINDER = "com.flaxbytz.newyear.ACTION_REMINDER"
        const val EXTRA_YEAR = "com.flaxbytz.newyear.YEAR"
    }
}
