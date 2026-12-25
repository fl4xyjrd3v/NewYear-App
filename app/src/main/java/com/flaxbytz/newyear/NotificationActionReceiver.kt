package com.flaxbytz.newyear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.app.RemoteInput

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val state = NotificationHelper.readState(intent) ?: return
        val key = intent.getStringExtra(NotificationHelper.EXTRA_ACTION) ?: return
        val reply = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(NotificationHelper.KEY_REPLY)?.toString().orEmpty()

        val next = Notices.press(state, key, reply)
        if (next == null) {
            NotificationHelper.cancel(context, state.index)
            return
        }
        NotificationHelper.showCelebration(context, next)
        when (key) {
            "android_close" -> MainActivity.requestClose()
            "android_update" -> blinkTorch(context)
        }
    }

    /** Kedip cepat 10 detik, tetap di bawah 3 kedipan per detik demi keamanan epilepsi fotosensitif. */
    private fun blinkTorch(context: Context) {
        val pending = goAsync()
        val torch = sharedTorch ?: Torch(context.applicationContext, handler).also { sharedTorch = it }
        torch.blink(UPDATE_BLINK_MILLIS, Torch.FAST_BLINK_MILLIS)
        handler.postDelayed({
            torch.stop()
            pending.finish()
        }, UPDATE_BLINK_MILLIS)
    }

    private companion object {
        const val UPDATE_BLINK_MILLIS = 10_000L
        val handler = Handler(Looper.getMainLooper())
        var sharedTorch: Torch? = null
    }
}
