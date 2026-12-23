package com.flaxbytz.newyear

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.util.DisplayMetrics
import android.util.TypedValue
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = 6.2831855f

/** Tirai aurora yang bergelombang di tengah layar. */
internal class AuroraEffect(metrics: DisplayMetrics) : FxEffect {
    private val density = metrics.density
    private val paint = Paint()
    private val colors = intArrayOf(0xFF3CFFB0.toInt(), 0xFF35D6FF.toInt(), 0xFFB06CFF.toInt())
    private var shaders: List<Shader> = emptyList()
    private var bandHeight = 0f

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        val envelope = (t / 1.5f).coerceIn(0f, 1f)
        if (envelope <= 0f) return
        val band = height * 0.24f
        if (band != bandHeight) {
            bandHeight = band
            shaders = colors.map { color ->
                val clear = color and 0x00FFFFFF
                LinearGradient(
                    0f, 0f, 0f, band,
                    intArrayOf(clear, clear or (0x96 shl 24), clear),
                    floatArrayOf(0f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }

        // Tiap lapisan digambar sebagai deretan bilah tegak yang mengikuti dua gelombang sinus.
        val step = 6f * density
        shaders.forEachIndexed { layer, shader ->
            paint.shader = shader
            var x = 0f
            while (x < width) {
                val u = x / width
                val center = height * (0.36f + 0.07f * layer) +
                    height * 0.05f * sin(u * 8f + t * 1.6f + layer * 2f) +
                    height * 0.03f * sin(u * 17f - t * 1.1f + layer)
                val shimmer = 0.65f + 0.35f * sin(u * 40f + t * 3f + layer * 1.7f)
                paint.alpha = (255f * envelope * shimmer).toInt()
                canvas.save()
                canvas.translate(x, center - band * 0.65f)
                canvas.drawRect(0f, 0f, step, band, paint)
                canvas.restore()
                x += step
            }
        }
    }
}

/** Hujan partikel emas yang menyembur dari bawah layar. */
internal class GoldenShowerEffect(metrics: DisplayMetrics) : FxEffect {
    private val density = metrics.density
    private val random = Random(7)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val pool = ParticlePool(480)
    private val colors = intArrayOf(
        0xFFFFE27A.toInt(), 0xFFFFD23F.toInt(), 0xFFFFB300.toInt(), 0xFFFFF6C8.toInt()
    )
    private var debt = 0f

    override fun reset() {
        pool.clear()
        debt = 0f
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        if (t < CELEBRATION_SECONDS - 0.5f) {
            debt += 130f * dt
            while (debt >= 1f) {
                debt -= 1f
                emit(width, height)
            }
        }
        val gravity = height * 0.6f
        pool.items.forEach { p ->
            if (!p.alive) return@forEach
            p.age += dt
            p.vy += gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            val fade = ((p.life - p.age) / (p.life * 0.4f)).coerceIn(0f, 1f)
            val twinkle = 0.65f + 0.35f * sin(p.age * 28f + p.size)
            paint.color = p.color
            paint.alpha = (255f * fade * twinkle).toInt()
            paint.strokeWidth = p.size
            canvas.drawLine(p.x, p.y, p.x - p.vx * 0.02f, p.y - p.vy * 0.02f, paint)
        }
    }

    private fun emit(width: Float, height: Float) {
        pool.next().apply {
            x = random.nextFloat() * width
            y = height + 6f * density
            vx = (random.nextFloat() - 0.5f) * 70f * density
            vy = -height * (0.55f + random.nextFloat() * 0.45f)
            life = 1.6f + random.nextFloat() * 1.2f
            size = (2f + random.nextFloat() * 3f) * density
            color = colors[random.nextInt(colors.size)]
        }
    }
}

/** Badai pita yang melesat dari keempat pojok layar, gelombang demi gelombang. */
internal class RibbonStormEffect(metrics: DisplayMetrics) : FxEffect {
    private class Ribbon(
        val corner: Int,
        val start: Float,
        val spread: Float,
        val speed: Float,
        val frequency: Float,
        val amplitude: Float,
        val phase: Float,
        val color: Int
    )

    private val density = metrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ribbons: List<Ribbon> = Random(4).let { random ->
        val colors = intArrayOf(
            0xFFFF5A7A.toInt(), 0xFFFFD23F.toInt(), 0xFF5AD1FF.toInt(),
            0xFF7CF29A.toInt(), 0xFFB98CFF.toInt(), 0xFFFF9F45.toInt()
        )
        // Satu gelombang (satu pita per pojok) tiap 0,9 detik sampai akhir perayaan.
        List(32 * 4) { i ->
            Ribbon(
                corner = i % 4,
                start = (i / 4) * 0.9f,
                spread = (random.nextFloat() - 0.5f) * 0.9f,
                speed = 0.5f + random.nextFloat() * 0.2f,
                frequency = 6f + random.nextFloat() * 4f,
                amplitude = 14f + random.nextFloat() * 24f,
                phase = random.nextFloat() * TAU,
                color = colors[i % colors.size]
            )
        }
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        val diagonal = hypot(width, height)
        ribbons.forEach { ribbon ->
            val u = t - ribbon.start
            if (u < 0f || u > LIFE_SECONDS) return@forEach
            val fromX = if (ribbon.corner % 2 == 0) 0f else width
            val fromY = if (ribbon.corner < 2) 0f else height
            val angle = atan2(height / 2f - fromY, width / 2f - fromX) + ribbon.spread
            val dirX = cos(angle)
            val dirY = sin(angle)
            val fade = ((LIFE_SECONDS - u) / 0.5f).coerceIn(0f, 1f)

            var previousX = 0f
            var previousY = 0f
            for (k in 0..SEGMENTS) {
                val at = u - k * 0.03f
                if (at < 0f) break
                val distance = diagonal * ribbon.speed * at
                val wave = sin(at * ribbon.frequency + ribbon.phase) * ribbon.amplitude * density
                val x = fromX + dirX * distance - dirY * wave
                val y = fromY + dirY * distance + dirX * wave
                if (k > 0) {
                    val taper = 1f - k / (SEGMENTS + 1f)
                    paint.color = ribbon.color
                    paint.alpha = (255f * taper * fade).toInt()
                    paint.strokeWidth = (2f + 8f * taper) * density
                    canvas.drawLine(previousX, previousY, x, y, paint)
                }
                previousX = x
                previousY = y
            }
        }
    }

    private companion object {
        const val LIFE_SECONDS = 2.2f
        const val SEGMENTS = 16
    }
}

/** Balon yang dilepas dari sisi kiri, melayang ke kanan atas sambil berayun. */
internal class BalloonEffect(metrics: DisplayMetrics) : FxEffect {
    private class Balloon(
        val start: Float,
        val startY: Float,
        val speed: Float,
        val rise: Float,
        val radius: Float,
        val phase: Float,
        val color: Int
    )

    private val density = metrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Bentuk dibuat pada ukuran terbesar lalu hanya diperkecil, supaya tidak buram di Android 8.
    private val base = 40f * density
    private val body = Path().apply {
        moveTo(0f, 1.25f * base)
        cubicTo(-1.25f * base, 0.55f * base, -base, -1.2f * base, 0f, -1.2f * base)
        cubicTo(base, -1.2f * base, 1.25f * base, 0.55f * base, 0f, 1.25f * base)
        close()
    }
    private val knot = Path().apply {
        moveTo(0f, 1.2f * base)
        lineTo(-0.16f * base, 1.46f * base)
        lineTo(0.16f * base, 1.46f * base)
        close()
    }
    private val shine = Path().apply {
        moveTo(-0.62f * base, -0.62f * base)
        cubicTo(-0.55f * base, -0.88f * base, -0.3f * base, -0.98f * base, -0.2f * base, -0.92f * base)
        cubicTo(-0.3f * base, -0.82f * base, -0.5f * base, -0.7f * base, -0.55f * base, -0.4f * base)
        close()
    }
    private val string = Path().apply {
        moveTo(0f, 1.46f * base)
        quadTo(-0.35f * base, 2.1f * base, 0.05f * base, 2.7f * base)
        quadTo(0.3f * base, 3.2f * base, -0.1f * base, 3.7f * base)
    }

    private val balloons: List<Balloon> = Random(13).let { random ->
        val colors = intArrayOf(
            0xFFFF5A7A.toInt(), 0xFF5AD1FF.toInt(), 0xFFFFD23F.toInt(),
            0xFF7CF29A.toInt(), 0xFFB98CFF.toInt()
        )
        List(48) { i ->
            Balloon(
                start = i * 0.6f,
                startY = 0.45f + random.nextFloat() * 0.6f,
                speed = 0.15f + random.nextFloat() * 0.1f,
                rise = 0.05f + random.nextFloat() * 0.09f,
                radius = 22f + random.nextFloat() * 15f,
                phase = random.nextFloat() * TAU,
                color = colors[i % colors.size]
            )
        }
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        balloons.forEach { balloon ->
            val u = t - balloon.start
            if (u < 0f) return@forEach
            val radius = balloon.radius * density
            val x = -radius * 2f + width * balloon.speed * u
            val y = height * (balloon.startY - balloon.rise * u) + sin(u * 2.2f + balloon.phase) * 10f * density
            if (x > width + radius * 2f || y < -radius * 4f) return@forEach

            val scale = radius / base
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(sin(u * 1.8f + balloon.phase) * 9f)
            canvas.scale(scale, scale)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * density / scale
            paint.color = 0xB3FFFFFF.toInt()
            canvas.drawPath(string, paint)
            paint.style = Paint.Style.FILL
            paint.color = balloon.color
            canvas.drawPath(body, paint)
            canvas.drawPath(knot, paint)
            paint.color = 0x8CFFFFFF.toInt()
            canvas.drawPath(shine, paint)
            canvas.restore()
        }
    }
}

/** Serbuan bebek: melintas dari kiri dan kanan sambil naik turun dan mengepakkan sayap. */
internal class DuckEffect(private val context: Context) : FxEffect {
    private class Duck(
        val start: Float,
        val fromLeft: Boolean,
        val lane: Float,
        val drift: Float,
        val speed: Float,
        val bob: Float,
        val frequency: Float,
        val phase: Float,
        val size: Float
    )

    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val wingMatrix = Matrix()
    private val raster = (96f * density).toInt()
    private val body by lazy { rasterize(R.drawable.fx_duck_body) }
    private val wing by lazy { rasterize(R.drawable.fx_duck_wing) }
    private val ducks: List<Duck> = Random(8).let { random ->
        List(40) { i ->
            Duck(
                start = i * 0.7f,
                fromLeft = i % 2 == 0,
                lane = 0.12f + random.nextFloat() * 0.72f,
                drift = (random.nextFloat() - 0.5f) * 0.1f,
                speed = 0.28f + random.nextFloat() * 0.17f,
                bob = 14f + random.nextFloat() * 22f,
                frequency = 3f + random.nextFloat() * 2f,
                phase = random.nextFloat() * TAU,
                size = 56f + random.nextFloat() * 36f
            )
        }
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        ducks.forEach { duck ->
            val u = t - duck.start
            if (u < 0f) return@forEach
            val size = duck.size * density
            val travel = width * duck.speed * u
            if (travel > width + size * 2f) return@forEach
            val x = if (duck.fromLeft) travel - size else width + size - travel
            val y = height * (duck.lane + duck.drift * u) +
                sin(u * duck.frequency + duck.phase) * duck.bob * density
            val tilt = cos(u * duck.frequency + duck.phase) * 9f
            val scale = size / raster

            matrix.reset()
            matrix.postTranslate(-raster / 2f, -raster / 2f)
            // Gambar bebek menghadap kiri, jadi dibalik bila terbang ke kanan.
            matrix.postScale(if (duck.fromLeft) -scale else scale, scale)
            matrix.postRotate(if (duck.fromLeft) -tilt else tilt)
            matrix.postTranslate(x, y)
            canvas.drawBitmap(body, matrix, paint)

            wingMatrix.set(matrix)
            wingMatrix.preRotate(sin(u * 14f + duck.phase) * 28f - 8f, raster * 0.46f, raster * 0.6f)
            canvas.drawBitmap(wing, wingMatrix, paint)
        }
    }

    private fun rasterize(id: Int): Bitmap = requireNotNull(context.getDrawable(id)).toBitmap(raster, raster)
}

/** Teko emas "418" yang terbang bolak-balik sambil tersenyum tipis dan menyemburkan teh. */
internal class TeapotEffect(private val context: Context) : FxEffect {

    private class Pass(val start: Float, val leftToRight: Boolean, val lane: Float)

    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val random = Random(418)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val teaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val matrix = Matrix()
    private val rasterWidth = (170f * density).toInt()
    private val rasterHeight = rasterWidth * 170 / 210

    /** Jumlah piksel bitmap untuk satu satuan viewport gambar vektor (lebar 210). */
    private val unit = rasterWidth / 210f
    private val artwork by lazy {
        requireNotNull(context.getDrawable(R.drawable.fx_teapot_body)).toBitmap(rasterWidth, rasterHeight)
    }

    // Dua arah hadap supaya cerat selalu di depan.
    private val facingRight by lazy { teapot(mirrored = false) }
    private val facingLeft by lazy { teapot(mirrored = true) }
    private val tea = ParticlePool(260)
    private val teaColors = intArrayOf(0xFFC8862F.toInt(), 0xFFA9651F.toInt(), 0xFFE0A44A.toInt())
    private val spout = FloatArray(2)
    private var debt = 0f

    private val passes = listOf(
        Pass(start = 0f, leftToRight = true, lane = 0.3f),
        Pass(start = 6f, leftToRight = false, lane = 0.55f),
        Pass(start = 12f, leftToRight = true, lane = 0.42f),
        Pass(start = 18f, leftToRight = false, lane = 0.24f),
        Pass(start = 24f, leftToRight = true, lane = 0.5f)
    )

    override fun reset() {
        tea.clear()
        debt = 0f
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        val pass = passes.firstOrNull { t >= it.start && t < it.start + PASS_SECONDS }
        if (pass == null) {
            drawTea(canvas, height, dt)
            return
        }
        val u = t - pass.start
        val span = width + rasterWidth
        val travel = span * u / PASS_SECONDS
        val x = if (pass.leftToRight) travel - rasterWidth / 2f else width + rasterWidth / 2f - travel
        val y = height * pass.lane + sin(u * 2.6f) * height * 0.04f
        // Miring ke arah cerat, seperti sedang menuang.
        val tilt = (14f + sin(u * 4f) * 8f) * if (pass.leftToRight) 1f else -1f

        matrix.reset()
        matrix.postTranslate(-rasterWidth / 2f, -rasterHeight / 2f)
        matrix.postRotate(tilt)
        matrix.postTranslate(x, y)

        // Teh keluar dari ujung cerat; digambar di belakang teko.
        spout[0] = (if (pass.leftToRight) SPOUT_X else VIEWPORT_WIDTH - SPOUT_X) * unit
        spout[1] = SPOUT_Y * unit
        matrix.mapPoints(spout)
        // Pada gambar asli cerat mengarah 42 derajat ke atas.
        val aim = (if (pass.leftToRight) -42f else -138f) + tilt
        debt += 110f * dt
        while (debt >= 1f) {
            debt -= 1f
            pour(spout[0], spout[1], aim)
        }
        drawTea(canvas, height, dt)
        canvas.drawBitmap(if (pass.leftToRight) facingRight else facingLeft, matrix, paint)
    }

    private fun pour(fromX: Float, fromY: Float, degrees: Float) {
        val angle = Math.toRadians(degrees.toDouble()).toFloat() + (random.nextFloat() - 0.5f) * 0.7f
        val speed = (170f + random.nextFloat() * 240f) * density
        tea.next().apply {
            x = fromX
            y = fromY
            vx = cos(angle) * speed
            vy = sin(angle) * speed
            life = 1.1f + random.nextFloat() * 0.7f
            size = (3f + random.nextFloat() * 5f) * density
            color = teaColors[random.nextInt(teaColors.size)]
        }
    }

    private fun drawTea(canvas: Canvas, height: Float, dt: Float) {
        val gravity = height * 0.9f
        tea.items.forEach { drop ->
            if (!drop.alive) return@forEach
            drop.age += dt
            drop.vy += gravity * dt
            drop.x += drop.vx * dt
            drop.y += drop.vy * dt
            teaPaint.color = drop.color
            teaPaint.alpha = (255f * ((drop.life - drop.age) / 0.35f).coerceIn(0f, 1f)).toInt()
            teaPaint.strokeWidth = drop.size
            canvas.drawLine(drop.x, drop.y, drop.x - drop.vx * 0.018f, drop.y - drop.vy * 0.018f, teaPaint)
        }
    }

    private fun teapot(mirrored: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(rasterWidth, rasterHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.save()
        if (mirrored) canvas.scale(-1f, 1f, rasterWidth / 2f, 0f)
        canvas.drawBitmap(artwork, 0f, 0f, paint)
        canvas.restore()
        // "418" ditulis sesudah pencerminan supaya tetap terbaca.
        engrave418(canvas, if (mirrored) VIEWPORT_WIDTH - LABEL_X else LABEL_X)
        return bitmap
    }

    private fun engrave418(canvas: Canvas, centerX: Float) {
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 16f * unit
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        // Lapisan terang sedikit bergeser memberi kesan ukiran pada logam.
        label.color = 0xFFFFF3B8.toInt()
        canvas.drawText("418", (centerX + 0.8f) * unit, (LABEL_Y + 0.8f) * unit, label)
        label.color = 0xFF5C3A06.toInt()
        canvas.drawText("418", centerX * unit, LABEL_Y * unit, label)
    }

    private companion object {
        const val PASS_SECONDS = 6f

        // Koordinat pada viewport gambar vektor 210 x 170.
        const val VIEWPORT_WIDTH = 210f
        const val SPOUT_X = 194f
        const val SPOUT_Y = 56.5f
        const val LABEL_X = 100f
        const val LABEL_Y = 85f
    }
}

/** Serbuan toast: menyembul dari area snackbar "Cloudflare 520" di bawah lalu menyebar ke atas. */
internal class ToastSwarmEffect(metrics: DisplayMetrics) : FxEffect {

    private class Pill(
        val start: Float,
        val fromX: Float,
        val toX: Float,
        val toY: Float,
        val tilt: Float,
        val message: Int
    )

    /** Tahun yang dirayakan, dipakai pada salah satu pesan. */
    var year = 0
        set(value) {
            field = value
            messages = messagesFor(value)
        }

    private var messages = messagesFor(0)
    private val density = metrics.density
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF323232.toInt() }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, metrics)
    }
    private val pills: List<Pill> = Random(520).let { random ->
        List(94) { i ->
            Pill(
                start = 0.3f + i * 0.3f,
                fromX = 0.3f + random.nextFloat() * 0.4f,
                toX = 0.24f + random.nextFloat() * 0.52f,
                toY = 0.2f + random.nextFloat() * 0.66f,
                tilt = (random.nextFloat() - 0.5f) * 18f,
                message = i
            )
        }
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, t: Float, dt: Float) {
        pills.forEach { pill ->
            val u = t - pill.start
            if (u < 0f || u > LIFE_SECONDS) return@forEach
            // Muncul dengan efek membal (ease-out-back) sambil naik, lalu memudar.
            val grow = (u / 0.22f).coerceAtMost(1f) - 1f
            val scale = 1f + 2.7f * grow * grow * grow + 1.7f * grow * grow
            val rise = (u / 0.6f).coerceAtMost(1f)
            val eased = 1f - (1f - rise) * (1f - rise) * (1f - rise)
            val alpha = ((LIFE_SECONDS - u) / 0.4f).coerceIn(0f, 1f)
            val fromY = height - 84f * density
            val centerX = width * (pill.fromX + (pill.toX - pill.fromX) * eased)
            val centerY = fromY + (height * pill.toY - fromY) * eased
            val message = messages[pill.message % messages.size]
            val halfWidth = label.measureText(message) / 2f + 18f * density
            val halfHeight = 20f * density

            canvas.save()
            canvas.rotate(pill.tilt * eased, centerX, centerY)
            canvas.scale(scale, scale, centerX, centerY)
            box.alpha = (235f * alpha).toInt()
            label.alpha = (255f * alpha).toInt()
            canvas.drawRoundRect(
                centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight,
                halfHeight, halfHeight, box
            )
            canvas.drawText(message, centerX, centerY + label.textSize * 0.35f, label)
            canvas.restore()
        }
    }

    private fun messagesFor(year: Int) = listOf(
        "🍞 Toast!", "🍞 Error 520 lagi", "🍞 Server kaget", "🍞 Coba refresh",
        "🍞 It's fine 🔥", "🍞 Teh-nya tumpah", "🍞 Selamat $year!", "🍞 Retry… retry…"
    )

    private companion object {
        const val LIFE_SECONDS = 1.8f
    }
}
