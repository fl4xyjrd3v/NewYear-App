package com.flaxbytz.newyear.desktop

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.PathParser
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Paint as ComposePaint

/** Menggambar XML vektor Android (bebek dan teko) ke bitmap. */
internal object VectorArt {

    fun rasterize(name: String, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = ComposeCanvas(bitmap.native)
        val stream = requireNotNull(javaClass.getResourceAsStream("/art/$name.xml")) { "Gambar $name tidak ada" }
        val root = stream.use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }.documentElement
        canvas.scale(
            width / root.getAttribute("android:viewportWidth").toFloat(),
            height / root.getAttribute("android:viewportHeight").toFloat(),
        )
        root.children("path").forEach { draw(canvas, it) }
        return bitmap
    }

    private fun draw(canvas: ComposeCanvas, element: Element) {
        val path = PathParser().parsePathString(element.getAttribute("android:pathData")).toPath()
        if (element.getAttribute("android:fillType") == "evenOdd") path.fillType = PathFillType.EvenOdd

        val gradient = element.children("aapt:attr")
            .firstOrNull { it.getAttribute("name") == "android:fillColor" }
            ?.children("gradient")?.firstOrNull()
        val fillColor = element.getAttribute("android:fillColor")
        if (gradient != null || fillColor.isNotEmpty()) {
            val paint = ComposePaint().also { it.isAntiAlias = true }
            if (gradient != null) paint.shader = shader(gradient) else paint.color = color(fillColor)
            canvas.drawPath(path, paint)
        }

        val strokeColor = element.getAttribute("android:strokeColor")
        if (strokeColor.isNotEmpty()) {
            val paint = ComposePaint().also {
                it.isAntiAlias = true
                it.style = PaintingStyle.Stroke
                it.color = color(strokeColor)
                it.strokeWidth = element.number("android:strokeWidth")
                if (element.getAttribute("android:strokeLineJoin") == "round") it.strokeJoin = StrokeJoin.Round
                if (element.getAttribute("android:strokeLineCap") == "round") it.strokeCap = StrokeCap.Round
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun shader(gradient: Element): Shader {
        val items = gradient.children("item")
        val colors = items.map { color(it.getAttribute("android:color")) }
        val stops = items.map { it.number("android:offset") }
        return if (gradient.getAttribute("android:type") == "radial") {
            RadialGradientShader(
                Offset(gradient.number("android:centerX"), gradient.number("android:centerY")),
                gradient.number("android:gradientRadius"),
                colors, stops,
            )
        } else {
            LinearGradientShader(
                Offset(gradient.number("android:startX"), gradient.number("android:startY")),
                Offset(gradient.number("android:endX"), gradient.number("android:endY")),
                colors, stops,
            )
        }
    }

    /** #RRGGBB atau #AARRGGBB. */
    private fun color(value: String): Color {
        val hex = value.removePrefix("#")
        val argb = hex.toLong(16)
        return Color((if (hex.length == 6) argb or 0xFF000000L else argb).toInt())
    }

    private fun Element.number(name: String): Float = getAttribute(name).toFloatOrNull() ?: 0f

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == tag }
}
