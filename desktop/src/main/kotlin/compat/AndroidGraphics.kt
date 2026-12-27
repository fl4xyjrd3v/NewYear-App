// Pengganti tipis android.graphics di atas Compose, hanya sebatas yang dipakai efek perayaan.
// Dengan ini FireworksView, CelebrationFxView, dan FxEffects dari aplikasi Android dipakai apa adanya.
@file:Suppress("unused")

package android.graphics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.Matrix as ComposeMatrix
import androidx.compose.ui.graphics.Paint as ComposePaint
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.Shader as ComposeShader
import androidx.compose.ui.graphics.TileMode as ComposeTileMode

abstract class Shader {
    enum class TileMode { CLAMP }

    internal abstract val native: ComposeShader
}

class LinearGradient(
    x0: Float, y0: Float, x1: Float, y1: Float,
    colors: IntArray, positions: FloatArray, tileMode: Shader.TileMode,
) : Shader() {
    override val native: ComposeShader = LinearGradientShader(
        Offset(x0, y0), Offset(x1, y1),
        colors.map { ComposeColor(it) }, positions.toList(), ComposeTileMode.Clamp,
    )
}

class Typeface private constructor(internal val serif: Boolean, internal val bold: Boolean) {
    companion object {
        const val BOLD = 1
        val SERIF = Typeface(serif = true, bold = false)

        fun create(family: Typeface, style: Int): Typeface = Typeface(family.serif, style == BOLD)
    }
}

/** Pengukuran teks lewat Compose supaya emoji tetap mendapat font pengganti. */
internal object TextSupport {
    private val measurer by lazy {
        TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr, 64)
    }

    fun layout(text: String, sizePx: Float, typeface: Typeface?): TextLayoutResult = measurer.measure(
        text = text,
        style = TextStyle(
            fontSize = sizePx.sp,
            fontFamily = if (typeface?.serif == true) FontFamily.Serif else FontFamily.Default,
            fontWeight = if (typeface?.bold == true) FontWeight.Bold else FontWeight.Normal,
        ),
        softWrap = false,
        maxLines = 1,
    )
}

class Paint(flags: Int = 0) {
    enum class Style { FILL, STROKE }
    enum class Cap { BUTT, ROUND }
    enum class Align { LEFT, CENTER }

    internal val native = ComposePaint().also {
        it.isAntiAlias = flags and ANTI_ALIAS_FLAG != 0
        it.color = ComposeColor.Black
    }

    var style: Style = Style.FILL
        set(value) {
            field = value
            native.style = if (value == Style.STROKE) PaintingStyle.Stroke else PaintingStyle.Fill
        }

    var strokeCap: Cap = Cap.BUTT
        set(value) {
            field = value
            native.strokeCap = if (value == Cap.ROUND) StrokeCap.Round else StrokeCap.Butt
        }

    var strokeWidth: Float = 0f
        set(value) {
            field = value
            native.strokeWidth = value
        }

    var color: Int = 0xFF000000.toInt()
        set(value) {
            field = value
            native.color = ComposeColor(value)
        }

    /** Sama seperti Android: alpha adalah byte teratas dari warna. */
    var alpha: Int
        get() = color ushr 24
        set(value) {
            color = (color and 0x00FFFFFF) or (value.coerceIn(0, 255) shl 24)
        }

    var shader: Shader? = null
        set(value) {
            field = value
            native.shader = value?.native
        }

    var textSize: Float = 12f
    var textAlign: Align = Align.LEFT
    var typeface: Typeface? = null

    fun measureText(text: String): Float = TextSupport.layout(text, textSize, typeface).size.width.toFloat()

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
    }
}

class Path {
    internal val native = ComposePath()

    fun moveTo(x: Float, y: Float) = native.moveTo(x, y)
    fun lineTo(x: Float, y: Float) = native.lineTo(x, y)
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) = native.quadraticTo(x1, y1, x2, y2)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        native.cubicTo(x1, y1, x2, y2, x3, y3)

    fun close() = native.close()
}

/** Transformasi affine: x' = a·x + c·y + tx dan y' = b·x + d·y + ty. */
class Matrix {
    private var a = 1f
    private var b = 0f
    private var c = 0f
    private var d = 1f
    private var tx = 0f
    private var ty = 0f

    fun reset() {
        a = 1f; b = 0f; c = 0f; d = 1f; tx = 0f; ty = 0f
    }

    fun set(other: Matrix) {
        a = other.a; b = other.b; c = other.c; d = other.d; tx = other.tx; ty = other.ty
    }

    fun postTranslate(dx: Float, dy: Float) {
        tx += dx
        ty += dy
    }

