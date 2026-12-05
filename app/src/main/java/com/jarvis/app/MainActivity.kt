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
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private var asked = false
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var inputRow: LinearLayout
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private lateinit var clock: TextView
    private val idle = "OUVINDO · DIGA \"JARVIS\""
    private val cyan = Color.parseColor("#3de0ff")
    private val soft = Color.parseColor("#d8f6ff")
    private val dim = Color.parseColor("#7fd8ee")

    private val handler = Handler(Looper.getMainLooper())
    private val brt = TimeZone.getTimeZone("America/Sao_Paulo")
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR"))
    private val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale("pt", "BR"))

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            clock.text = timeFmt.format(now) + "\n" + dateFmt.format(now).uppercase()
            handler.postDelayed(this, 1000)
        }
    }

    private val calm = Runnable {
        reactor.active = false
        status.text = idle
    }

    private fun box(fill: Int, stroke: Int, radius: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.setStroke(3, stroke)
        g.cornerRadius = radius
        return g
    }

    private fun circle(label: String, dp: Int, d: Float): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 24f
        b.gravity = Gravity.CENTER
        b.setTextColor(cyan)
        b.background = box(Color.parseColor("#990b1a2b"), cyan, 200f)
        b.layoutParams = LinearLayout.LayoutParams((dp * d).toInt(), (dp * d).toInt())
        return b
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        timeFmt.timeZone = brt
        dateFmt.timeZone = brt
        val d = resources.displayMetrics.density
        val p = (16 * d).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.gradientType = GradientDrawable.RADIAL_GRADIENT
        bg.gradientRadius = 900 * d
        bg.setGradientCenter(0.5f, 0.3f)
        bg.colors = intArrayOf(
            Color.parseColor("#0b4fa8"),
            Color.parseColor("#031a3a"),
            Color.parseColor("#01040a")
        )
        root.background = bg
        root.setPadding(p, p * 2, p, p)

        // Cantos de cima (HUD)
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL

        val title = TextView(this)
        title.text = "J.A.R.V.I.S\nSISTEMA ONLINE"
        title.textSize = 11f
        title.letterSpacing = 0.15f
        title.typeface = Typeface.MONOSPACE
        title.setTextColor(cyan)
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f))

        clock = TextView(this)
        clock.textSize = 11f
        clock.letterSpacing = 0.15f
        clock.typeface = Typeface.MONOSPACE
        clock.setTextColor(cyan)
        clock.gravity = Gravity.END
        top.addView(clock, LinearLayout.LayoutParams(-2, -2))
        root.addView(top)

        // Núcleo no centro
        reactor = ReactorView(this, false)
        val rp = LinearLayout.LayoutParams((280 * d).toInt(), (280 * d).toInt())
        rp.gravity = Gravity.CENTER_HORIZONTAL
        rp.topMargin = p
        root.addView(reactor, rp)

        status = TextView(this)
        status.text = idle
        status.textSize = 12f
        status.letterSpacing = 0.2f
        status.typeface = Typeface.MONOSPACE
        status.setTextColor(dim)
        status.gravity = Gravity.CENTER
        root.addView(status)

        // Conversa
        scroll = ScrollView(this)
        log = TextView(this)
        log.textSize = 14f
        log.typeface = Typeface.MONOSPACE
        log.setTextColor(soft)
        log.setPadding(p, p, p, p)
        log.background = box(Color.parseColor("#66071426"), Color.parseColor("#6612486b"), 24f)
        scroll.addView(log)
        val sp = LinearLayout.LayoutParams(-1, 0, 1f)
        sp.topMargin = p
        root.addView(scroll, sp)

        // Campo de texto (escondido até tocar no botão do teclado)
        inputRow = LinearLayout(this)
        inputRow.gravity = Gravity.CENTER_VERTICAL
        inputRow.setPadding(0, p, 0, 0)
        inputRow.visibility = View.GONE

        input = EditText(this)
        input.hint = "Escreva um comando..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.background = box(Color.parseColor("#990b1a2b"), Color.parseColor("#8812486b"), 100f)
        input.setPadding(p, p / 2, p, p / 2)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        inputRow.addView(input, LinearLayout.LayoutParams(0, -2, 1f))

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
        inputRow.addView(go)
        root.addView(inputRow)

        // Botões dos cantos de baixo: teclado (esquerda) e voz (direita)
        val bottom = LinearLayout(this)
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.setPadding(0, p, 0, 0)

        val kb = circle("⌨", 52, d)
        kb.setOnClickListener { toggleInput() }
        bottom.addView(kb)

        bottom.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        val mic = circle("🎤", 68, d)
        mic.background = box(Color.parseColor("#331a6e9c"), cyan, 200f)
        mic.setOnClickListener { wakeMic() }
        bottom.addView(mic)
        root.addView(bottom)

        setContentView(root)
        handler.post(tick)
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

    // Botão de voz: acorda o Jarvis sem precisar falar "Jarvis"
    private fun wakeMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            try {
                val i = Intent(this, ListenService::class.java)
                i.action = "WAKE"
                startForegroundService(i)
            } catch (e: Exception) {
            }
            reactor.active = true
            status.text = "OUVINDO... FALE AGORA"
            handler.removeCallbacks(calm)
            handler.postDelayed(calm, 8000)
        } else {
            startListening()
        }
    }

    private fun toggleInput() {
        val show = inputRow.visibility != View.VISIBLE
        inputRow.visibility = if (show) View.VISIBLE else View.GONE
        val imm = getSystemService(InputMethodManager::class.java)
        if (show) {
            input.post {
                input.requestFocus()
                imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
            }
        } else {
            imm.hideSoftInputFromWindow(input.windowToken, 0)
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
            reactor.active = true
            Brain.runAsync(this, t) {
                say(it)
                reactor.active = false
                status.text = idle
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        tts.shutdown()
        super.onDestroy()
    }
}
