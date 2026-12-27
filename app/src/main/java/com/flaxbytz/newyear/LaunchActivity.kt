package com.flaxbytz.newyear

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/** Activity transparan untuk tombol notifikasi yang membuka aplikasi lain. */
class LaunchActivity : Activity() {

    private class Target(val url: String, vararg val packages: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        finish()
    }

    private fun handle(intent: Intent) {
        val state = NotificationHelper.readState(intent) ?: return
        val key = intent.getStringExtra(NotificationHelper.EXTRA_ACTION) ?: return
        val target = TARGETS[key] ?: return
        Notices.press(state, key)?.let { NotificationHelper.showCelebration(this, it) }
        open(target)
    }

    // Coba aplikasinya dulu; bila tidak terpasang, buka lewat browser.
    private fun open(target: Target) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(target.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = target.packages.any { app ->
            runCatching { startActivity(Intent(view).setPackage(app)) }.isSuccess
        }
        if (!opened) runCatching { startActivity(view) }
    }

    private companion object {
        const val INSTAGRAM_URL = "https://www.instagram.com/reel/DhUmv1jtl8u"
        const val TIKTOK_URL = "https://www.tiktok.com/@cymdrak/video/7722050536211516679"
        const val YOUTUBE_URL = "https://youtu.be/JJczhZL8KuU"
        const val SPOTIFY_URL = "  https://open.spotify.com/track/3lyNwsohK73iKsGWHLFtMp"
        const val SHOPEE_URL = "https://id.shp.ee/7T9nCmQi"
        const val ROBLOX_FISCH_URL = "https://www.roblox.com/games/16732694052"

        val TARGETS = mapOf(
            "tt_interested" to Target(TIKTOK_URL, "com.ss.android.ugc.trill", "com.zhiliaoapp.musically"),
            "ig_reels" to Target(INSTAGRAM_URL, "com.instagram.android"),
            "yt_watch" to Target(YOUTUBE_URL, "com.google.android.youtube"),
            "sp_replay" to Target(SPOTIFY_URL, "com.spotify.music"),
            "rb_claim" to Target(ROBLOX_FISCH_URL, "com.roblox.client"),
            "sh_checkout" to Target(SHOPEE_URL, "com.shopee.id")
        )
    }
}
