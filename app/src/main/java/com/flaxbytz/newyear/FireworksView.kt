package com.flaxbytz.newyear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Kembang api untuk momen pergantian tahun: salvo pembuka, roket yang naik lalu
 * meledak jadi percikan, dan hujan konfeti. Makin lama makin ramai, ditutup dengan
 * finale, dan berhenti tepat 30 detik setelah 00:00:00. Semua objek dipakai ulang
 * (pool) supaya tidak membebani GC.
 */
class FireworksView(context: Context) : View(context) {

    private class Spark {
        var alive = false
        var x = 0f
        var y = 0f
        var px = 0f
        var py = 0f
        var vx = 0f
        var vy = 0f
        var age = 0f
        var life = 1f
        var size = 2f
        var gravity = 0f
        var color = 0
        var twinkle = false
    }

    private class Rocket {
        var alive = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var targetY = 0f
        var kind = 0
        var color = 0
    }

    private class Confetto {
        var alive = false
        var x = 0f
        var y = 0f
        var vy = 0f
        var swayPhase = 0f
        var swaySpeed = 0f
        var rotation = 0f
        var spin = 0f
        var flip = 0f
        var flipSpeed = 0f
        var w = 0f
        var h = 0f
        var color = 0
    }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val random = Random(SystemClock.uptimeMillis())
    private val sparks = Array(MAX_SPARKS) { Spark() }
    private val rockets = Array(MAX_ROCKETS) { Rocket() }
    private val confetti = Array(MAX_CONFETTI) { Confetto() }
    private val colors = intArrayOf(
        0xFFFFD166.toInt(), 0xFFFF6B6B.toInt(), 0xFF70E1CF.toInt(),
        0xFFB28DFF.toInt(), 0xFFFF8FC7.toInt(), 0xFFFFFFFF.toInt(), 0xFF7FB2FF.toInt()
    )

    private var running = false
    private var startedAt = 0L
    private var lastFrameAt = 0L
    private var nextSpark = 0
    private var aliveSparks = 0
    private var rocketTimer = 0f
    private var confettiDebt = 0f
    private var salvoIndex = 0

    /** [ageMillis] adalah waktu yang sudah lewat sejak 00:00:00. */
    fun start(ageMillis: Long) {
        clearAll()
        running = true
        salvoIndex = 0
        rocketTimer = 0f
        confettiDebt = 0f
        val now = SystemClock.uptimeMillis()
        startedAt = now - ageMillis
        lastFrameAt = now
        visibility = VISIBLE
        postInvalidateOnAnimation()
    }

    fun stop() {
        running = false
        clearAll()
        visibility = GONE
        invalidate()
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
        spawn(t, dt)
        drawConfetti(canvas, dt)
        drawRockets(canvas, dt)
        drawSparks(canvas, dt)
        canvas.restoreToCount(layer)
        postInvalidateOnAnimation()
    }

    private fun spawn(t: Float, dt: Float) {
        // Satu burst per 160 ms, bukan tujuh burst besar pada frame pertama.
        if (salvoIndex < SALVO.size && t >= salvoIndex * SALVO_INTERVAL_SECONDS) {
            val (fx, fy) = SALVO[salvoIndex]
            burst(width * fx, height * fy, salvoIndex % KINDS, colors[salvoIndex % colors.size])
            salvoIndex++
        }

        val finale = t > CELEBRATION_SECONDS - FINALE_SECONDS
        val rocketRate = if (finale) 9f else lerp(1.6f, 4.8f, min(t / 12f, 1f))
        rocketTimer -= dt
        while (rocketTimer <= 0f) {
            launchRocket()
            rocketTimer += (1f / rocketRate) * rand(0.6f, 1.4f)
        }

        val confettiRate = (if (finale) 2f else 1f) * lerp(10f, 38f, min(t / 10f, 1f))
        confettiDebt += confettiRate * dt
        while (confettiDebt >= 1f) {
            confettiDebt -= 1f
            dropConfetto()
        }
    }

