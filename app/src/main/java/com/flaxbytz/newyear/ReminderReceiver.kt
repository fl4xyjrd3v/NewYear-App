package com.flaxbytz.newyear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REMINDER && !Prefs.reminderSent(context)) {
            if (NotificationHelper.hasPermission(context)) NotificationHelper.showReminder(context)
            Prefs.markReminderSent(context)
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.flaxbytz.newyear.ACTION_REMINDER"
    }
}
