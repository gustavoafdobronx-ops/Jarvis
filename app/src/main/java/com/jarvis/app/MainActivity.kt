package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.text.Normalizer
import java.util.Locale

class ReactorView(ctx: Context) : View(ctx) {
    var active = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 10f
        val col = if (active) Color.parseColor("#ff5a4d") else Color.parseColor("#3de0ff")
        t += if (active) 6f else 2f

        p.shader = null
        p.style = Paint.Style.STROKE
        p.color = col
        p.strokeWidth = 3f
        c.drawCircle(cx, cy, r, p)

        p.strokeWidth = 9f
        val r1 = RectF(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f)
        for (i in 0..2) c.drawArc(r1, t + i * 120f, 70f, false, p)

        p.strokeWidth = 4f
        val r2 = RectF(cx - r * 0.62f, cy - r * 0.62f, cx + r * 0.62f, cy + r * 0.62f)
        for (i in 0..5) c.drawArc(r2, -t * 1.5f + i * 60f, 35f, false, p)

        val pulse = 0.8f + 0.2f * Math.sin(Math.toRadians(t.toDouble() * 5)).toFloat()
        val rad = r * 0.4f * pulse
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(
            cx, cy, rad,
            intArrayOf(Color.WHITE, col, Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, rad, p)
        p.shader = null
        postInvalidateOnAnimation()
    }
}

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private var sr: SpeechRecognizer? = null
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private val cyan = Color.parseColor("#3de0ff")
    private val soft = Color.parseColor("#d8f6ff")
    private val dim = Color.parseColor("#6fa3b8")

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
            intArrayOf(Color.parseColor("#0b2236"), Color.parseColor("#050b14"))
        )
        root.setPadding(p, p * 2, p, p)

        val title = TextView(this)
        title.text = "J.A.R.V.I.S"
        title.textSize = 22f
        title.letterSpacing = 0.4f
        title.typeface = Typeface.MONOSPACE
        title.setTextColor(cyan)
        title.setShadowLayer(18f, 0f, 0f, cyan)
        title.gravity = Gravity.CENTER
        root.addView(title)

        status = TextView(this)
        status.text = "SISTEMAS ONLINE"
        status.textSize = 11f
        status.typeface = Typeface.MONOSPACE
        status.setTextColor(dim)
        status.gravity = Gravity.CENTER
        root.addView(status)

        reactor = ReactorView(this)
        val rp = LinearLayout.LayoutParams((150 * d).toInt(), (150 * d).toInt())
        rp.gravity = Gravity.CENTER_HORIZONTAL
        rp.topMargin = p
        rp.bottomMargin = p / 2
        root.addView(reactor, rp)

        scroll = ScrollView(this)
        log = TextView(this)
        log.textSize = 15f
        log.typeface = Typeface.MONOSPACE
        log.setTextColor(soft)
        log.setPadding(p, p, p, p)
        log.background = box(Color.parseColor("#0a1624"), Color.parseColor("#12486b"), 24f)
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, p, 0, 0)

        input = EditText(this)
        input.hint = "Fale ou escreva..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.background = box(Color.parseColor("#0b1a2b"), Color.parseColor("#12486b"), 100f)
        input.setPadding(p, p / 2, p, p / 2)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))

        row.addView(btn("🎤", d) { listen() })
        row.addView(btn("➤", d) { send() })
        root.addView(row)

        setContentView(root)
        tts = TextToSpeech(this, this)
    }

    private fun btn(label: String, d: Float, click: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 20f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(cyan)
        tv.background = box(Color.parseColor("#0b1a2b"), cyan, 200f)
        val lp = LinearLayout.LayoutParams((52 * d).toInt(), (52 * d).toInt())
        lp.leftMargin = (8 * d).toInt()
        tv.layoutParams = lp
        tv.setOnClickListener { click() }
        return tv
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("pt", "BR")
            ttsReady = true
        }
        say("Online, senhor. Posso abrir qualquer app, ligar a lanterna, abrir o Wi-Fi e pesquisar. Toque no microfone e fale.")
    }

    private fun add(t: String, color: Int) {
        val s = SpannableString(t + "\n\n")
        s.setSpan(ForegroundColorSpan(color), 0, s.length, 0)
        log.append(s)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun say(t: String) {
        add("JARVIS ▸ $t", cyan)
        if (ttsReady) tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private fun send() {
        val t = input.text.toString().trim()
        input.setText("")
        if (t.isNotEmpty()) handle(t)
    }

    private fun handle(raw: String) {
        add("VOCÊ ▸ $raw", soft)
        val t = norm(raw)
        try {
            when {
                t.contains("lanterna") -> torch(!(t.contains("apag") || t.contains("desl")))
                t.contains("wifi") || t.contains("wi-fi") -> {
                    say("Abrindo as configurações de Wi-Fi.")
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                }
                t.contains("bluetooth") -> {
                    say("Abrindo o Bluetooth.")
                    startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
                t.startsWith("abrir ") || t.startsWith("abre ") || t.startsWith("abra ") -> {
                    val name = t.substringAfter(" ").removePrefix("o ").removePrefix("a ").trim()
                    openApp(name)
                }
                t.contains("hora") -> say("Agora são " + java.text.SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(java.util.Date()))
                t.contains("data") || t.contains("que dia") ->
                    say("Hoje é " + java.text.SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(java.util.Date()))
                t.startsWith("pesquis") || t.startsWith("busca") -> {
                    val q = raw.substringAfter(" ")
                    say("Pesquisando $q")
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
                }
                else -> say("Ainda não sei fazer isso, senhor. Tente: abrir TikTok, ligar lanterna, wifi, pesquisar algo.")
            }
        } catch (e: Exception) {
            say("Não consegui executar isso.")
        }
    }

    private fun torch(on: Boolean) {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.setTorchMode(cm.cameraIdList[0], on)
        say(if (on) "Lanterna ligada." else "Lanterna desligada.")
    }

    private fun openApp(name: String) {
        val key = name.replace(" ", "")
        if (key.isEmpty()) {
            say("Qual app, senhor?")
            return
        }
        val pm = packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = pm.queryIntentActivities(i, 0).firstOrNull {
            norm(it.loadLabel(pm).toString()).replace(" ", "").contains(key)
        }
        val launch = app?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (launch != null) {
            say("Abrindo ${app.loadLabel(pm)}.")
            startActivity(launch)
        } else {
            say("Não encontrei o app $name no celular.")
        }
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            say("Reconhecimento de voz indisponível. Use o teclado.")
            return
        }
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this)
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                setListening(false)
                r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { handle(it) }
            }
            override fun onError(e: Int) {
                setListening(false)
                say("Não entendi. Toque no microfone e tente de novo.")
            }
            override fun onReadyForSpeech(p: Bundle?) { setListening(true) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { setListening(false) }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        sr?.startListening(intent)
    }

    private fun setListening(on: Boolean) {
        reactor.active = on
        status.text = if (on) "OUVINDO..." else "SISTEMAS ONLINE"
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    override fun onDestroy() {
        sr?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
