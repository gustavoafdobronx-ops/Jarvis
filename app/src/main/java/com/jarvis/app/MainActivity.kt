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
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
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
    private lateinit var reactor: ParticleOrbView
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
    private lateinit var userLine: TextView
    private lateinit var landTemp: DotTextView
    private lateinit var landCity: TextView
    private lateinit var landStats: TextView
    private lateinit var timeBox: LinearLayout
    private lateinit var weatherBox: LinearLayout
    private lateinit var capBox: LinearLayout
    private var orbSize = 0
    private lateinit var rootFrame: FrameLayout
    private var miniGlobe: FrameLayout? = null
    private var miniWeb: WebView? = null
    private var weatherAt = 0L
    private var weatherLine = ""
    private val longDateFmt = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
    private var capWords: List<String> = emptyList()
    private var capShown = 0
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
            landDay.text = longDateFmt.format(now).replaceFirstChar { it.uppercase() } + weatherLine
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
        refreshWeather()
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
            handler.removeCallbacks(capTick)
            caption.text = ""
            userLine.text = ""
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }.start()
    }

    // ---- Globinho no canto: arrasta pra mexer, toca pra abrir em tela cheia ----
    fun showMiniGlobe() {
        runOnUiThread {
            if (miniGlobe != null) return@runOnUiThread
            val d = density
            val size = (140 * d).toInt()
            val box = FrameLayout(this)
            box.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            box.clipToOutline = true
            val ring = GradientDrawable()
            ring.shape = GradientDrawable.OVAL
            ring.setColor(Color.TRANSPARENT)
            ring.setStroke((2 * d).toInt(), cyan)
            box.foreground = ring

            val web = WebView(this)
            web.setBackgroundColor(Color.TRANSPARENT)
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
            web.loadDataWithBaseURL(
                "https://jarvis.local/",
                GlobeActivity.PAGE.replace("<head>", "<head><script>window.MINI=true;</script>"),
                "text/html", "utf-8", null
            )
            box.addView(web, FrameLayout.LayoutParams(-1, -1))

            // Camada transparente que pega o toque: arrastar move, tocar abre
            val touch = View(this)
            var sx = 0f
            var sy = 0f
            var bx = 0f
            var by = 0f
            var moved = false
            touch.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = e.rawX
                        sy = e.rawY
                        bx = box.translationX
                        by = box.translationY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val mx = e.rawX - sx
                        val my = e.rawY - sy
                        if (!moved && Math.hypot(mx.toDouble(), my.toDouble()) > 12 * d) moved = true
                        if (moved) {
                            box.translationX = (bx + mx).coerceIn(-box.left.toFloat(), (rootFrame.width - box.right).toFloat())
                            box.translationY = (by + my).coerceIn(-box.top.toFloat(), (rootFrame.height - box.bottom).toFloat())
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            hideMiniGlobe()
                            startActivity(Intent(this, GlobeActivity::class.java))
                        }
                        true
                    }
                    else -> true
                }
            }
            box.addView(touch, FrameLayout.LayoutParams(-1, -1))

            // Botão de fechar (dentro do círculo, em cima à direita)
            val x = TextView(this)
            x.text = "✕"
            x.textSize = 13f
            x.gravity = Gravity.CENTER
            x.setTextColor(cyan)
            x.setOnClickListener { hideMiniGlobe() }
            val xlp = FrameLayout.LayoutParams((26 * d).toInt(), (26 * d).toInt(), Gravity.TOP or Gravity.END)
            xlp.topMargin = (14 * d).toInt()
            xlp.rightMargin = (14 * d).toInt()
            box.addView(x, xlp)

            // Começa no canto de baixo à esquerda (acima do relógio)
            val lp = FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.START)
            lp.leftMargin = (20 * d).toInt()
            lp.bottomMargin = (150 * d).toInt()
            rootFrame.addView(box, lp)
            miniGlobe = box
            miniWeb = web
        }
    }

    fun hideMiniGlobe() {
        runOnUiThread {
            val b = miniGlobe ?: return@runOnUiThread
            miniGlobe = null
            rootFrame.removeView(b)
            miniWeb?.let {
                it.loadUrl("about:blank")
                it.destroy()
            }
            miniWeb = null
        }
    }

    // Busca temperatura, umidade e chance de chuva (no máximo a cada 15 minutos)
    private fun refreshWeather() {
        val now = System.currentTimeMillis()
        if (now - weatherAt < 15 * 60 * 1000L) return
        weatherAt = now
        Thread {
            val w = try { Brain.weatherNow(this) } catch (e: Exception) { null }
            if (w == null) {
                // Tenta de novo em 1 minuto
                weatherAt = System.currentTimeMillis() - 14 * 60 * 1000L
            } else {
                handler.post {
                    val temp = w.optInt("temp")
                    val hum = w.optInt("hum", -1)
                    val rain = w.optInt("rain", -1)
                    val city = w.optString("city")
                    landTemp.text = temp.toString() + "°"
                    landCity.text = city.uppercase()
                    landStats.text = (if (hum >= 0) "UMIDADE $hum%" else "") +
                        (if (hum >= 0 && rain >= 0) "    " else "") +
                        (if (rain >= 0) "CHUVA $rain%" else "")
                    weatherLine = " · " + temp + "° em " + city
                }
            }
        }.start()
    }

    // Legenda da fala: as palavras acendem uma a uma, como no painel de referência
    private val capTick = object : Runnable {
        override fun run() {
            capShown++
            renderCaption()
            if (capShown < capWords.size) handler.postDelayed(this, 320)
        }
    }

    private fun showCaption(text: String) {
        handler.removeCallbacks(capTick)
        capWords = text.trim().split(Regex("\\s+"))
        capShown = 1
        caption.textSize = if (text.length > 160) 15f else if (text.length > 90) 18f else 22f
        renderCaption()
        if (capShown < capWords.size) handler.postDelayed(capTick, 320)
    }

    private fun renderCaption() {
        val sb = SpannableStringBuilder()
        var shownEnd = 0
        for ((i, w) in capWords.withIndex()) {
            if (i > 0) sb.append(' ')
            sb.append(w)
            if (i < capShown) shownEnd = sb.length
        }
        if (shownEnd > 0) {
            sb.setSpan(ForegroundColorSpan(Color.WHITE), 0, shownEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (shownEnd < sb.length) {
            sb.setSpan(ForegroundColorSpan(Color.argb(100, 255, 255, 255)), shownEnd, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        caption.text = sb
    }

    // Posições da tela deitada (muda se o celular estiver em pé ou deitado)
    private fun applyLandLayout() {
        val d = density
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val topM = ((if (landscape) 10 else 170) * d).toInt()
        fun lp(v: View) = v.layoutParams as FrameLayout.LayoutParams
        lp(reactor).topMargin = topM
        lp(camBox).topMargin = topM + (orbSize - (160 * d).toInt()) / 2
        val cb = lp(capBox)
        cb.topMargin = topM + orbSize
        val side = ((if (landscape) 260 else 20) * d).toInt()
        cb.leftMargin = side
        cb.rightMargin = side
        val tb = lp(timeBox)
        tb.leftMargin = (28 * d).toInt()
        tb.bottomMargin = (18 * d).toInt()
        val wb = lp(weatherBox)
        wb.rightMargin = (28 * d).toInt()
        wb.topMargin = (20 * d).toInt()
        lp(status).bottomMargin = ((if (landscape) 12 else 150) * d).toInt()
        reactor.layoutParams = reactor.layoutParams
        camBox.layoutParams = camBox.layoutParams
        capBox.layoutParams = capBox.layoutParams
        timeBox.layoutParams = timeBox.layoutParams
        weatherBox.layoutParams = weatherBox.layoutParams
        status.layoutParams = status.layoutParams
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        applyLandLayout()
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

    // Toca o arquivo res/raw/intro.mp3 quando o app abre (se o arquivo não existir, não faz nada)
    private var introPlayer: android.media.MediaPlayer? = null

    private fun playIntro() {
        try {
            val id = resources.getIdentifier("intro", "raw", packageName)
            if (id == 0) return
            val mp = android.media.MediaPlayer.create(this, id) ?: return
            introPlayer = mp
            mp.setOnCompletionListener {
                it.release()
                if (introPlayer === it) introPlayer = null
            }
            mp.start()
        } catch (e: Exception) {
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        // Música de abertura (só quando o app abre do zero, não toda vez que volta pra tela)
        if (b == null) {
            handler.postDelayed({ playIntro() }, 800)
        }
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
        longDateFmt.timeZone = brt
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

        reactor = ParticleOrbView(this)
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
                val vid = circle("🎬", 64, d)
        val vlp = LinearLayout.LayoutParams((64 * d).toInt(), (64 * d).toInt())
        vlp.leftMargin = (8 * d).toInt()
        vid.layoutParams = vlp
        vid.setOnClickListener { pickPhoto() }
        bottom.addView(vid)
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

        // Tela do modo deitado (estilo painel): relógio grande embaixo à esquerda, clima em pontinhos
        // em cima à direita, a bola no meio e a legenda da fala logo abaixo da bola
        land = FrameLayout(this)
        land.setBackgroundColor(Color.BLACK)
        land.alpha = 0f
        land.visibility = View.INVISIBLE

        // Relógio grande + data (canto de baixo, à esquerda)
        timeBox = LinearLayout(this)
        timeBox.orientation = LinearLayout.VERTICAL
        timeBox.gravity = Gravity.START
        landClock = TextView(this)
        landClock.textSize = 76f
        landClock.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        landClock.setTextColor(Color.WHITE)
        landClock.includeFontPadding = false
        timeBox.addView(landClock)
        landDay = TextView(this)
        landDay.textSize = 13f
        landDay.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        landDay.setTextColor(soft)
        timeBox.addView(landDay)
        land.addView(timeBox, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START))

        // Clima (canto de cima, à direita)
        weatherBox = LinearLayout(this)
        weatherBox.orientation = LinearLayout.VERTICAL
        weatherBox.gravity = Gravity.END
        landCity = TextView(this)
        landCity.textSize = 11f
        landCity.typeface = Typeface.MONOSPACE
        landCity.letterSpacing = 0.2f
        landCity.setTextColor(cyan)
        landCity.gravity = Gravity.END
        weatherBox.addView(landCity)
        landTemp = DotTextView(this)
        landTemp.textPx = 84f * d
        val tlp = LinearLayout.LayoutParams(-2, -2)
        tlp.gravity = Gravity.END
        weatherBox.addView(landTemp, tlp)
        landStats = TextView(this)
        landStats.textSize = 11f
        landStats.typeface = Typeface.MONOSPACE
        landStats.letterSpacing = 0.1f
        landStats.setTextColor(dim)
        landStats.gravity = Gravity.END
        weatherBox.addView(landStats)
        land.addView(weatherBox, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))

        // A bola e o círculo do scan de rosto ficam no meio, em cima
        orbSize = (210 * d).toInt()
        (reactor.parent as? ViewGroup)?.removeView(reactor)
        land.addView(reactor, 0, FrameLayout.LayoutParams(orbSize, orbSize, Gravity.CENTER_HORIZONTAL or Gravity.TOP))
        (camBox.parent as? ViewGroup)?.removeView(camBox)
        land.addView(camBox, 1, FrameLayout.LayoutParams((160 * d).toInt(), (160 * d).toInt(), Gravity.CENTER_HORIZONTAL or Gravity.TOP))

        // Status pequeno embaixo (ESCANEANDO ROSTO, OUVINDO, etc.)
        (status.parent as? ViewGroup)?.removeView(status)
        status.textSize = 11f
        land.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        // Legenda: "você: ..." pequeno em cima e a resposta do Jarvis grande embaixo da bola
        userLine = TextView(this)
        userLine.textSize = 11f
        userLine.typeface = Typeface.MONOSPACE
        userLine.setTextColor(Color.argb(150, 255, 255, 255))
        userLine.gravity = Gravity.CENTER
        userLine.maxLines = 1
        userLine.ellipsize = TextUtils.TruncateAt.END
        caption = TextView(this)
        caption.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        caption.textSize = 22f
        caption.gravity = Gravity.CENTER
        caption.setTextColor(Color.WHITE)
        caption.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        caption.maxLines = 6
        capBox = LinearLayout(this)
        capBox.orientation = LinearLayout.VERTICAL
        capBox.addView(userLine, LinearLayout.LayoutParams(-1, -2))
        capBox.addView(caption, LinearLayout.LayoutParams(-1, -2))
        land.addView(capBox, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        // Fundo todo preto (sem o papel de parede animado do Homem de Ferro).
        // Pra voltar o papel de parede, é só tirar o "//" das duas linhas de baixo:
        // val wall = WallView(this, reactor)
        // land.addView(wall, 0, FrameLayout.LayoutParams(-1, -1))

        frame.addView(land, FrameLayout.LayoutParams(-1, -1))
        applyLandLayout()

        rootFrame = frame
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
        if (mine) userLine.text = "você: " + text else showCaption(text)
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
        miniWeb?.onResume()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        current = this
        OverlayService.bubble?.visibility = View.INVISIBLE
        OverlayService.typeBox?.visibility = View.VISIBLE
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
        miniWeb?.onPause()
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
        OverlayService.typeBox?.visibility = View.VISIBLE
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
    private fun pickPhoto() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        startActivityForResult(i, 77)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != 77 || res != RESULT_OK) return
        val uri = data?.data ?: return

        val desc = input.text.toString().trim().ifEmpty { "men's outfit" }
        input.setText("")
        val prompt = VideoHelper.buildPrompt(desc)

        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("prompt", prompt))
        Toast.makeText(this, "Prompt copiado! Cola no app de vídeo", Toast.LENGTH_LONG).show()

        val i = Intent(Intent.ACTION_SEND)
        i.type = "image/*"
        i.putExtra(Intent.EXTRA_STREAM, uri)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Abrir no app de vídeo"))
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
        try {
            introPlayer?.release()
        } catch (e: Exception) {
        }
        introPlayer = null
        hideMiniGlobe()
        stopScan()
        camExec.shutdown()
        tts.shutdown()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