    fun postScale(sx: Float, sy: Float) {
        a *= sx; c *= sx; tx *= sx
        b *= sy; d *= sy; ty *= sy
    }

    fun postRotate(degrees: Float) {
        val cos = cos(degrees * PI.toFloat() / 180f)
        val sin = sin(degrees * PI.toFloat() / 180f)
        val na = cos * a - sin * b
        val nb = sin * a + cos * b
        val nc = cos * c - sin * d
        val nd = sin * c + cos * d
        val ntx = cos * tx - sin * ty
        val nty = sin * tx + cos * ty
        a = na; b = nb; c = nc; d = nd; tx = ntx; ty = nty
    }

    /** Putar di sekitar (px, py) sebelum transformasi yang sudah ada diterapkan. */
    fun preRotate(degrees: Float, px: Float, py: Float) {
        val cos = cos(degrees * PI.toFloat() / 180f)
        val sin = sin(degrees * PI.toFloat() / 180f)
        val rtx = px - cos * px + sin * py
        val rty = py - sin * px - cos * py
        val na = a * cos + c * sin
        val nb = b * cos + d * sin
        val nc = -a * sin + c * cos
        val nd = -b * sin + d * cos
        val ntx = a * rtx + c * rty + tx
        val nty = b * rtx + d * rty + ty
        a = na; b = nb; c = nc; d = nd; tx = ntx; ty = nty
    }

    fun mapPoints(points: FloatArray) {
        var i = 0
        while (i + 1 < points.size) {
            val x = points[i]
            val y = points[i + 1]
            points[i] = a * x + c * y + tx
            points[i + 1] = b * x + d * y + ty
            i += 2
        }
    }

    internal fun toCompose(): ComposeMatrix = ComposeMatrix().also {
        it.values[0] = a
        it.values[1] = b
        it.values[4] = c
        it.values[5] = d
        it.values[12] = tx
        it.values[13] = ty
    }
}

class Bitmap private constructor(internal val native: ImageBitmap) {
    enum class Config { ARGB_8888 }

    val width: Int get() = native.width
    val height: Int get() = native.height

    companion object {
        fun createBitmap(width: Int, height: Int, config: Config): Bitmap = Bitmap(ImageBitmap(width, height))
    }
}

class Canvas internal constructor(private val target: ComposeCanvas) {
    constructor(bitmap: Bitmap) : this(ComposeCanvas(bitmap.native))

    // Hitungan save Android dimulai dari 1.
    private var depth = 1

    fun save(): Int {
        target.save()
        return depth++
    }

    fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int): Int {
        target.saveLayer(Rect(left, top, right, bottom), ComposePaint().also { it.alpha = alpha / 255f })
        return depth++
    }

    fun restore() {
        if (depth <= 1) return
        target.restore()
        depth--
    }

    fun restoreToCount(count: Int) {
        while (depth > count && depth > 1) restore()
    }

    fun translate(dx: Float, dy: Float) = target.translate(dx, dy)

    fun rotate(degrees: Float) = target.rotate(degrees)

    fun rotate(degrees: Float, px: Float, py: Float) {
        target.translate(px, py)
        target.rotate(degrees)
        target.translate(-px, -py)
    }

    fun scale(sx: Float, sy: Float) = target.scale(sx, sy)

    fun scale(sx: Float, sy: Float, px: Float, py: Float) {
        target.translate(px, py)
        target.scale(sx, sy)
        target.translate(-px, -py)
    }

    fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) =
        target.drawRect(left, top, right, bottom, paint.native)

    fun drawRoundRect(
        left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: Paint,
    ) = target.drawRoundRect(left, top, right, bottom, rx, ry, paint.native)

    fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) =
        target.drawLine(Offset(startX, startY), Offset(stopX, stopY), paint.native)

    fun drawPath(path: Path, paint: Paint) = target.drawPath(path.native, paint.native)

    fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint) =
        target.drawImage(bitmap.native, Offset(left, top), paint.native)

    fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint) {
        target.save()
        target.concat(matrix.toCompose())
        target.drawImage(bitmap.native, Offset.Zero, paint.native)
        target.restore()
    }

    /** [y] adalah garis dasar teks, seperti di Android. */
    fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        val layout = TextSupport.layout(text, paint.textSize, paint.typeface)
        val left = if (paint.textAlign == Paint.Align.CENTER) x - layout.size.width / 2f else x
        target.save()
        target.translate(left, y - layout.firstBaseline)
        layout.multiParagraph.paint(target, color = ComposeColor(paint.color))
        target.restore()
    }
}
