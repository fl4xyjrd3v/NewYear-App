package android.util

class DisplayMetrics(val density: Float) {
    val scaledDensity: Float get() = density
}

object TypedValue {
    const val COMPLEX_UNIT_SP = 2

    fun applyDimension(unit: Int, value: Float, metrics: DisplayMetrics): Float =
        value * if (unit == COMPLEX_UNIT_SP) metrics.scaledDensity else metrics.density
}
