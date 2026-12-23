package com.flaxbytz.newyear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationHelper {

    const val CHANNEL_ID = "newyear_celebration"
    const val REMINDER_ID = 1001
    const val FIRST_CELEBRATION_ID = 2000
    const val EXTRA_INDEX = "notice_index"
    const val EXTRA_YEAR = "notice_year"
    const val EXTRA_NAME = "notice_name"
    const val EXTRA_ACTION = "notice_action"
    const val EXTRA_BODY = "notice_body"
    const val EXTRA_HIDDEN_ACTIONS = "notice_hidden_actions"

    data class ActionSpec(val key: String, val title: String)
    data class Notice(val title: String, val body: String, val actions: List<ActionSpec> = emptyList())

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    fun showReminder(context: Context, year: Int) {
        if (!hasPermission(context)) return
        val text = context.getString(R.string.reminder_text, year)
        val openApp = PendingIntent.getActivity(
            context,
            REMINDER_ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newyear)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        notify(context, REMINDER_ID, notification)
    }

    val celebrationNotices: List<Int> = (0..10).toList()

    fun showCelebration(
        context: Context,
        index: Int,
        name: String,
        year: Int,
        bodyOverride: String = "",
        hiddenActions: Set<String> = emptySet()
    ) {
        if (!hasPermission(context)) return
        val notice = notice(index, name, year)
        val id = FIRST_CELEBRATION_ID + index
        val body = bodyOverride.ifBlank { notice.body }
        val openApp = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newyear)
            .setContentTitle(notice.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        notice.actions.filterNot { it.key in hiddenActions }.forEachIndexed { actionIndex, action ->
            builder.addAction(
                0,
                action.title,
                actionPendingIntent(context, id, index, name, year, action, bodyOverride, hiddenActions, actionIndex)
            )
        }
        notify(context, id, builder.build())
    }

    fun notice(index: Int, name: String, year: Int): Notice = when (index) {
        0 -> Notice("NewYear", "SELAMAT TAHUN BARU $year 🎆🎆\nSemoga menjadi lebih baik… aamiin")
        1 -> Notice("Google", "$name, Selamat Tahun Baru $year 🎊\nYa ya ya…")
        2 -> Notice(
            "Microsoft",
            "Halo $name",
            listOf(ActionSpec("ms_no_bloatware", "No bloatware"), ActionSpec("ms_free_windows", "Free Windows"))
        )
        3 -> Notice(
            "WhatsApp",
            "360 pesan tak terlupakan 🙂",
            listOf(ActionSpec("wa_gaje", "Gaje"), ActionSpec("wa_yaya", "Yaya"))
        )
        4 -> Notice(
            "TikTok",
            "LIVE Baru! Tahun baru guys… 🥳",
            listOf(ActionSpec("tt_interested", "Tertarik"), ActionSpec("tt_not_interested", "Tidak tertarik"))
        )
        5 -> Notice("Instagram", "${year - 2}, ${year - 1} memposting 720 reels\nLihat reels masa lalu!")
        6 -> Notice(
            "Facebook",
            "$year meminta pertemanan Anda untuk tahun ini",
            listOf(ActionSpec("fb_accept", "Terima"), ActionSpec("fb_reject", "Tolak"))
        )
        7 -> Notice("X", "Tahun baru ngapain guys? $year jadi terbaik atau malah bobrok???")
        8 -> Notice("Threads", "Ga nyangka tahun baru aja. Moga Wowo tambah sukses 😊😊…")
        9 -> Notice(
            "Android",
            "Kompatibilitas aplikasi: beberapa aplikasi mungkin perlu diperbarui.",
            listOf(ActionSpec("android_close", "Tutup proses"), ActionSpec("android_flash", "Update proses"))
        )
        else -> Notice("NewYear", "Terima kasih sudah merayakan bersama kami. Selamat Tahun Baru! 🎉")
    }

    private fun actionPendingIntent(
        context: Context,
        notificationId: Int,
        index: Int,
        name: String,
        year: Int,
        action: ActionSpec,
        bodyOverride: String,
        hiddenActions: Set<String>,
        actionIndex: Int
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_NAME, name)
            .putExtra(EXTRA_YEAR, year)
            .putExtra(EXTRA_ACTION, action.key)
            .putExtra(EXTRA_BODY, bodyOverride)
            .putStringArrayListExtra(EXTRA_HIDDEN_ACTIONS, ArrayList(hiddenActions))
        val requestCode = notificationId * 10 + actionIndex
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun cancel(context: Context, index: Int) {
        NotificationManagerCompat.from(context).cancel(FIRST_CELEBRATION_ID + index)
    }

    private fun notify(context: Context, id: Int, notification: android.app.Notification) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission can be revoked between the check and the notification call.
        }
    }
}
