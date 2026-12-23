package com.flaxbytz.newyear

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.SystemClock

/** Senter lewat [CameraManager.setTorchMode], yang tidak membutuhkan izin kamera. */
class Torch(context: Context, private val handler: Handler) {

    private val manager: CameraManager? = context.getSystemService(CameraManager::class.java)
    private val cameraId: String? by lazy {
        val camera = manager ?: return@lazy null
        runCatching {
            camera.cameraIdList.firstOrNull { id ->
                camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
    private var blinkUntil = 0L
    private var lit = false

    private val toggle = object : Runnable {
        override fun run() {
            if (SystemClock.elapsedRealtime() >= blinkUntil) {
                set(false)
                return
            }
            set(!lit)
            handler.postDelayed(this, BLINK_MILLIS)
        }
    }

    /** Berkedip selama [durationMillis], lalu padam. */
    fun blink(durationMillis: Long) {
        stop()
        if (durationMillis <= 0L || cameraId == null) return
        blinkUntil = SystemClock.elapsedRealtime() + durationMillis
        toggle.run()
    }

    /** Hentikan kedipan dan padamkan senter bila kita yang menyalakannya. */
    fun stop() {
        handler.removeCallbacks(toggle)
        if (lit) set(false)
    }

    /** Nyalakan atau padamkan; false bila tidak ada lampu kilat atau kamera sedang dipakai app lain. */
    fun set(on: Boolean): Boolean {
        val camera = manager ?: return false
        val id = cameraId ?: return false
        return runCatching { camera.setTorchMode(id, on) }.onSuccess { lit = on }.isSuccess
    }

    private companion object {
        const val BLINK_MILLIS = 250L
    }
}
