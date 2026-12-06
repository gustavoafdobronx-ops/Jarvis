package com.jarvis.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import kotlin.math.max
import kotlin.math.sin

// Papel de parede da tela inicial: o centro dos anéis fica exatamente atrás da bolinha
// (segue ela se ela mudar de lugar) e o fundo fica se mexendo devagar:
// respira (zoom leve), gira alguns graus e flutua um pouquinho.
// O movimento aumenta quando o Jarvis está falando (lê o "active" da bolinha).
class WallView(ctx: Context, private val target: ParticleOrbView) : View(ctx) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 153 }
    private val m = Matrix()
    private val t0 = System.nanoTime()
    private var energy = 1f

    override fun onDraw(c: Canvas) {
        val bmp = Art.wall
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) { postInvalidateOnAnimation(); return }
        val s = (System.nanoTime() - t0) / 1e9f
        energy += ((if (target.active) 1.8f else 1f) - energy) * 0.04f

        // centro da bolinha (as duas views estão dentro do mesmo FrameLayout)
        val tx = if (target.width > 0) target.left + target.translationX + target.width / 2f else w / 2f
        val ty = if (target.height > 0) target.top + target.translationY + target.height / 2f else h / 2f

        val hw = bmp.width / 2f
        val hh = bmp.height / 2f
        // zoom mínimo pra imagem cobrir a tela inteira com o centro na bolinha (+ folga pro movimento)
        val cover = max(max(tx, w - tx) / hw, max(ty, h - ty) / hh) * 1.12f
        val zoom = cover * (1f + 0.035f * energy * sin(s * 0.5f))
        val rot = 3f * energy * sin(s * 0.23f)
        val dx = 6f * energy * sin(s * 0.31f)
        val dy = 4f * energy * sin(s * 0.27f + 1f)

        m.reset()
        m.postTranslate(-hw, -hh)
        m.postScale(zoom, zoom)
        m.postRotate(rot)
        m.postTranslate(tx + dx, ty + dy)
        c.drawBitmap(bmp, m, paint)

        postInvalidateOnAnimation()
    }
}
