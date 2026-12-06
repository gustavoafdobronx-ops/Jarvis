package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Nuvem de pontinhos que respira (igual a do vídeo).
// Parado: pontos brancos/cinza, calmo. Quando "active" é true (Jarvis ouvindo/falando):
// fica verde-água, o contorno ondula forte e os pontos da borda "arrepiam" pra fora.
// Usa a mesma interface do OrbView antiga (var active), então é só trocar no MainActivity.
class ParticleOrbView(ctx: Context) : View(ctx) {
    var active = false

    private val n = 2200
    private val groups = 3
    private val dens = resources.displayMetrics.density

    // dados fixos de cada partícula
    private val cosT = FloatArray(n)
    private val sinT = FloatArray(n)
    private val rho = FloatArray(n)      // posição relativa (0 = centro, 1 = borda)
    private val spike = FloatArray(n)    // quanto ela "arrepia" pra fora
    private val speed = FloatArray(n)
    private val phase = FloatArray(n)
    private val tIdx = IntArray(n)       // índice na tabela do contorno
    private val grp = IntArray(n)

    private val pts = Array(groups) { FloatArray(n * 2) }
    private val cnt = IntArray(groups)
    private val rTab = FloatArray(TAB)

    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowShader: RadialGradient? = null

    private var cx = 0f
    private var cy = 0f
    private var base = 0f
    private val t0 = System.nanoTime()
    private var last = t0
    private var energy = 0.35f   // 0.35 parado ... 1 falando
    private var act = 0f         // 0 cinza ... 1 verde

    init {
        val rnd = Random(7)
        for (i in 0 until n) {
            val a = rnd.nextFloat() * (2 * PI).toFloat()
            cosT[i] = cos(a)
            sinT[i] = sin(a)
            tIdx[i] = ((a / (2 * PI)) * TAB).toInt().coerceIn(0, TAB - 1)
            // 62% na borda (mais denso e fofinho), o resto espalhado por dentro
            rho[i] = if (rnd.nextFloat() < 0.62f) {
                0.80f + 0.28f * Math.abs(rnd.nextGaussian().toFloat()).coerceAtMost(1.6f) / 1.6f +
                    (rnd.nextFloat() - 0.5f) * 0.06f
            } else {
                Math.sqrt(rnd.nextDouble()).toFloat() * 0.85f
            }
            val u = rnd.nextFloat()
            spike[i] = u * u
            speed[i] = 0.6f + rnd.nextFloat() * 1.8f
            phase[i] = rnd.nextFloat() * 6.2832f
            grp[i] = i % groups
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        cx = w / 2f
        cy = h / 2f
        base = min(w, h) / 2f * 0.62f
        val gr = min(w, h) / 2f
        if (gr > 0f) {
            glowShader = RadialGradient(
                cx, cy, gr,
                intArrayOf(Color.argb(0, 60, 255, 190), Color.argb(90, 60, 255, 190), Color.TRANSPARENT),
                floatArrayOf(0.35f, 0.68f, 1f), Shader.TileMode.CLAMP
            )
        }
    }

    private fun lerp(a: Int, b: Int, k: Float) = (a + (b - a) * k).toInt()

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        val s = (now - t0) / 1e9f

        // suaviza a troca parado <-> falando
        val tgt = if (active) 1f else 0.35f
        energy += (tgt - energy) * (1f - Math.exp(-dt * 4.0).toFloat())
        act += ((if (active) 1f else 0f) - act) * (1f - Math.exp(-dt * 3.0).toFloat())
        val pulse = if (active) 0.5f + 0.5f * sin(s * 7f) * sin(s * 2.3f + 1f) else 0f

        // contorno ondulado (tabela com TAB ângulos)
        val amp = 0.05f + 0.13f * energy + 0.05f * pulse
        for (k in 0 until TAB) {
            val a = k * (2f * PI.toFloat() / TAB)
            rTab[k] = 1f +
                amp * sin(3f * a + s * 1.1f) +
                amp * 0.75f * sin(5f * a - s * 1.7f) +
                amp * 0.5f * sin(2f * a + s * 0.6f + 1.3f) +
                amp * 0.35f * sin(8f * a + s * 2.4f)
        }

        // brilho de fundo (só aparece verde quando ativo)
        val gs = glowShader
        if (gs != null) {
            glow.shader = gs
            glow.alpha = (200 * act * (0.6f + 0.4f * energy)).toInt()
            c.drawCircle(cx, cy, min(width, height) / 2f, glow)
        }

        java.util.Arrays.fill(cnt, 0)
        val breathe = 1f + 0.025f * sin(s * 1.4f) + 0.03f * pulse
        for (i in 0 until n) {
            val edge = rho[i]
            val r = base * breathe * rTab[tIdx[i]]
            // pontinhos da borda "arrepiam" pra fora, mais forte quando está falando
            val w = 0.5f + 0.5f * sin(s * speed[i] + phase[i])
            val out = 1f + spike[i] * (0.10f + 0.55f * energy) * w * (if (edge > 0.75f) 1f else 0.25f)
            // um tremidinho por dentro
            val jit = (1f - edge) * 0.04f * sin(s * speed[i] * 1.7f + phase[i])
            val rr = r * (edge * out + jit)
            val g = grp[i]
            val k = cnt[g]
            pts[g][k] = cx + cosT[i] * rr
            pts[g][k + 1] = cy + sinT[i] * rr
            cnt[g] = k + 2
        }

        c.save()
        c.rotate(s * 6f, cx, cy)   // gira bem devagar
        // cinza-branco -> verde água
        val rC = lerp(205, 90, act)
        val gC = lerp(215, 255, act)
        val bC = lerp(220, 205, act)
        val sizes = floatArrayOf(1.7f, 1.2f, 0.9f)
        val alphas = intArrayOf(235, 170, 120)
        for (g in 0 until groups) {
            dot.strokeWidth = sizes[g] * dens
            dot.color = Color.argb(alphas[g], rC, gC, bC)
            c.drawPoints(pts[g], 0, cnt[g], dot)
        }
        c.restore()

        postInvalidateOnAnimation()
    }

    companion object {
        private const val TAB = 360
    }
}
