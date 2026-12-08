package com.jarvis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {
    companion object {
        var bubble: View? = null
        var typeBox: View? = null
    }

    private var wm: WindowManager? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(ch, "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Jarvis ativo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        if (bubble == null) addBubble()
        if (typeBox == null) addTypeBox()
        return START_STICKY
    }

    private fun addBubble() {
        val d = resources.displayMetrics.density
        val size = (84 * d).toInt()
        val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = w
        val v = LogoBubble(this)
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = (16 * d).toInt()
        lp.y = (200 * d).toInt()

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x
                    sy = lp.y
                    tx = e.rawX
                    ty = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt()
                    val dy = (e.rawY - ty).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true
                    lp.x = sx + dx
                    lp.y = sy + dy
                    w.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val go = Intent(this, MainActivity::class.java)
                        go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        startActivity(go)
                    }
                }
            }
            true
        }
        v.visibility = View.INVISIBLE
        w.addView(v, lp)
        bubble = v
    }

    // Caixinha minimalista no canto: toque no ✎, escreva o comando e mande. A resposta aparece em cima e ele também fala.
    private fun addTypeBox() {
        val d = resources.displayMetrics.density
        val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val cyan = Color.parseColor("#3de0ff")
        val dim = Color.parseColor("#7fd8ee")
        val ui = Handler(Looper.getMainLooper())

        fun shape(fill: Int, radius: Float): GradientDrawable {
            val g = GradientDrawable()
            g.setColor(fill)
            g.cornerRadius = radius
            g.setStroke((1 * d).toInt(), cyan)
            return g
        }

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.END

        val reply = TextView(this)
        reply.textSize = 12f
        reply.setTextColor(Color.parseColor("#d8f6ff"))
        reply.typeface = Typeface.MONOSPACE
        reply.background = shape(Color.parseColor("#CC001018"), 14 * d)
        reply.setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
        reply.maxWidth = (270 * d).toInt()
        reply.maxLines = 5
        reply.visibility = View.GONE
        val rlp = LinearLayout.LayoutParams(-2, -2)
        rlp.bottomMargin = (6 * d).toInt()
        rlp.gravity = Gravity.END
        col.addView(reply, rlp)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val input = EditText(this)
        input.hint = "Escreva..."
        input.textSize = 13f
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.setSingleLine(true)
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        input.background = shape(Color.parseColor("#CC001018"), 20 * d)
        input.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
        input.visibility = View.GONE
        row.addView(input, LinearLayout.LayoutParams((210 * d).toInt(), (38 * d).toInt()))

        val go = TextView(this)
        go.text = "➤"
        go.textSize = 16f
        go.gravity = Gravity.CENTER
        go.setTextColor(cyan)
        go.background = shape(Color.parseColor("#CC001018"), 100 * d)
        go.visibility = View.GONE
        val glp = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt())
        glp.leftMargin = (6 * d).toInt()
        row.addView(go, glp)

        val icon = TextView(this)
        icon.text = "✎"
        icon.textSize = 16f
        icon.gravity = Gravity.CENTER
        icon.setTextColor(cyan)
        icon.background = shape(Color.parseColor("#CC001018"), 100 * d)
        val ilp = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt())
        ilp.leftMargin = (6 * d).toInt()
        row.addView(icon, ilp)
        col.addView(row, LinearLayout.LayoutParams(-2, -2))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM or Gravity.END
        lp.x = (12 * d).toInt()
        lp.y = (96 * d).toInt()
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        // Lembra onde você deixou a caixinha
        val sp = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        lp.x = sp.getInt("tbx", lp.x)
        lp.y = sp.getInt("tby", lp.y)

        val hideReply = Runnable { reply.visibility = View.GONE }
        fun setOpen(o: Boolean) {
            input.visibility = if (o) View.VISIBLE else View.GONE
            go.visibility = if (o) View.VISIBLE else View.GONE
            icon.text = if (o) "✕" else "✎"
            // Aberto: aceita teclado. Fechado: não rouba o foco de nenhum app
            lp.flags = if (o) {
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            }
            try {
                w.updateViewLayout(col, lp)
            } catch (e: Exception) {
            }
            val imm = getSystemService(InputMethodManager::class.java)
            if (o) {
                input.requestFocus()
                input.post { imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
            } else {
                imm.hideSoftInputFromWindow(input.windowToken, 0)
            }
        }

        fun send() {
            val t = input.text.toString().trim()
            input.setText("")
            if (t.isEmpty()) return
            setOpen(false)
            reply.text = "..."
            reply.visibility = View.VISIBLE
            ui.removeCallbacks(hideReply)
            Brain.runAsync(this, t) { r ->
                reply.text = r
                reply.visibility = View.VISIBLE
                ui.removeCallbacks(hideReply)
                ui.postDelayed(hideReply, 15000)
                ListenService.speak(r)
            }
        }

        // Toque abre/fecha; arrastar o ✎ muda a caixinha de lugar
        var dsx = 0
        var dsy = 0
        var dtx = 0f
        var dty = 0f
        var dmoved = false
        icon.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dsx = lp.x
                    dsy = lp.y
                    dtx = e.rawX
                    dty = e.rawY
                    dmoved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - dtx).toInt()
                    val dy = (e.rawY - dty).toInt()
                    if (!dmoved && (Math.abs(dx) > 12 * d || Math.abs(dy) > 12 * d)) dmoved = true
                    if (dmoved) {
                        // a caixinha fica ancorada embaixo à direita: mexer pra direita diminui a margem da direita
                        lp.x = maxOf(0, dsx - dx)
                        lp.y = maxOf(0, dsy - dy)
                        try {
                            w.updateViewLayout(col, lp)
                        } catch (ex: Exception) {
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dmoved) {
                        sp.edit().putInt("tbx", lp.x).putInt("tby", lp.y).apply()
                    } else {
                        setOpen(input.visibility != View.VISIBLE)
                    }
                }
            }
            true
        }
        go.setOnClickListener { send() }
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        reply.setOnClickListener { reply.visibility = View.GONE }

        // Sempre visível (inclusive na tela principal do Jarvis)
        col.visibility = View.VISIBLE
        w.addView(col, lp)
        typeBox = col
        typeWm = w
    }

    private var typeWm: WindowManager? = null

    override fun onDestroy() {
        typeBox?.let { typeWm?.removeView(it) }
        typeBox = null
        bubble?.let { wm?.removeView(it) }
        bubble = null
        super.onDestroy()
    }
}
