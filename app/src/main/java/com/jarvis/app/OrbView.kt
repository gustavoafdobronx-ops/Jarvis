package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.min
import kotlin.math.sin

// Logo J.A.R.V.I.S com um brilho azul que pisca e respira.
// Quando "active" é true (Jarvis falando/ouvindo), o brilho pisca mais forte e mais rápido.
class OrbView(ctx: Context) : View(ctx) {
    var active = false

    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var glowShader: RadialGradient? = null
    private val clip = Path()
    private val src = Rect()
    private val dst = RectF()
    private var t = 0f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val rad = min(w, h) / 2f
        if (rad > 0f) {
            glowShader = RadialGradient(
                w / 2f, h / 2f, rad,
                intArrayOf(Color.argb(0, 40, 180, 255), Color.argb(200, 60, 200, 255), Color.TRANSPARENT),
                floatArrayOf(0.6f, 0.82f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val m = min(w, h)

        t += if (active) 0.09f else 0.03f
        val pulse = 1f + (if (active) 0.05f else 0.015f) * sin(t * 1.5f)
        // o azul fica piscando
        val blink = 0.5f + 0.5f * (0.5f + 0.5f * sin(t * (if (active) 2.4f else 1.2f)))

        val gs = glowShader
        if (gs != null) {
            glow.shader = gs
            glow.alpha = (255 * blink).toInt()
            c.drawCircle(cx, cy, m * 0.5f * pulse, glow)
        }

        val r = m * 0.41f * pulse
        val bmp = Art.logo
        src.set(0, 0, bmp.width, bmp.height)
        dst.set(cx - r, cy - r, cx + r, cy + r)
        clip.reset()
        clip.addCircle(cx, cy, r, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        c.drawBitmap(bmp, src, dst, img)
        c.restore()

        // Só continua animando enquanto estiver visível na tela
        postInvalidateOnAnimation()
    }
}
