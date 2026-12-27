package androidx.core.graphics.drawable

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.flaxbytz.newyear.desktop.VectorArt

fun Drawable.toBitmap(width: Int, height: Int): Bitmap = VectorArt.rasterize(name, width, height)
