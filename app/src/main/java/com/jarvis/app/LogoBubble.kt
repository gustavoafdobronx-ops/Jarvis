package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import kotlin.math.min
import kotlin.math.sin

// Bolinha do canto da tela: o logo J.A.R.V.I.S redondo, com um anel azul que pisca quando ele está ouvindo/falando.
class LogoBubble(ctx: Context) : View(ctx) {
    var active = false

    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val src = Rect()
    private val dst = RectF()
    private val dens = resources.displayMetrics.density
    private var t = 0f

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = min(w, h) / 2f - 3f * dens

        t += if (active) 0.12f else 0.03f
        val blink = if (active) 0.5f + 0.5f * sin(t * 2.4f) else 0.75f

        val bmp = Art.logo
        src.set(0, 0, bmp.width, bmp.height)
        dst.set(cx - r, cy - r, cx + r, cy + r)
        clip.reset()
        clip.addCircle(cx, cy, r, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        c.drawBitmap(bmp, src, dst, img)
        c.restore()

        ring.style = Paint.Style.STROKE
        ring.strokeWidth = 2f * dens
        ring.color = Color.argb((255 * blink).toInt(), 61, 224, 255)
        c.drawCircle(cx, cy, r, ring)

        postInvalidateOnAnimation()
    }
}
