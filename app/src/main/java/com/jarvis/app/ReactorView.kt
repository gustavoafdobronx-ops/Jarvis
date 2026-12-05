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
    private val tickPts = FloatArray(480)
    private var cx = 0f
    private var cy = 0f
    private var r = 0f

    private fun al(c: Int, a: Int): Int = (c and 0x00ffffff) or (a shl 24)

    private fun setBox(f: Float) {
        box.set(cx - r * f, cy - r * f, cx + r * f, cy + r * f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f
        cy = h / 2f
        r = minOf(w, h) / 2f - 3f
        for (i in 0 until 120) {
            val ang = Math.toRadians(i * 3.0)
            val len = if (i % 5 == 0) 0.07f else 0.035f
            val x = Math.sin(ang).toFloat()
            val y = -Math.cos(ang).toFloat()
            tickPts[i * 4] = cx + x * r * 0.94f
            tickPts[i * 4 + 1] = cy + y * r * 0.94f
            tickPts[i * 4 + 2] = cx + x * r * (0.94f - len)
            tickPts[i * 4 + 3] = cy + y * r * (0.94f - len)
        }
    }

    override fun onDraw(c: Canvas) {
        val s = (System.nanoTime() - t0) / 1_000_000_000f
        val a = s * (if (active) 1.8f else 1f)
        val main = Color.parseColor(if (active) "#ff6a5d" else "#19e3ff")
        val pale = Color.parseColor(if (active) "#ffb3ab" else "#a6f6ff")
        val acc = Color.parseColor("#ffb020")

        // brilho de fundo
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(al(main, 0), al(main, 0x10), al(main, 0x50)),
            floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, p)
        p.shader = null

        p.style = Paint.Style.STROKE

        // anel externo fino
        p.strokeWidth = r * 0.012f
        p.color = al(main, 220)
        c.drawCircle(cx, cy, r, p)

        // marcas girando bem devagar
        p.strokeWidth = r * 0.008f
        p.color = al(main, 200)
        c.save()
        c.rotate(a * 2f, cx, cy)
        c.drawLines(tickPts, p)
        c.restore()

        // 3 arcos longos (sentido contrário)
        p.strokeWidth = r * 0.035f
        p.color = al(pale, 230)
        setBox(0.86f)
        for (i in 0..2) c.drawArc(box, -a * 4f + i * 120f + 10f, 70f, false, p)

        // anel tracejado
        p.strokeWidth = r * 0.02f
        p.color = al(main, 170)
        setBox(0.78f)
        for (i in 0 until 36) c.drawArc(box, a * 6f + i * 10f, 5f, false, p)

        // faixa larga transparente
        p.strokeWidth = r * 0.10f
        p.color = al(main, 70)
        setBox(0.66f)
        c.drawArc(box, a * 5f - 60f, 150f, false, p)
        c.drawArc(box, a * 5f + 140f, 60f, false, p)
        p.strokeWidth = r * 0.012f
        p.color = al(pale, 230)
        setBox(0.72f)
        c.drawArc(box, a * 5f - 60f, 150f, false, p)

        // arco dourado com pontinhos
        p.strokeWidth = r * 0.022f
        p.color = acc
        setBox(0.57f)
        val start = -a * 7f + 20f
        c.drawArc(box, start, 40f, false, p)
        p.style = Paint.Style.FILL
        for (i in 0..3) {
            val ang = Math.toRadians((start + 50f + i * 8f).toDouble())
            c.drawCircle(
                cx + (r * 0.57f * Math.cos(ang)).toFloat(),
                cy + (r * 0.57f * Math.sin(ang)).toFloat(),
                r * 0.012f, p
            )
        }
        p.style = Paint.Style.STROKE

        // anel interno
        p.strokeWidth = r * 0.01f
        p.color = al(main, 200)
        c.drawCircle(cx, cy, r * 0.5f, p)
        p.strokeWidth = r * 0.03f
        p.color = al(pale, 200)
        setBox(0.44f)
        for (i in 0..3) c.drawArc(box, a * 9f + i * 90f, 38f, false, p)

        // anel fino em volta do núcleo
        p.strokeWidth = r * 0.008f
        p.color = al(main, 160)
        c.drawCircle(cx, cy, r * 0.34f, p)

        if (label) {
            txt.textSize = r * 0.17f
            txt.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            txt.textAlign = Paint.Align.CENTER
            txt.color = Color.WHITE
            txt.setShadowLayer(r * 0.06f, 0f, 0f, main)
            c.drawText("J.A.R.V.I.S", cx, cy - (txt.descent() + txt.ascent()) / 2f, txt)
        } else {
            val pulse = 0.85f + 0.15f * Math.sin(s.toDouble() * 2.2).toFloat()
            val rad = r * 0.30f * pulse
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
