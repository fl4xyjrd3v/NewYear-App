package com.flaxbytz.newyear

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

abstract class BaseActivity : AppCompatActivity() {

    private var dynamicColorAtCreate = true

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        dynamicColorAtCreate = Prefs.dynamicColor(this)
    }

    override fun onResume() {
        super.onResume()
        // Layar lain mungkin mengubah pilihan warna dinamis saat layar ini di belakang.
        if (Prefs.dynamicColor(this) != dynamicColorAtCreate) recreate()
    }

    /** Memberi padding seukuran status bar, navigation bar, dan keyboard. */
    protected fun applySystemBarInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    protected fun showToast(@StringRes resId: Int) = showToast(getString(resId))

    protected fun showToast(message: String) {
        val duration = if (Prefs.toastLong(this)) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        Toast.makeText(this, message, duration).show()
    }
}
