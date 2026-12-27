package android.os

/** Jam monotonik untuk animasi dan untuk ServerTime. */
object SystemClock {
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000L

    fun uptimeMillis(): Long = elapsedRealtime()
}
