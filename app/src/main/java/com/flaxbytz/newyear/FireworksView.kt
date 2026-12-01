package com.flaxbytz.newyear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class FireworksView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var startedAt: Long? = null
    private val colors = intArrayOf(
        0xFFFFD166.toInt(), 0xFFFF6B6B.toInt(), 0xFF70E1CF.toInt(),
        0xFFB28DFF.toInt(), 0xFFFF8FC7.toInt(), 0xFFFFFFFF.toInt()
    )

    fun start() {
        startedAt = SystemClock.uptimeMillis()
        visibility = VISIBLE
        invalidate()
    }

    fun stop() {
        startedAt = null
        visibility = GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val start = startedAt ?: return
        val ageSeconds = (SystemClock.uptimeMillis() - start) / 1_000f
        if (ageSeconds > 25f) {
            stop()
            return
        }

        val centers = arrayOf(
            0.18f to 0.24f, 0.78f to 0.20f, 0.48f to 0.38f,
            0.26f to 0.58f, 0.83f to 0.55f, 0.58f to 0.72f
        )
        centers.forEachIndexed { burstIndex, (xFraction, yFraction) ->
            val burstAge = (ageSeconds - burstIndex * 0.62f).mod(2.8f)
            if (ageSeconds < burstIndex * 0.62f || burstAge > 1.8f) return@forEachIndexed
            val progress = burstAge / 1.8f
            val radius = 14f + progress * (42f + (burstIndex % 3) * 8f)
            val alpha = ((1f - progress) * 220).toInt().coerceIn(0, 220)
            val color = colors[burstIndex % colors.size]
            val cx = width * xFraction
            val cy = height * yFraction
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.3f
            paint.color = (color and 0x00FFFFFF) or (alpha shl 24)
            repeat(18) { ray ->
                val angle = (Math.PI * 2.0 * ray / 18.0) + burstIndex
                val inner = radius * 0.25f
                val outer = radius + if (ray % 3 == 0) 8f else 0f
                canvas.drawLine(
                    cx + cos(angle).toFloat() * inner,
                    cy + sin(angle).toFloat() * inner,
                    cx + cos(angle).toFloat() * outer,
                    cy + sin(angle).toFloat() * outer,
                    paint
                )
            }
            paint.style = Paint.Style.FILL
            paint.color = (color and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawOval(RectF(cx - 3f, cy - 3f, cx + 3f, cy + 3f), paint)
        }
        postInvalidateDelayed(42L)
    }
}
