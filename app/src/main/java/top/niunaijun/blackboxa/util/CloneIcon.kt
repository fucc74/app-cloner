package top.niunaijun.blackboxa.util

import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import top.niunaijun.blackboxa.app.App

/** Icona mostrata per un clone: eventuale travestimento e pallino colorato. */
object CloneIcon {

    private const val SIZE = 192

    fun build(userId: Int, pkg: String, original: Drawable?): Drawable? {
        val mask = CloneStore.mask(userId, pkg)
        val color = CloneStore.color(userId, pkg)
        // Il travestimento vince sull'icona scelta.
        val custom = CloneStore.iconFile(userId, pkg).takeIf { mask == Mask.NONE && it.isFile }
            ?.let { BitmapFactory.decodeFile(it.path) }
        if (mask == Mask.NONE && color == 0 && custom == null) return original

        val context = App.getContext()
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (custom != null) {
            canvas.drawBitmap(custom, null, Rect(0, 0, SIZE, SIZE), paint)
        } else if (mask == Mask.NONE) {
            original?.let {
                val copy = it.constantState?.newDrawable()?.mutate() ?: it
                copy.setBounds(0, 0, SIZE, SIZE)
                copy.draw(canvas)
            }
        } else {
            paint.color = mask.background
            canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint)
            ContextCompat.getDrawable(context, mask.icon)?.let {
                it.setBounds(SIZE / 4, SIZE / 4, SIZE * 3 / 4, SIZE * 3 / 4)
                it.draw(canvas)
            }
        }
        if (color != 0) {
            val center = SIZE - 34f
            paint.color = Color.WHITE
            canvas.drawCircle(center, center, 34f, paint)
            paint.color = color
            canvas.drawCircle(center, center, 27f, paint)
        }
        return BitmapDrawable(context.resources, bitmap)
    }
}
