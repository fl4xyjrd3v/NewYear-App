package android.content

import android.content.res.Resources
import android.graphics.drawable.Drawable

class Context(val resources: Resources, private val drawables: (Int) -> Drawable?) {
    fun getDrawable(id: Int): Drawable? = drawables(id)
}