    private fun launchRocket() {
        val rocket = rockets.firstOrNull { !it.alive } ?: return
        rocket.alive = true
        rocket.x = width * rand(0.08f, 0.92f)
        rocket.y = height.toFloat()
        rocket.vx = rand(-24f, 24f) * density
        rocket.vy = -height * rand(0.62f, 0.9f)
        rocket.targetY = height * rand(0.1f, 0.5f)
        rocket.kind = pickKind()
        rocket.color = colors[random.nextInt(colors.size)]
    }

    private fun pickKind(): Int {
        val roll = random.nextFloat()
        return when {
            roll < 0.45f -> KIND_PEONY
            roll < 0.65f -> KIND_RING
            roll < 0.88f -> KIND_WILLOW
            else -> KIND_HEART
        }
    }

    private fun burst(x: Float, y: Float, kind: Int, color: Int) {
        val d = density
        when (kind) {
            KIND_RING -> {
                repeat(40) { i ->
                    val a = (2.0 * PI * i / 40).toFloat()
                    val speed = 190f * d
                    emit(x, y, cos(a) * speed, sin(a) * speed, rand(1.4f, 1.8f), rand(2f, 3f), 60f * d, color)
                }
                repeat(20) { i ->
                    val a = (2.0 * PI * i / 20).toFloat()
                    val speed = 95f * d
                    emit(x, y, cos(a) * speed, sin(a) * speed, rand(1.2f, 1.6f), 2f, 50f * d, colors[5])
                }
            }
            KIND_WILLOW -> {
                repeat(50) {
                    val a = rand(0f, (2.0 * PI).toFloat())
                    val speed = rand(60f, 220f) * d
                    emit(x, y, cos(a) * speed, sin(a) * speed, rand(2.6f, 3.4f), rand(1.4f, 2.2f), 130f * d, 0xFFFFD166.toInt(), true)
                }
            }
            KIND_HEART -> {
                repeat(48) { i ->
                    val a = (2.0 * PI * i / 48).toFloat()
                    val hx = 16f * sin(a) * sin(a) * sin(a)
                    val hy = -(13f * cos(a) - 5f * cos(2f * a) - 2f * cos(3f * a) - cos(4f * a))
                    emit(x, y, hx * 9f * d, hy * 9f * d, rand(1.7f, 2.1f), 2.6f, 40f * d, 0xFFFF6B9A.toInt())
                }
            }
            else -> {
                repeat(60) {
                    val a = rand(0f, (2.0 * PI).toFloat())
                    val speed = rand(70f, 260f) * d
                    val tint = if (random.nextFloat() < 0.25f) colors[5] else color
                    emit(x, y, cos(a) * speed, sin(a) * speed, rand(1.3f, 2.2f), rand(1.6f, 3.2f), 140f * d, tint, random.nextFloat() < 0.4f)
                }
            }
        }
    }

    private fun emit(
        x: Float, y: Float, vx: Float, vy: Float,
        life: Float, size: Float, gravity: Float, color: Int, twinkle: Boolean = false
    ) {
        if (aliveSparks >= sparks.size) return
        for (k in sparks.indices) {
            val index = (nextSpark + k) % sparks.size
            val spark = sparks[index]
            if (spark.alive) continue
            spark.alive = true
            spark.x = x
            spark.y = y
            spark.px = x
            spark.py = y
            spark.vx = vx
            spark.vy = vy
            spark.age = 0f
            spark.life = life
            spark.size = size
            spark.gravity = gravity
            spark.color = color
            spark.twinkle = twinkle
            aliveSparks++
            nextSpark = (index + 1) % sparks.size
            return
        }
    }

    private fun dropConfetto() {
        val c = confetti.firstOrNull { !it.alive } ?: return
        c.alive = true
        c.x = width * random.nextFloat()
        c.y = -12f * density
        c.vy = rand(90f, 190f) * density
        c.swayPhase = rand(0f, 6.28f)
        c.swaySpeed = rand(1.5f, 3.5f)
        c.rotation = rand(0f, 360f)
        c.spin = rand(-220f, 220f)
        c.flip = rand(0f, 6.28f)
        c.flipSpeed = rand(4f, 9f)
        c.w = rand(5f, 9f) * density
        c.h = rand(3f, 5f) * density
        c.color = colors[random.nextInt(colors.size)]
    }

