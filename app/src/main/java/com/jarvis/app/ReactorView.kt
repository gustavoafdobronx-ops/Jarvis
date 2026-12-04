package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View

class ReactorView(ctx: Context, private val label: Boolean) : View(ctx) {
    var active = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val t0 = System.nanoTime()

    private fun al(c: Int, a: Int): Int = (c and 0x00ffffff) or (a shl 24)

    private fun setBox(cx: Float, cy: Float, rad: Float) {
        box.set(cx - rad, cy - rad, cx + rad, cy + rad)
    }

    override fun onDraw(c: Canvas) {
        val s = (System.nanoTime() - t0) / 1_000_000_000f
        val k = if (active) 2.4f else 1f
        val a = s * 36f * k
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 3f
        val main = Color.parseColor(if (active) "#ff6a5d" else "#3de0ff")
        val pale = Color.parseColor(if (active) "#ffb3ab" else "#a8f0ff")
        val gold = Color.parseColor("#ffc233")

        p.style = Paint.Style.FILL
        p.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(al(main, 0), al(main, 0x18), al(main, 0x60)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, p)
        p.shader = null

        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.015f
        p.color = al(main, 200)
        c.drawCircle(cx, cy, r, p)

        p.strokeWidth = r * 0.05f
        p.color = al(pale, 230)
        setBox(cx, cy, r * 0.94f)
        for (i in 0..2) c.drawArc(box, -a * 0.6f + i * 120f, 80f, false, p)

        p.strokeWidth = r * 0.01f
        p.color = al(main, 220)
        c.save()
        c.rotate(a * 0.3f, cx, cy)
        for (i in 0 until 72) {
            val len = if (i % 6 == 0) 0.07f else 0.04f
            c.drawLine(cx, cy - r * 0.86f, cx, cy - r * (0.86f - len), p)
            c.rotate(5f, cx, cy)
        }
        c.restore()

        p.strokeWidth = r * 0.13f
        p.color = al(main, 110)
        setBox(cx, cy, r * 0.7f)
        c.drawArc(box, a * 0.8f - 100f, 160f, false, p)
        p.strokeWidth = r * 0.02f
        p.color = al(pale, 240)
        setBox(cx, cy, r * 0.78f)
        c.drawArc(box, a * 0.8f - 100f, 160f, false, p)

        p.strokeWidth = r * 0.025f
        p.color = gold
        setBox(cx, cy, r * 0.6f)
        c.drawArc(box, a * 0.8f + 70f, 45f, false, p)
        p.style = Paint.Style.FILL
        for (i in 0..3) {
            val ang = Math.toRadians((a * 0.8f - 80f + i * 14f).toDouble())
            c.drawCircle(
                cx + (r * 0.6f * Math.cos(ang)).toFloat(),
                cy + (r * 0.6f * Math.sin(ang)).toFloat(),
                r * 0.014f, p
            )
        }

        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.012f
        p.color = al(main, 200)
        c.drawCircle(cx, cy, r * 0.5f, p)
        p.strokeWidth = r * 0.04f
        p.color = al(pale, 200)
        setBox(cx, cy, r * 0.45f)
        for (i in 0..3) c.drawArc(box, -a * 1.4f + i * 90f, 40f, false, p)

        if (label) {
            txt.textSize = r * 0.17f
            txt.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            txt.textAlign = Paint.Align.CENTER
            txt.color = Color.WHITE
            txt.setShadowLayer(r * 0.06f, 0f, 0f, main)
            c.drawText("J.A.R.V.I.S", cx, cy - (txt.descent() + txt.ascent()) / 2f, txt)
        } else {
            val pulse = 0.8f + 0.2f * Math.sin(s.toDouble() * 4).toFloat()
            val rad = r * 0.32f * pulse
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(
                cx, cy, rad,
                intArrayOf(Color.WHITE, main, al(main, 0)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, rad, p)
            p.shader = null
        }
        postInvalidateOnAnimation()
    }
}
