package com.jarvis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.sin

// Texto feito de pontinhos brilhantes (usado no número grande do clima)
class DotTextView(ctx: Context) : View(ctx) {
    var text: String = "--°"
        set(v) {
            if (v != field) {
                field = v
                dirty = true
                requestLayout()
                invalidate()
            }
        }

    var textPx: Float = 84f * resources.displayMetrics.density
        set(v) {
            field = v
            dirty = true
            requestLayout()
            invalidate()
        }

    private val dens = resources.displayMetrics.density
    private val step: Float get() = 3f * dens
    private val src = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        color = Color.WHITE
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private var xs = FloatArray(0)
    private var ys = FloatArray(0)
    private var ph = FloatArray(0)
    private var count = 0
    private var dirty = true
    private var t = 0f

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        src.textSize = textPx
        val fm = src.fontMetrics
        val tw = src.measureText(text)
        setMeasuredDimension((tw + step * 2).toInt(), (fm.descent - fm.ascent + step * 2).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        dirty = true
    }

    private fun build() {
        dirty = false
        val w = width
        val h = height
        if (w <= 0 || h <= 0) {
            count = 0
            return
        }
        src.textSize = textPx
        val fm = src.fontMetrics
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawText(text, step, step - fm.ascent, src)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        val s = step.toInt().coerceAtLeast(2)
        val lx = ArrayList<Float>()
        val ly = ArrayList<Float>()
        var y = s / 2
        while (y < h) {
            var x = s / 2
            while (x < w) {
                if ((px[y * w + x] ushr 24) > 110) {
                    lx.add(x.toFloat())
                    ly.add(y.toFloat())
                }
                x += s
            }
            y += s
        }
        count = lx.size
        xs = FloatArray(count) { lx[it] }
        ys = FloatArray(count) { ly[it] }
        ph = FloatArray(count) { (it * 12.9898f) % 6.2831f }
    }

    override fun onDraw(c: Canvas) {
        if (dirty) build()
        t += 0.08f
        val r = step * 0.42f
        for (i in 0 until count) {
            val k = 0.65f + 0.35f * sin(t + ph[i])
            dot.color = Color.argb(55, 120, 235, 255)
            c.drawCircle(xs[i], ys[i], r * 2f, dot)
            dot.color = Color.argb((150 + 100 * k).toInt().coerceIn(0, 255), 216, 246, 255)
            c.drawCircle(xs[i], ys[i], r * (0.8f + 0.3f * k), dot)
        }
        postInvalidateDelayed(60)
    }
}
