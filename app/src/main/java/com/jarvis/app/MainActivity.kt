package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.text.Normalizer
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private var sr: SpeechRecognizer? = null
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var reactor: ReactorView
    private lateinit var status: TextView
    private lateinit var curtain: View
    private val cyan = Color.parseColor("#3de0ff")
    private val soft = Color.parseColor("#d8f6ff")
    private val dim = Color.parseColor("#9be9ff")

    private val handler = Handler(Looper.getMainLooper())
    private val restart = Runnable { startRec() }
    private val nameRx = Regex("j[aáà]rv[ie]s?", RegexOption.IGNORE_CASE)
    private var awake = false
    private var loopOn = false
    private var speaking = false
    private var askedMic = false

    private fun box(fill: Int, stroke: Int, radius: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.setStroke(3, stroke)
        g.cornerRadius = radius
        return g
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        status.text = "SISTEMAS ONLINE"
        status.textSize = 12f
        status.letterSpacing = 0.3f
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
        input.hint = "Fale ou escreva..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(dim)
        input.typeface = Typeface.MONOSPACE
        input.background = box(Color.parseColor("#990b1a2b"), Color.parseColor("#8812486b"), 100f)
        input.setPadding(p, p / 2, p, p / 2)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))

        row.addView(btn("🎤", d) { if (!loopOn) startLoop() })
        row.addView(btn("➤", d) { send() })
        root.addView(row)

        // cortina preta por cima de tudo (tela de espera)
        val frame = FrameLayout(this)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        curtain = View(this)
        curtain.setBackgroundColor(Color.BLACK)
        curtain.isClickable = true
        frame.addView(curtain, FrameLayout.LayoutParams(-1, -1))

        setContentView(frame)
        tts = TextToSpeech(this, this)
    }

    private fun btn(label: String, d: Float, click: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 20f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(cyan)
        tv.background = box(Color.parseColor("#990b1a2b"), cyan, 200f)
        val lp = LinearLayout.LayoutParams((52 * d).toInt(), (52 * d).toInt())
        lp.leftMargin = (8 * d).toInt()
        tv.layoutParams = lp
        tv.setOnClickListener { click() }
        return tv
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
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (!loopOn) startLoop()
        } else if (!askedMic) {
            askedMic = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onStop() {
        super.onStop()
        OverlayService.bubble?.visibility = View.VISIBLE
        loopOn = false
        handler.removeCallbacks(restart)
        sr?.cancel()
    }

    override fun onInit(s: Int) {
        if (s == TextToSpeech.SUCCESS) {
            tts.language = Locale("pt", "BR")
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { speaking = true }
                override fun onDone(id: String?) {
                    handler.post { speaking = false; scheduleRestart(300) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    handler.post { speaking = false; scheduleRestart(300) }
                }
            })
            ttsReady = true
        }
        if (!Settings.canDrawOverlays(this)) {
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
        sr?.cancel()
        if (ttsReady) {
            speaking = true
            tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "j")
        } else {
            scheduleRestart(300)
        }
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private fun hhmm() = java.text.SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(java.util.Date())

    private fun send() {
        val t = input.text.toString().trim()
        input.setText("")
        if (t.isNotEmpty()) {
            if (!awake) wake()
            handle(t)
        }
    }

    // ---------- acordar / dormir ----------
    private fun wake() {
        awake = true
        curtain.animate().setStartDelay(0).alpha(0f).setDuration(1200)
            .withEndAction { curtain.visibility = View.GONE }.start()
        say("Bem-vindo de volta, Senhor Stark. Agora são ${hhmm()}.")
    }

    private fun sleep() {
        awake = false
        say("Entrando em modo de espera, Senhor Stark.")
        curtain.visibility = View.VISIBLE
        curtain.animate().setStartDelay(2500).alpha(1f).setDuration(1200).start()
    }

    // ---------- o que foi ouvido ----------
    private fun onHeard(raw: String) {
        if (!awake) {
            if (nameRx.containsMatchIn(raw) || norm(raw).contains("acorda nene")) wake()
            return
        }
        val m = nameRx.find(raw) ?: return        // só reage se chamarem "Jarvis"
        val cmd = raw.substring(m.range.last + 1).trim { it in " ,.!?" }
        if (cmd.isEmpty()) say("Pois não, Senhor Stark?") else handle(cmd)
    }

    private fun handle(raw: String) {
        add("VOCÊ ▸ $raw", soft)
        val t = norm(raw)
        try {
            when {
                t == "oi" || t == "ola" || t.startsWith("e ai") ->
                    say("Olá, Senhor Stark. Em que posso ajudar?")
                t.contains("bom dia") || t.contains("boa tarde") || t.contains("boa noite") ->
                    say("${raw.trim().replaceFirstChar { it.uppercase() }}, Senhor Stark.")
                t.contains("dormir") || t.contains("modo de espera") || t.contains("hibernar") -> sleep()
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
                t.contains("hora") -> say("Agora são ${hhmm()}, Senhor Stark.")
                t.contains("data") || t.contains("que dia") ->
                    say("Hoje é " + java.text.SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(java.util.Date()))
                t.startsWith("pesquis") || t.startsWith("busca") -> {
                    val q = raw.substringAfter(" ")
                    say("Pesquisando $q")
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
                }
                else -> say("Ainda não sei fazer isso, Senhor Stark.")
            }
        } catch (e: Exception) {
            say("Não consegui executar isso, Senhor Stark.")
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
            say("Qual app, Senhor Stark?")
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

    // ---------- escuta contínua ----------
    private fun startLoop() {
        loopOn = true
        startRec()
    }

    private fun scheduleRestart(ms: Long) {
        handler.removeCallbacks(restart)
        handler.postDelayed(restart, ms)
    }

    private fun startRec() {
        if (!loopOn) return
        if (speaking) { scheduleRestart(500); return }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "SEM RECONHECIMENTO DE VOZ"
            return
        }
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this)
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                setListening(false)
                r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { onHeard(it) }
                scheduleRestart(300)
            }
            override fun onError(e: Int) {
                setListening(false)
                scheduleRestart(if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1000 else 400)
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
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startLoop()
    }

    override fun onDestroy() {
        loopOn = false
        handler.removeCallbacks(restart)
        sr?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
