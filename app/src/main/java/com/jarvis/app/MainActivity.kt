package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private var asked = false
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private val idle = "OUVINDO · DIGA \"JARVIS\""
    private val cyan = Color.parseColor("#3de0ff")
    private val soft = Color.parseColor("#d8f6ff")
    private val dim = Color.parseColor("#9be9ff")

    private fun box(fill: Int, stroke: Int, radius: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.setStroke(3, stroke)
        g.cornerRadius = radius
        return g
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val p = (16 * d).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#B01a6e9c"), Color.parseColor("#E0050e1a"))
        )
        root.setPadding(p, p * 2, p, p)

        reactor = ReactorView(this, true)
        val rp = LinearLayout.LayoutParams((250 * d).toInt(), (250 * d).toInt())
        rp.gravity = Gravity.CENTER_HORIZONTAL
        root.addView(reactor, rp)

        status = TextView(this)
        status.text = idle
        status.textSize = 12f
        status.letterSpacing = 0.2f
        status.typeface = Typeface.MONOSPACE
        status.setTextColor(dim)
        status.gravity = Gravity.CENTER
        root.addView(status)

        scroll = ScrollView(this)
        log = TextView(this)
        log.textSize = 15f
        log.typeface = Typeface.MONOSPACE
        log.setTextColor(soft)
        log.setPadding(p, p, p, p)
        log.background = box(Color.parseColor("#800a1c30"), Color.parseColor("#8812486b"), 24f)
        scroll.addView(log)
        val sp = LinearLayout.LayoutParams(-1, 0, 1f)
        sp.topMargin = p
        root.addView(scroll, sp)

        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, p, 0, 0)

        input = EditText(this)
        input.hint = "Ou escreva um comando..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.background = box(Color.parseColor("#990b1a2b"), Color.parseColor("#8812486b"), 100f)
        input.setPadding(p, p / 2, p, p / 2)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))

        val go = TextView(this)
        go.text = "➤"
        go.textSize = 20f
        go.gravity = Gravity.CENTER
        go.setTextColor(cyan)
        go.background = box(Color.parseColor("#990b1a2b"), cyan, 200f)
        val lp = LinearLayout.LayoutParams((52 * d).toInt(), (52 * d).toInt())
        lp.leftMargin = (8 * d).toInt()
        go.layoutParams = lp
        go.setOnClickListener { send() }
        row.addView(go)
        root.addView(row)

        setContentView(root)
        tts = TextToSpeech(this, this)
    }

    override fun onResume() {
        super.onResume()
        OverlayService.bubble?.visibility = View.INVISIBLE
        if (Settings.canDrawOverlays(this)) {
            try {
                startForegroundService(Intent(this, OverlayService::class.java))
            } catch (e: Exception) {
            }
        }
        startListening()
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            try {
                startForegroundService(Intent(this, ListenService::class.java))
            } catch (e: Exception) {
            }
        } else if (!asked) {
            asked = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        startListening()
    }

    override fun onStop() {
        super.onStop()
        OverlayService.bubble?.visibility = View.VISIBLE
    }

    override fun onInit(s: Int) {
        if (s == TextToSpeech.SUCCESS) {
            tts.language = Locale("pt", "BR")
            ttsReady = true
        }
        status.text = "PROCESSANDO..."
        Brain.briefingAsync(this) {
            say(it)
            status.text = idle
        }
        if (!Settings.canDrawOverlays(this)) {
            add("JARVIS ▸ Para ficar flutuando na tela, ative o Jarvis na lista de sobreposição.", cyan)
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun add(t: String, color: Int) {
        val s = SpannableString(t + "\n\n")
        s.setSpan(ForegroundColorSpan(color), 0, s.length, 0)
        log.append(s)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun say(t: String) {
        add("JARVIS ▸ $t", cyan)
        if (ttsReady) tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "m")
    }

    private fun send() {
        val t = input.text.toString().trim()
        input.setText("")
        if (t.isNotEmpty()) {
            add("VOCÊ ▸ $t", soft)
            status.text = "PROCESSANDO..."
            Brain.runAsync(this, t) {
                say(it)
                status.text = idle
            }
        }
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