    private fun drawConfetti(canvas: Canvas, dt: Float) {
        paint.style = Paint.Style.FILL
        for (c in confetti) {
            if (!c.alive) continue
            c.y += c.vy * dt
            c.swayPhase += c.swaySpeed * dt
            c.x += sin(c.swayPhase) * 38f * density * dt
            c.rotation += c.spin * dt
            c.flip += c.flipSpeed * dt
            if (c.y > height + 20f * density) {
                c.alive = false
                continue
            }
            paint.color = c.color
            canvas.save()
            canvas.translate(c.x, c.y)
            canvas.rotate(c.rotation)
            val half = c.h * abs(cos(c.flip)) / 2f + 0.5f
            canvas.drawRect(-c.w / 2f, -half, c.w / 2f, half, paint)
            canvas.restore()
        }
    }

    private fun drawRockets(canvas: Canvas, dt: Float) {
        paint.style = Paint.Style.STROKE
        for (r in rockets) {
            if (!r.alive) continue
            r.x += r.vx * dt
            r.y += r.vy * dt
            emit(
                r.x, r.y,
                rand(-18f, 18f) * density, rand(20f, 60f) * density,
                0.45f, 1.8f, 0f, 0xFFFFC27A.toInt()
            )
            paint.color = 0xFFFFFFFF.toInt()
            paint.strokeWidth = 3.2f * density
            canvas.drawLine(r.x, r.y, r.x - r.vx * 0.03f, r.y - r.vy * 0.03f, paint)
            if (r.y <= r.targetY) {
                r.alive = false
                burst(r.x, r.y, r.kind, r.color)
            }
        }
    }

    private fun drawSparks(canvas: Canvas, dt: Float) {
        paint.style = Paint.Style.STROKE
        val drag = (1f - 1.5f * dt).coerceAtLeast(0f)
        for (s in sparks) {
            if (!s.alive) continue
            s.age += dt
            if (s.age >= s.life) {
                s.alive = false
                aliveSparks--
                continue
            }
            s.px = s.x
            s.py = s.y
            s.vx *= drag
            s.vy = s.vy * drag + s.gravity * dt
            s.x += s.vx * dt
            s.y += s.vy * dt

            val progress = s.age / s.life
            var alpha = 1f - progress * progress
            if (s.twinkle && random.nextFloat() < 0.25f) alpha *= 0.35f

            if (s.size > 2f) {
                paint.color = withAlpha(s.color, alpha * 0.22f)
                paint.strokeWidth = s.size * 3.2f * density
                canvas.drawLine(s.px, s.py, s.x, s.y, paint)
            }
            paint.color = withAlpha(s.color, alpha)
            paint.strokeWidth = s.size * density
            canvas.drawLine(s.px, s.py, s.x, s.y, paint)
        }
    }

    private fun clearAll() {
        sparks.forEach { it.alive = false }
        aliveSparks = 0
        rockets.forEach { it.alive = false }
        confetti.forEach { it.alive = false }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24)

    private fun rand(from: Float, until: Float): Float = from + random.nextFloat() * (until - from)

    private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

    private companion object {
        const val MAX_SPARKS = 1100
        const val MAX_ROCKETS = 16
        const val MAX_CONFETTI = 140
        const val FINALE_SECONDS = 5f
        const val SALVO_INTERVAL_SECONDS = 0.16f
        const val KINDS = 4
        const val KIND_PEONY = 0
        const val KIND_RING = 1
        const val KIND_WILLOW = 2
        const val KIND_HEART = 3

        val SALVO = listOf(
            0.2f to 0.25f, 0.5f to 0.18f, 0.8f to 0.25f, 0.33f to 0.4f,
            0.67f to 0.4f, 0.15f to 0.52f, 0.85f to 0.52f
        )
    }
}
