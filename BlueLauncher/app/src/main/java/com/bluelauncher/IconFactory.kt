package com.bluelauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Рисует иконки в «сквиркле» (плавный квадрат) как в One UI. */
object IconFactory {

    private fun squircle(size: Int): Path {
        val path = Path()
        val r = size / 2f
        val steps = 200
        for (i in 0..steps) {
            val t = 2.0 * Math.PI * i / steps
            val c = cos(t)
            val s = sin(t)
            val x = r + r * (sign(c) * abs(c).pow(0.5)).toFloat()
            val y = r + r * (sign(s) * abs(s).pow(0.5)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    /** Иконка без прозрачных углов (залитый квадрат) — растягиваем на всю площадь. */
    private fun fullBleed(src: Drawable): Boolean {
        val s = 32
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        src.setBounds(0, 0, s, s)
        src.draw(Canvas(b))
        val ok = listOf(b.getPixel(1, 1), b.getPixel(s - 2, 1), b.getPixel(1, s - 2), b.getPixel(s - 2, s - 2))
            .all { Color.alpha(it) > 200 }
        b.recycle()
        return ok
    }

    fun make(src: Drawable, size: Int): Bitmap {
        val content = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cc = Canvas(content)
        if (src is AdaptiveIconDrawable) {
            val ext = (size * 0.25f).toInt()
            src.background?.let {
                it.setBounds(-ext, -ext, size + ext, size + ext)
                it.draw(cc)
            }
            src.foreground?.let {
                it.setBounds(-ext, -ext, size + ext, size + ext)
                it.draw(cc)
            }
        } else if (fullBleed(src)) {
            src.setBounds(0, 0, size, size)
            src.draw(cc)
        } else {
            cc.drawColor(Color.WHITE)
            val pad = (size * 0.17f).toInt()
            src.setBounds(pad, pad, size - pad, size - pad)
            src.draw(cc)
        }

        // Сглаженная маска сквиркла
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        val path = squircle(size)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        oc.drawPath(path, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        oc.drawBitmap(content, 0f, 0f, p)
        content.recycle()

        // Тонкий контур для объёма
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = 0x14000000
        }
        oc.drawPath(path, stroke)
        return out
    }
}
