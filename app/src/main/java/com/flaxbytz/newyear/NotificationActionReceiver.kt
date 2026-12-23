package com.flaxbytz.newyear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.Instant

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val index = intent.getIntExtra(NotificationHelper.EXTRA_INDEX, -1)
        if (index !in 0..10) return
        val name = intent.getStringExtra(NotificationHelper.EXTRA_NAME).orEmpty()
        val year = intent.getIntExtra(
            NotificationHelper.EXTRA_YEAR,
            NewYearClock.targetYear(Instant.now())
        )
        val action = intent.getStringExtra(NotificationHelper.EXTRA_ACTION).orEmpty()
        val previousBody = intent.getStringExtra(NotificationHelper.EXTRA_BODY).orEmpty()
        val hidden = intent.getStringArrayListExtra(NotificationHelper.EXTRA_HIDDEN_ACTIONS)
            .orEmpty().toMutableSet()
        val notice = NotificationHelper.notice(index, name, year)
        val currentBody = previousBody.ifBlank { notice.body }

        when (action) {
            "ms_no_bloatware", "ms_free_windows" -> {
                hidden += action
                val suffix = if (action == "ms_no_bloatware") "wtf" else "nah"
                NotificationHelper.showCelebration(context, index, name, year, "$currentBody\n$suffix", hidden)
            }
            "wa_gaje" -> NotificationHelper.cancel(context, index)
            "wa_yaya" -> {
                hidden += "wa_gaje"
                hidden += "wa_yaya"
                NotificationHelper.showCelebration(context, index, name, year, "360°C", hidden)
            }
            "tt_not_interested", "fb_reject" -> NotificationHelper.cancel(context, index)
            "tt_interested" -> open(context, "https://www.tiktok.com/", index)
            "fb_accept" -> open(context, "https://www.facebook.com/", index)
            "android_close" -> {
                NotificationHelper.cancel(context, index)
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_CLOSE_APP, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
            "android_flash" -> {
                NotificationHelper.cancel(context, index)
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_FLASHLIGHT, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        }
    }

    private fun open(context: Context, url: String, index: Int) {
        NotificationHelper.cancel(context, index)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
