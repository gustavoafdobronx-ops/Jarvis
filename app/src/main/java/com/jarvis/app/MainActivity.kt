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
    private lateinit var hud: LinearLayout
    private lateinit var msgs: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var reactor: OrbView
    private lateinit var bg: View
    private lateinit var status: TextView
    private lateinit var clock: TextView
    private var density = 1f
    private val idle = "BATA 2 PALMAS · DIGA \"JARVIS\""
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

    // Some a interface depois de um tempo sem conversa
    private val sleep = object : Runnable {
        override fun run() {
            // Se tem texto digitado no campo, não some ainda
            if (input.text.isNotEmpty()) {
                handler.postDelayed(this, 5000)
                return
            }
            reactor.active = false
            status.text = idle
            hud.animate().cancel()
            hud.animate().alpha(0f).setDuration(700).withEndAction {
                hud.visibility = View.INVISIBLE
            }.start()
            bg.animate().cancel()
            bg.animate().alpha(0f).setDuration(700).withEndAction {
                bg.visibility = View.INVISIBLE
            }.start()
        }
    }

    private fun wake() {
        handler.removeCallbacks(sleep)
        hud.animate().cancel()
        hud.visibility = View.VISIBLE
        hud.animate().alpha(1f).setDuration(250).start()
        bg.animate().cancel()
        bg.visibility = View.VISIBLE
        bg.animate().alpha(1f).setDuration(350).start()
        handler.postDelayed(sleep, 20000)
    }

    private fun box(fill: Int, stroke: Int, radius: Float, sw: Int = 3): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.setStroke(sw, stroke)
        g.cornerRadius = radius
        return g
    }

    private fun circle(label: String, dp: Int, d: Float): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 24f
        b.gravity = Gravity.CENTER
        b.setTextColor(cyan)
        b.background = box(Color.parseColor("#661a2b3b"), cyan, 200f)
        b.layoutParams = LinearLayout.LayoutParams((dp * d).toInt(), (dp * d).toInt())
        b.alpha = 0.7f
        return b
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        )
        timeFmt.timeZone = brt
        dateFmt.timeZone = brt
        density = resources.displayMetrics.density
        val d = density
        val p = (16 * d).toInt()

        // Fundo totalmente transparente: aparece o papel de parede e os apps atrás
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(p, p * 2, p, p)

        // Interface que acorda e dorme
        hud = LinearLayout(this)
        hud.orientation = LinearLayout.VERTICAL
        hud.setPadding(p / 2, p / 2, p / 2, p / 2)
        hud.alpha = 0f
        hud.visibility = View.INVISIBLE
        root.addView(hud, LinearLayout.LayoutParams(-1, 0, 1f))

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
        hud.addView(top)

        reactor = OrbView(this)
        val rp = LinearLayout.LayoutParams((250 * d).toInt(), (250 * d).toInt())
        rp.gravity = Gravity.CENTER_HORIZONTAL
        rp.topMargin = p
        hud.addView(reactor, rp)

        status = TextView(this)
        status.text = idle
        status.textSize = 12f
        status.letterSpacing = 0.2f
        status.typeface = Typeface.MONOSPACE
        status.setTextColor(dim)
        status.gravity = Gravity.CENTER
        hud.addView(status)

        // Mensagens: cada uma numa caixa transparente com linha azul fina
        scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        msgs = LinearLayout(this)
        msgs.orientation = LinearLayout.VERTICAL
        scroll.addView(msgs, LinearLayout.LayoutParams(-1, -2))
        val sp = LinearLayout.LayoutParams(-1, 0, 1f)
        sp.topMargin = p
        hud.addView(scroll, sp)

        // Linha de baixo: campo de texto SEMPRE aberto + botão enviar + microfone
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.setPadding(0, p, 0, 0)

        input = EditText(this)
        input.hint = "Escreva um comando..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.background = box(Color.parseColor("#99071426"), cyan, 100f, 2)
        input.setPadding(p, p / 2, p, p / 2)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        input.setOnFocusChangeListener { _, focused -> if (focused) wake() }
        bottom.addView(input, LinearLayout.LayoutParams(0, -2, 1f))

        val go = TextView(this)
        go.text = "➤"
        go.textSize = 20f
        go.gravity = Gravity.CENTER
        go.setTextColor(cyan)
        go.background = box(Color.parseColor("#99071426"), cyan, 200f)
        val lp = LinearLayout.LayoutParams((52 * d).toInt(), (52 * d).toInt())
        lp.leftMargin = (8 * d).toInt()
        go.layoutParams = lp
        go.setOnClickListener { send() }
        bottom.addView(go)

        val mic = circle("🎤", 64, d)
        val mlp = LinearLayout.LayoutParams((64 * d).toInt(), (64 * d).toInt())
        mlp.leftMargin = (8 * d).toInt()
        mic.layoutParams = mlp
        mic.setOnClickListener { wakeMic() }
        bottom.addView(mic)
        root.addView(bottom)

        // Fundo azul em tela cheia (só aparece quando o Jarvis acorda)
        bg = View(this)
        bg.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#1636e6"), Color.parseColor("#0c1fb0"), Color.parseColor("#050a45"))
        )
        bg.alpha = 0f
        bg.visibility = View.INVISIBLE

        val frame = FrameLayout(this)
        frame.addView(bg, FrameLayout.LayoutParams(-1, -1))
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))

        setContentView(frame)
        handler.post(tick)
        tts = TextToSpeech(this, this)
    }

    private fun addMessage(mine: Boolean, text: String) {
        val tv = TextView(this)
        tv.text = (if (mine) "VOCÊ ▸ " else "JARVIS ▸ ") + text
        tv.textSize = 14f
        tv.typeface = Typeface.MONOSPACE
        tv.setTextColor(if (mine) soft else cyan)
        val pad = (10 * density).toInt()
        tv.setPadding(pad, pad, pad, pad)
        val stroke = (1.2f * density).toInt().coerceAtLeast(1)
        tv.background = box(Color.parseColor("#33000c1c"), cyan, 12f, stroke)
        val lp = LinearLayout.LayoutParams(-2, -2)
        lp.gravity = if (mine) Gravity.END else Gravity.START
        lp.bottomMargin = (8 * density).toInt()
        if (mine) {
            lp.leftMargin = (48 * density).toInt()
        } else {
            lp.rightMargin = (48 * density).toInt()
        }
        msgs.addView(tv, lp)
        while (msgs.childCount > 30) msgs.removeViewAt(0)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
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
        // Quando o serviço de voz ouve "Jarvis", a interface acorda e mostra a conversa
        ListenService.onWake = { wake() }
        ListenService.onMessage = { mine, text ->
            addMessage(mine, text)
            wake()
        }
        startListening()
    }

    override fun onPause() {
        ListenService.onWake = null
        ListenService.onMessage = null
        super.onPause()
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
            // Fecha o teclado, se estiver aberto
            val imm = getSystemService(InputMethodManager::class.java)
            imm.hideSoftInputFromWindow(input.windowToken, 0)
            try {
                val i = Intent(this, ListenService::class.java)
                i.action = "WAKE"
                startForegroundService(i)
            } catch (e: Exception) {
            }
            wake()
            reactor.active = true
            status.text = "OUVINDO... FALE AGORA"
            handler.removeCallbacks(calm)
            handler.postDelayed(calm, 10000)
        } else {
            startListening()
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
            // Voz mais grave e calma, mais perto do Jarvis
            tts.setPitch(0.75f)
            tts.setSpeechRate(0.92f)
            ttsReady = true
        }
        if (!Settings.canDrawOverlays(this)) {
            addMessage(false, "Para ficar flutuando na tela, ative o Jarvis na lista de sobreposição.")
            wake()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun say(t: String) {
        addMessage(false, t)
        wake()
        if (ttsReady) tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "m")
    }

    private fun send() {
        val t = input.text.toString().trim()
        input.setText("")
        if (t.isNotEmpty()) {
            // Fecha o teclado pra você ver a resposta
            val imm = getSystemService(InputMethodManager::class.java)
            imm.hideSoftInputFromWindow(input.windowToken, 0)
            addMessage(true, t)
            wake()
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
