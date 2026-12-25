package com.flaxbytz.newyear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

object NotificationHelper {

    const val CHANNEL_ID = "newyear_celebration"
    const val REMINDER_ID = 1001
    const val FIRST_CELEBRATION_ID = 2000
    const val EXTRA_ACTION = "notice_action"
    const val KEY_REPLY = "notice_reply"

    private const val EXTRA_INDEX = "notice_index"
    private const val EXTRA_NAME = "notice_name"
    private const val EXTRA_YEAR = "notice_year"
    private const val EXTRA_POSTED_AT = "notice_posted_at"
    private const val EXTRA_LINES = "notice_lines"
    private const val EXTRA_REPLIES = "notice_replies"
    private const val EXTRA_HIDDEN = "notice_hidden"
    private const val EXTRA_READ = "notice_read"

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
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newyear)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context, REMINDER_ID))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        notify(context, REMINDER_ID, notification)
    }

    fun writeState(intent: Intent, state: Notices.State): Intent = intent
        .putExtra(EXTRA_INDEX, state.index)
        .putExtra(EXTRA_NAME, state.name)
        .putExtra(EXTRA_YEAR, state.year)
        .putExtra(EXTRA_POSTED_AT, state.postedAt)
        .putStringArrayListExtra(EXTRA_LINES, ArrayList(state.lines))
        .putStringArrayListExtra(EXTRA_REPLIES, ArrayList(state.replies))
        .putStringArrayListExtra(EXTRA_HIDDEN, ArrayList(state.hidden))
        .putExtra(EXTRA_READ, state.read)

    fun readState(intent: Intent): Notices.State? {
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        if (index !in 0 until Notices.COUNT) return null
        return Notices.State(
            index = index,
            name = intent.getStringExtra(EXTRA_NAME).orEmpty(),
            year = intent.getIntExtra(EXTRA_YEAR, 0),
            postedAt = intent.getLongExtra(EXTRA_POSTED_AT, 0L),
            lines = intent.getStringArrayListExtra(EXTRA_LINES).orEmpty(),
            replies = intent.getStringArrayListExtra(EXTRA_REPLIES).orEmpty(),
            hidden = intent.getStringArrayListExtra(EXTRA_HIDDEN).orEmpty().toSet(),
            read = intent.getBooleanExtra(EXTRA_READ, false)
        )
    }

    /** Tampilkan atau perbarui satu notifikasi. [fresh] hanya untuk kiriman pertama. */
    fun showCelebration(context: Context, state: Notices.State, fresh: Boolean = false) {
        if (!hasPermission(context)) return
        val notice = Notices.notice(state.index, state.name, state.year)
        val id = FIRST_CELEBRATION_ID + state.index
        val avatar = avatar(notice.sender, notice.color.toInt())
        val subText = listOfNotNull(
            notice.platform.takeIf { it != notice.sender },
            "Dibaca".takeIf { state.read }
        ).joinToString(" • ")
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newyear)
            .setColor(notice.color.toInt())
            .setContentTitle(notice.sender)
            .setContentText(notice.body)
            .setWhen(state.postedAt)
            .setShowWhen(true)
            .setContentIntent(openApp(context, id))
            .setAutoCancel(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (subText.isNotEmpty()) builder.setSubText(subText)

        if (notice.conversation) {
            val shortcutId = shortcutId(state.index)
            val sender = Person.Builder()
                .setName(notice.sender)
                .setKey(shortcutId)
                .setIcon(IconCompat.createWithBitmap(avatar))
                .build()
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Anda").build())
            notice.groupTitle?.let {
                style.setConversationTitle(it)
                style.setGroupConversation(true)
            }
            style.addMessage(notice.body, state.postedAt, sender)
            // Pengirim null berarti pesan dari pengguna sendiri.
            state.replies.forEachIndexed { number, reply ->
                style.addMessage(reply, state.postedAt + number + 1, null as Person?)
            }
            if (fresh) pushShortcut(context, shortcutId, notice.groupTitle ?: notice.sender, sender, avatar)
            builder.setStyle(style)
                .setShortcutId(shortcutId)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        } else {
            val body = (listOf(notice.body) + state.lines).joinToString("\n")
            builder.setLargeIcon(avatar)
                .setContentText(state.lines.lastOrNull() ?: notice.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        notice.actions.forEachIndexed { position, action ->
            if (action.key !in state.hidden) {
                builder.addAction(button(context, id * 10 + position, state, action))
            }
        }
        notify(context, id, builder.build())
    }

    private fun button(
        context: Context,
        requestCode: Int,
        state: Notices.State,
        action: Notices.Action
    ): NotificationCompat.Action {
        // Membuka aplikasi lain harus lewat Activity: Android 12+ memblokir startActivity dari receiver.
        val target = if (action.kind == Notices.Kind.OPEN) {
            LaunchActivity::class.java
        } else {
            NotificationActionReceiver::class.java
        }
        val intent = writeState(Intent(context, target).putExtra(EXTRA_ACTION, action.key), state)
        // RemoteInput butuh PendingIntent yang bisa diisi sistem.
        val mutability = when {
            action.kind != Notices.Kind.REPLY -> PendingIntent.FLAG_IMMUTABLE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> PendingIntent.FLAG_MUTABLE
            else -> 0
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutability
        val pendingIntent = if (action.kind == Notices.Kind.OPEN) {
            PendingIntent.getActivity(context, requestCode, intent, flags)
        } else {
            PendingIntent.getBroadcast(context, requestCode, intent, flags)
        }
        val builder = NotificationCompat.Action.Builder(0, action.title, pendingIntent)
        if (action.kind == Notices.Kind.REPLY) {
            builder.addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(action.title).build())
                .setAllowGeneratedReplies(false)
        }
        return builder.build()
    }

    private fun openApp(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun shortcutId(index: Int) = "newyear_chat_$index"

    // Shortcut berumur panjang membuat Android 11+ menganggapnya notifikasi percakapan.
    private fun pushShortcut(context: Context, id: String, label: String, person: Person, avatar: Bitmap) {
        runCatching {
            val shortcut = ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(label)
                .setLongLived(true)
                .setPerson(person)
                .setIcon(IconCompat.createWithBitmap(avatar))
                .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }

    /** Buang kontak dari menu tekan-lama ikon aplikasi setelah perayaan. */
    fun removeShortcuts(context: Context) {
        runCatching {
            ShortcutManagerCompat.removeDynamicShortcuts(context, (0 until Notices.COUNT).map(::shortcutId))
        }
    }

    /** Avatar bulat berisi huruf awal pengirim. */
    private fun avatar(label: String, color: Int): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * 0.5f
        paint.typeface = Typeface.DEFAULT_BOLD
        val initial = (label.firstOrNull { it.isLetterOrDigit() } ?: 'N').uppercaseChar().toString()
        canvas.drawText(initial, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        return bitmap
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
            // Notification permission can be revoked after the explicit check.
        }
    }
}
