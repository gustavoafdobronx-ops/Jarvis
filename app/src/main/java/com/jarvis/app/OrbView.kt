package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Esfera de pontinhos brilhante que gira e pulsa.
// Quando "active" é true (Jarvis falando/ouvindo), ela pulsa mais forte e mais rápido.
class OrbView(ctx: Context) : View(ctx) {
    var active = false

    private val n = 450
    private val px = FloatArray(n)
    private val py = FloatArray(n)
    private val pz = FloatArray(n)
    private val phase = FloatArray(n)

    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowShader: RadialGradient? = null
    private val dens = resources.displayMetrics.density

    private var t = 0f
    private var spin = 0f
    private var amp = 0.05f

    init {
        val golden = PI * (3.0 - sqrt(5.0))
        for (i in 0 until n) {
            val y = 1f - (i / (n - 1f)) * 2f
            val r = sqrt(1f - y * y)
            val th = (golden * i).toFloat()
            px[i] = cos(th) * r
            py[i] = y
            pz[i] = sin(th) * r
            phase[i] = (i * 12.9898f) % 6.2831f
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val rad = min(w, h) / 2f
        if (rad > 0f) {
            glowShader = RadialGradient(
                w / 2f, h / 2f, rad,
                intArrayOf(Color.argb(220, 150, 245, 255), Color.argb(90, 40, 180, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val base = min(w, h) * 0.30f

        t += if (active) 0.09f else 0.03f
        spin += if (active) 0.022f else 0.008f
        val target = if (active) 0.22f else 0.05f
        amp += (target - amp) * 0.08f
        val pulse = 1f + (if (active) 0.07f else 0.02f) * sin(t * 1.5f)

        // Brilho de fundo
        val gs = glowShader
        if (gs != null) {
            glow.shader = gs
            c.drawCircle(cx, cy, min(w, h) * 0.5f * pulse, glow)
        }

        val cs = cos(spin)
        val sn = sin(spin)
        val tilt = 0.35f
        val ct = cos(tilt)
        val st = sin(tilt)

        for (i in 0 until n) {
            val disp = 1f + amp * sin(t * 2f + phase[i] * 3f)
            val x = px[i] * disp
            val y = py[i] * disp
            val z = pz[i] * disp

            // gira de lado
            val x1 = x * cs + z * sn
            val z1 = -x * sn + z * cs
            // inclina um pouco
            val y2 = y * ct - z1 * st
            val z2 = y * st + z1 * ct

            val s = 3f / (3f - z2)
            val front = ((z2 + 1f) / 2f).coerceIn(0f, 1f)
            val alpha = (60 + 195 * front).toInt()
            dot.color = Color.argb(alpha, 170, 248, 255)
            val rr = (1.1f + 2.2f * front) * dens
            c.drawCircle(cx + x1 * base * s * pulse, cy + y2 * base * s * pulse, rr, dot)
        }

        // Só continua animando enquanto estiver visível na tela
        postInvalidateOnAnimation()
    }
}
