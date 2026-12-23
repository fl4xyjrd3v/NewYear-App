package com.flaxbytz.newyear

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Handler
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import androidx.core.view.children
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * Mode disko: semua teks, kartu, dan ikon di bawah [root] berganti warna bergiliran.
 * Warna asli disimpan saat [start] dan dikembalikan saat [stop]. Hanya rona yang berubah,
 * terang-gelapnya tetap, supaya layar tidak berkedip.
 */
class DiscoMode(private val root: ViewGroup, private val handler: Handler) {

    private val painters = mutableListOf<(Float) -> Unit>()
    private val restorers = mutableListOf<() -> Unit>()
    private var hue = 0f

    private val tick = object : Runnable {
        override fun run() {
            hue = (hue + 22f) % 360f
            painters.forEachIndexed { index, paint -> paint(hue + index * 47f) }
            handler.postDelayed(this, TICK_MILLIS)
        }
    }

    val isActive: Boolean get() = restorers.isNotEmpty()

    fun start() {
        if (isActive) return
        collect(root)
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        restorers.forEach { it() }
        restorers.clear()
        painters.clear()
    }

    private fun collect(view: View) {
        if (view is WebView) return
        when (view) {
            // MaterialButton adalah turunan TextView, jadi harus diperiksa lebih dulu.
            is MaterialButton -> {
                val tint = view.iconTint
                restorers.add { view.iconTint = tint }
                painters.add { shade -> view.iconTint = ColorStateList.valueOf(hsv(shade, 0.55f, 1f)) }
            }
            is TextView -> {
                val colors = view.textColors
                restorers.add { view.setTextColor(colors) }
                painters.add { shade -> view.setTextColor(hsv(shade, 0.5f, 1f)) }
            }
            is MaterialCardView -> {
                val background = view.cardBackgroundColor
                val stroke = view.strokeColorStateList
                restorers.add {
                    view.setCardBackgroundColor(background)
                    if (stroke != null) view.setStrokeColor(stroke)
                }
                painters.add { shade ->
                    view.setCardBackgroundColor(hsv(shade + 180f, 0.7f, 0.32f))
                    if (stroke != null) view.setStrokeColor(hsv(shade + 90f, 0.8f, 1f))
                }
            }
        }
        if (view is ViewGroup) view.children.forEach(::collect)
    }

    private fun hsv(hue: Float, saturation: Float, value: Float): Int =
        Color.HSVToColor(floatArrayOf(hue % 360f, saturation, value))

    private companion object {
        const val TICK_MILLIS = 160L
    }
}
