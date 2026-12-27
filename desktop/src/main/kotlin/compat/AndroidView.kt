package android.view

import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas

/** Cukup untuk efek perayaan: lapisan Compose memanggil [dispatchDraw] setiap frame. */
abstract class View(val context: Context) {
    val resources: Resources get() = context.resources

    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var visibility: Int = GONE

    // Lapisan Compose menggambar ulang setiap frame, jadi tidak ada yang perlu dijadwalkan.
    fun postInvalidateOnAnimation() = Unit

    fun invalidate() = Unit

    protected open fun onDraw(canvas: Canvas) = Unit

    fun dispatchDraw(canvas: Canvas, width: Int, height: Int) {
        this.width = width
        this.height = height
        if (visibility == VISIBLE) onDraw(canvas)
    }

    companion object {
        const val VISIBLE = 0
        const val GONE = 8
    }
}
