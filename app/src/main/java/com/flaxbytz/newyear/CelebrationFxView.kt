package com.flaxbytz.newyear

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View

/** Lama perayaan: semua efek dimulai pukul 00:00:00 dan selesai tepat pada detik ke-30. */
internal const val CELEBRATION_MILLIS = 30_000L
internal const val CELEBRATION_SECONDS = CELEBRATION_MILLIS / 1_000f

/** Opasitas lapisan efek: penuh sampai detik terakhir, lalu memudar habis pada detik ke-30. */
internal fun celebrationAlpha(t: Float): Int = ((CELEBRATION_SECONDS - t).coerceIn(0f, 1f) * 255f).toInt()

/**
 * Satu efek perayaan. Waktu dihitung dalam detik sejak 00:00:00, sehingga semua efek
 * tetap sinkron walaupun layar sempat tidak digambar.
 */
internal interface FxEffect {
    /** Buang sisa partikel sebelum perayaan diulang dari awal. */
    fun reset() {}

    fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float)
}

/** Partikel yang dipakai ulang supaya tidak ada alokasi per frame. */
internal class Particle {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var age = 0f
    var life = 0f
    var size = 0f
    var color = 0
    val alive: Boolean get() = age < life
}

internal class ParticlePool(capacity: Int) {
    val items = Array(capacity) { Particle() }
    private var cursor = 0

    /** Slot berikutnya; partikel tertua ditimpa bila penuh. */
    fun next(): Particle {
        val particle = items[cursor]
        cursor = (cursor + 1) % items.size
        particle.age = 0f
        return particle
    }

    fun clear() {
        items.forEach { it.life = 0f }
        cursor = 0
    }
}

/** Lapisan efek tambahan di belakang kembang api. Tidak menerima sentuhan. */
class CelebrationFxView(context: Context) : View(context) {

    private val toasts = ToastSwarmEffect(resources.displayMetrics)

    // Offset bertahap mencegah seluruh efek mulai dan menginisialisasi aset pada frame pertama.
    private val effects: List<Pair<Long, FxEffect>> = listOf(
        0L to AuroraEffect(resources.displayMetrics),
        350L to GoldenShowerEffect(resources.displayMetrics),
        700L to RibbonStormEffect(resources.displayMetrics),
        1_050L to BalloonEffect(resources.displayMetrics),
        1_400L to DuckEffect(context),
        1_750L to TeapotEffect(context),
        2_100L to toasts
    )

    private var running = false
    private var startedAt = 0L
    private var lastFrameAt = 0L

    /** Mulai perayaan tahun [year]; [ageMillis] adalah waktu yang sudah lewat sejak 00:00:00. */
    fun start(ageMillis: Long, year: Int) {
        effects.forEach { it.second.reset() }
        toasts.year = year
        val now = SystemClock.uptimeMillis()
        startedAt = now - ageMillis
        lastFrameAt = now
        running = true
        visibility = VISIBLE
        postInvalidateOnAnimation()
    }

    fun stop() {
        running = false
        effects.forEach { it.second.reset() }
        visibility = GONE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!running) return
        if (width == 0 || height == 0) {
            postInvalidateOnAnimation()
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameAt) / 1_000f).coerceIn(0f, 0.05f)
        lastFrameAt = now
        val t = (now - startedAt) / 1_000f
        if (t >= CELEBRATION_SECONDS) {
            stop()
            return
        }
        val alpha = celebrationAlpha(t)
        val layer = if (alpha < 255) {
            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), alpha)
        } else {
            canvas.save()
        }
        effects.forEach { (startAt, effect) ->
            val effectAge = t - startAt / 1_000f
            if (effectAge >= 0f) effect.draw(canvas, width.toFloat(), height.toFloat(), effectAge, dt)
        }
        canvas.restoreToCount(layer)
        postInvalidateOnAnimation()
    }
}
