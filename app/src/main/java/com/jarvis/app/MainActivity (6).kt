package com.jarvis.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener, LifecycleOwner {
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
    private lateinit var bottomBar: LinearLayout
    // ---- Modo deitado (celular na horizontal): só a bola + relógio ----
    private lateinit var orbBox: FrameLayout
    private lateinit var land: FrameLayout
    private lateinit var landClock: TextView
    private lateinit var landDay: TextView
    private lateinit var caption: TextView
    private var promptedSetup = false
    private var settingsOpen = false
    private var density = 1f
    private val idle = "BATA 2 PALMAS · DIGA \"JARVIS\""
    private val cyan = Color.parseColor("#3de0ff")
    private val soft = Color.parseColor("#d8f6ff")
    private val dim = Color.parseColor("#7fd8ee")

    companion object {
        // Tela que está na frente agora (usada pra abrir câmera/notícias sem o Android bloquear)
        @Volatile
        var current: MainActivity? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private val brt = TimeZone.getTimeZone("America/Sao_Paulo")
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR"))
    private val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale("pt", "BR"))
    private val hmFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
    private val dayFmt = SimpleDateFormat("EEEE", Locale("pt", "BR"))

    // ---- Scanner de rosto ----
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private var unlocked = false
    private var scanning = false
    private var pendingScan = false
    private var faceFrames = 0
    private lateinit var camBox: FrameLayout
    private lateinit var preview: PreviewView
    private lateinit var scanLine: View
    private var scanAnim: ObjectAnimator? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val mainExec = Executor { handler.post(it) }
    private val camExec = Executors.newSingleThreadExecutor()
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.25f)
                .build()
        )
    }

    private val scanTimeout = Runnable {
        stopScan()
        status.text = "ROSTO NÃO DETECTADO"
        handler.removeCallbacks(sleep)
        handler.postDelayed(sleep, 1500)
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            clock.text = timeFmt.format(now) + "\n" + dateFmt.format(now).uppercase()
            landClock.text = hmFmt.format(now)
            landDay.text = dayFmt.format(now).uppercase()
            handler.postDelayed(this, 1000)
        }
    }

    private val calm = Runnable {
        reactor.active = false
        status.text = idle
    }

    // Some a interface depois de um tempo sem conversa (e tranca de novo)
    private val sleep = object : Runnable {
        override fun run() {
            // Se tem texto digitado no campo, não some ainda
            if (input.text.isNotEmpty()) {
                handler.postDelayed(this, 5000)
                return
            }
            unlocked = false
            stopScan()
            showLocked(true)
            reactor.active = false
            status.text = idle
            hideLand()
        }
    }

    private fun wake() {
        handler.removeCallbacks(sleep)
        showLand()
        if (unlocked) {
            handler.postDelayed(sleep, 45000)
        } else {
            startScan()
        }
    }

    // Tela preta (bola + relógio): só aparece quando o Jarvis é chamado; fora isso fica transparente
    private fun showLand() {
        land.animate().cancel()
        land.visibility = View.VISIBLE
        land.animate().alpha(1f).setDuration(350).start()
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun hideLand() {
        land.animate().cancel()
        land.animate().alpha(0f).setDuration(700).withEndAction {
            land.visibility = View.INVISIBLE
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }.start()
    }

    // Trancado: esconde conversa e barra de baixo até o rosto ser detectado
    private fun showLocked(locked: Boolean) {
        val v = if (locked) View.INVISIBLE else View.VISIBLE
        scroll.visibility = v
        bottomBar.visibility = v
    }

    private fun startScan() {
        if (scanning || unlocked) return
        showLocked(true)
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!pendingScan) {
                pendingScan = true
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 2)
            }
            return
        }
        scanning = true
        faceFrames = 0
        reactor.active = true
        status.text = "ESCANEANDO ROSTO..."
        camBox.visibility = View.VISIBLE
        scanAnim?.cancel()
        scanAnim = ObjectAnimator.ofFloat(scanLine, "translationY", 0f, 187 * density).apply {
            duration = 1300
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        handler.removeCallbacks(scanTimeout)
        handler.postDelayed(scanTimeout, 12000)

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!scanning) return@addListener
            try {
                val provider = future.get()
                cameraProvider = provider
                val pv = Preview.Builder().build()
                pv.setSurfaceProvider(preview.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(camExec) { proxy -> analyze(proxy) }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, pv, analysis)
            } catch (e: Exception) {
                stopScan()
                status.text = "ERRO NA CÂMERA"
            }
        }, mainExec)
    }

    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null || !scanning) {
            proxy.close()
            return
        }
        val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        detector.process(img)
            .addOnSuccessListener { faces ->
                if (faces.isNotEmpty()) faceFrames++ else faceFrames = 0
                if (faceFrames >= 6 && scanning) onFaceOk()
            }
            .addOnCompleteListener { proxy.close() }
    }

    private fun onFaceOk() {
        stopScan()
        unlocked = true
        status.text = "ROSTO DETECTADO · ACESSO LIBERADO"
        showLocked(false)
        handler.removeCallbacks(sleep)
        handler.postDelayed(sleep, 45000)
            handler.postDelayed({
        try {
            val i = Intent(this, ListenService::class.java)
            i.action = "WAKE"
            startForegroundService(i)
        } catch (e: Exception) {
        }
    }, 600)
    }

    private fun stopScan() {
        scanning = false
        handler.removeCallbacks(scanTimeout)
        scanAnim?.cancel()
        scanAnim = null
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
        }
        camBox.visibility = View.GONE
        reactor.active = false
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
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        )
        // Se o app fechar por erro, guarda o motivo pra mostrar na próxima abertura
        val oldHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            try {
                getSharedPreferences("jarvis", MODE_PRIVATE).edit()
                    .putString("lastcrash", android.util.Log.getStackTraceString(e).take(1500)).commit()
            } catch (x: Exception) {
            }
            oldHandler?.uncaughtException(th, e)
        }
        timeFmt.timeZone = brt
        dateFmt.timeZone = brt
        hmFmt.timeZone = brt
        dayFmt.timeZone = brt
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

        // Caixa da bolinha: o núcleo no fundo e a câmera (redonda) por cima
        orbBox = FrameLayout(this)
        val rp = LinearLayout.LayoutParams((250 * d).toInt(), (250 * d).toInt())
        rp.gravity = Gravity.CENTER_HORIZONTAL
        rp.topMargin = p
        hud.addView(orbBox, rp)

        reactor = OrbView(this)
        orbBox.addView(reactor, FrameLayout.LayoutParams(-1, -1))

        camBox = FrameLayout(this)
        camBox.visibility = View.GONE
        camBox.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        camBox.clipToOutline = true
        preview = PreviewView(this)
        preview.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        preview.scaleType = PreviewView.ScaleType.FILL_CENTER
        camBox.addView(preview, FrameLayout.LayoutParams(-1, -1))
        scanLine = View(this)
        scanLine.setBackgroundColor(cyan)
        camBox.addView(scanLine, FrameLayout.LayoutParams(-1, (3 * d).toInt()))
        val ring = GradientDrawable()
        ring.shape = GradientDrawable.OVAL
        ring.setColor(Color.TRANSPARENT)
        ring.setStroke((3 * d).toInt(), cyan)
        camBox.foreground = ring
        val clp = FrameLayout.LayoutParams((190 * d).toInt(), (190 * d).toInt())
        clp.gravity = Gravity.CENTER
        orbBox.addView(camBox, clp)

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

        // Linha de baixo: campo de texto + botão enviar + microfone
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
        bottomBar = bottom
        showLocked(true)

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

        // Tela do modo deitado: fundo preto, bola no meio, hora no canto e dia da semana pequeno embaixo
        land = FrameLayout(this)
        land.setBackgroundColor(Color.BLACK)
        land.alpha = 0f
        land.visibility = View.INVISIBLE
        val timeBox = LinearLayout(this)
        timeBox.orientation = LinearLayout.VERTICAL
        timeBox.gravity = Gravity.END
        landClock = TextView(this)
        landClock.textSize = 30f
        landClock.typeface = Typeface.MONOSPACE
        landClock.letterSpacing = 0.1f
        landClock.setTextColor(cyan)
        landClock.gravity = Gravity.END
        timeBox.addView(landClock)
        landDay = TextView(this)
        landDay.textSize = 10f
        landDay.typeface = Typeface.MONOSPACE
        landDay.letterSpacing = 0.2f
        landDay.setTextColor(dim)
        landDay.gravity = Gravity.END
        timeBox.addView(landDay)
        val tlp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
        tlp.setMargins(0, (24 * d).toInt(), (32 * d).toInt(), 0)
        land.addView(timeBox, tlp)
        frame.addView(land, FrameLayout.LayoutParams(-1, -1))

        // A bola, o círculo do scan de rosto e o status ficam dentro da tela preta
        (reactor.parent as? ViewGroup)?.removeView(reactor)
        land.addView(reactor, 0, FrameLayout.LayoutParams(-1, -1))
        (camBox.parent as? ViewGroup)?.removeView(camBox)
        val clp2 = FrameLayout.LayoutParams((190 * d).toInt(), (190 * d).toInt())
        clp2.gravity = Gravity.CENTER
        land.addView(camBox, 1, clp2)
        (status.parent as? ViewGroup)?.removeView(status)
        status.textSize = 11f
        val slp = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        slp.bottomMargin = (28 * d).toInt()
        land.addView(status, slp)
        // Última frase ouvida / resposta do Jarvis, pequena, logo acima do status
        caption = TextView(this)
        caption.textSize = 12f
        caption.typeface = Typeface.MONOSPACE
        caption.setTextColor(soft)
        caption.gravity = Gravity.CENTER
        caption.maxLines = 3
        val cplp = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        cplp.bottomMargin = (56 * d).toInt()
        cplp.leftMargin = (32 * d).toInt()
        cplp.rightMargin = (32 * d).toInt()
        land.addView(caption, cplp)

        setContentView(frame)
        // Segurar o dedo na tela abre a configuração (chave do Gemini e cidade)
        frame.setOnLongClickListener { showSettings(); true }
        handler.post(tick)
        tts = TextToSpeech(this, this)
    }

    private fun prefs() = getSharedPreferences("jarvis", MODE_PRIVATE)

    private fun needsSetup(): Boolean {
        val p = prefs()
        return p.getString("gkey", "").isNullOrEmpty() || p.getString("city", "").isNullOrEmpty()
    }

    // Janela pra digitar a chave do Gemini e a cidade
    private fun showSettings() {
        if (settingsOpen) return
        settingsOpen = true
        val p = prefs()
        val pad = (20 * density).toInt()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(pad, pad / 2, pad, 0)
        val hasKey = !p.getString("gkey", "").isNullOrEmpty()
        val keyIn = EditText(this)
        keyIn.hint = if (hasKey) "Chave do Gemini (já salva; deixe vazio para manter)" else "Chave do Gemini (cole aqui)"
        keyIn.setSingleLine(true)
        keyIn.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        col.addView(keyIn)
        val cityIn = EditText(this)
        cityIn.hint = "Sua cidade (ex.: Belford Roxo)"
        cityIn.setSingleLine(true)
        cityIn.setText(p.getString("city", "") ?: "")
        col.addView(cityIn)
        AlertDialog.Builder(this)
            .setTitle("Configurar o Jarvis")
            .setView(col)
            .setPositiveButton("Salvar") { _, _ ->
                val k = keyIn.text.toString().trim()
                if (k.isNotEmpty()) Ai.saveKey(this, k)
                val c = cityIn.text.toString().trim()
                if (c.isNotEmpty()) p.edit().putString("city", c).apply()
                Toast.makeText(this, "Salvo, senhor.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .setOnDismissListener { settingsOpen = false }
            .show()
    }

    private fun addMessage(mine: Boolean, text: String) {
        val tv = TextView(this)
        tv.text = (if (mine) "VOCÊ ▸ " else "JARVIS ▸ ") + text
        caption.text = tv.text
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
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        current = this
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
        // Se o app fechou por erro da última vez, mostra o motivo
        val crash = prefs().getString("lastcrash", "") ?: ""
        if (crash.isNotEmpty() && !settingsOpen) {
            prefs().edit().remove("lastcrash").apply()
            settingsOpen = true
            AlertDialog.Builder(this)
                .setTitle("O Jarvis fechou por um erro")
                .setMessage(crash)
                .setPositiveButton("OK", null)
                .setOnDismissListener { settingsOpen = false }
                .show()
        } else if (needsSetup() && !promptedSetup && Settings.canDrawOverlays(this)) {
            promptedSetup = true
            handler.postDelayed({ showSettings() }, 600)
        }
    }

    override fun onPause() {
        if (current === this) current = null
        ListenService.onWake = null
        ListenService.onMessage = null
        if (scanning) {
            stopScan()
            handler.removeCallbacks(sleep)
            handler.postDelayed(sleep, 1500)
        }
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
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
        if (code == 2) {
            pendingScan = false
            if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) {
                wake()
            } else {
                status.text = "SEM PERMISSÃO DE CÂMERA"
                handler.removeCallbacks(sleep)
                handler.postDelayed(sleep, 2500)
            }
        } else {
            startListening()
        }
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
        stopScan()
        camExec.shutdown()
        tts.shutdown()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
