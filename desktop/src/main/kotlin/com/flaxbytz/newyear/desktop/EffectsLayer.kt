package com.flaxbytz.newyear.desktop

import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.DisplayMetrics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import com.flaxbytz.newyear.CelebrationFxView
import com.flaxbytz.newyear.FireworksView
import com.flaxbytz.newyear.R

private fun sharedDrawable(id: Int): Drawable? = when (id) {
    R.drawable.fx_duck_body -> Drawable("fx_duck_body")
    R.drawable.fx_duck_wing -> Drawable("fx_duck_wing")
    R.drawable.fx_teapot_body -> Drawable("fx_teapot_body")
    else -> null
}

/** Menjalankan view efek milik Android di atas satu Canvas Compose. Tidak menerima sentuhan. */
@Composable
internal fun EffectsLayer(fireworksRun: EffectRun?, fxRun: EffectRun?) {
    if (fireworksRun == null && fxRun == null) return
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Layar desktop jauh lebih besar dari ponsel, jadi ukuran partikel naik mengikuti tinggi window.
        val scale = density * (maxHeight.value / 720f).coerceIn(1f, 1.6f)
        val fireworks = remember(fireworksRun) {
            fireworksRun?.let { run ->
                FireworksView(effectContext(scale)).also { it.start(SystemClock.elapsedRealtime() - run.startedAt) }
            }
        }
        val fx = remember(fxRun) {
            fxRun?.let { run ->
                CelebrationFxView(effectContext(scale)).also {
                    it.start(SystemClock.elapsedRealtime() - run.startedAt, run.year)
                }
            }
        }
        var frame by remember { mutableStateOf(0L) }
        LaunchedEffect(Unit) {
            while (true) withFrameNanos { frame = it }
        }
        Canvas(Modifier.fillMaxSize()) {
            // Membaca frame di sini membuat Canvas digambar ulang setiap frame.
            if (frame >= 0L) {
                drawIntoCanvas { canvas ->
                    val target = android.graphics.Canvas(canvas)
                    val width = size.width.toInt()
                    val height = size.height.toInt()
                    // Lapisan tambahan di belakang kembang api, sama seperti di Android.
                    fx?.dispatchDraw(target, width, height)
                    fireworks?.dispatchDraw(target, width, height)
                }
            }
        }
    }
}

private fun effectContext(scale: Float) = Context(Resources(DisplayMetrics(scale)), ::sharedDrawable)
