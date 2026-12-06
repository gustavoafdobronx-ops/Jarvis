package com.jarvis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class ListenService : Service(), TextToSpeech.OnInitListener {
    private var sr: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var awake = false
    private var errShown = false
    private var errCount = 0
    private val endAwake = Runnable { awake = false }
    private var running = false
    private lateinit var audioManager: AudioManager
    private var focusReq: AudioFocusRequest? = null
    // Resposta que mexe com música (tocar, abrir Spotify): depois dela não abre janela de escuta, pra não pausar a música
    private var endSession = false
    // Tinha música tocando quando chamou o Jarvis: o microfone pausa a música, então ele retoma depois
    private var musicSession = false
    // Reaproveita o mesmo reconhecedor de voz (criar e destruir toda hora causa o erro 11); só troca depois de erro grave
    private var freshSr = true

    // Erros 11/5 = o serviço de voz do Android caiu. Conta quantos seguidos e, se persistir,
    // alterna entre o serviço de voz padrão do celular e o do Google.
    private var serverErrs = 0
    private var forceGoogle = false
    private var stoppedByUser = false
    private val h = Handler(Looper.getMainLooper())
    private val restart = Runnable { listen() }

    // Palmas
    @Volatile
    private var clapRunning = false
    private var clapThread: Thread? = null

    // Depois das 2 palmas, o Jarvis fica "armado" por um tempo esperando a frase
    private var armedUntil = 0L

    // Enquanto a conversa estiver ativa, depois que o Jarvis termina de falar ele volta a te ouvir direto
    private var sessionUntil = 0L

    // Depois da frase, espera o scan do rosto terminar antes de ouvir comandos
    private var waitingFace = false
    private var convUntil = 0L

    companion object {
        @Volatile
        var onWake: (() -> Unit)? = null

        @Volatile
        var onMessage: ((Boolean, String) -> Unit)? = null

        // Modo câmera/notícias: ouve direto, sem precisar das palmas
        @Volatile
        var gestureMode = false

        @Volatile
        var onGestureMsg: ((Boolean, String) -> Unit)? = null

        @Volatile
        var instance: ListenService? = null

        // Fala um texto em voz alta (usado pela caixinha de escrever)
        fun speak(text: String) {
            val svc = instance ?: return
            svc.h.post { svc.sayAloud(text) }
        }

        fun setGesture(ctx: Context, on: Boolean) {
            val svc = instance
            if (svc != null) {
                svc.h.post { svc.applyGesture(on) }
            } else if (on) {
                try {
                    ctx.startForegroundService(Intent(ctx, ListenService::class.java).setAction("GESTURE_ON"))
                } catch (e: Exception) {
                }
            }
        }

        // ===== AJUSTES DAS PALMAS =====
        // Sensibilidade: número MENOR = mais sensível (pega palma mais fraca).
        // Número MAIOR = só palma bem forte. Vai de 0 a 32767.
        const val CLAP_MIN = 7000

        // Tempo entre a 1ª e a 2ª palma (em milissegundos)
        const val CLAP_GAP_MIN = 150L
        const val CLAP_GAP_MAX = 900L

        // Quanto tempo ele espera você falar "Jarvis" depois das palmas
        const val ARMED_MS = 10000L
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    fun applyGesture(on: Boolean) {
        gestureMode = on
        waitingFace = false
        awake = false
        armedUntil = 0L
        convUntil = 0L
        errShown = false
        errCount = 0
        stopClap()
        try {
            sr?.cancel()
        } catch (e: Exception) {
        }
        sr?.destroy()
        sr = null
        reactorActive(false)
        again(600)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis_listen"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(ch, "Jarvis ouvindo", NotificationManager.IMPORTANCE_LOW))
        // Botões na notificação: servem durante uma ligação, quando o Android bloqueia o microfone
        val piFlags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        val camIntent = Intent(this, GestureActivity::class.java).putExtra("cam", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val newsIntent = Intent(this, GestureActivity::class.java).putExtra("news", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val camPi = android.app.PendingIntent.getActivity(this, 11, camIntent, piFlags)
        val newsPi = android.app.PendingIntent.getActivity(this, 12, newsIntent, piFlags)
        val n = Notification.Builder(this, ch)
            .setContentTitle ("Jarvis ouvindo")
            .setContentText("Bata 2 palmas e diga: Jarvis")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_camera),
                "Câmera", camPi).build())
            .addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_info_details),
                "Notícias", newsPi).build())
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(2, n)
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!running) {
            running = true
            tts = TextToSpeech(this, this)
            listen()
        }
        if (i?.action == "GESTURE_ON") {
            applyGesture(true)
        }
        if (i?.action == "WAKE") {
            // Botão do microfone ou rosto liberado: escuta direto, sem precisar das palmas
            waitingFace = false
            awake = true
            errShown = false
            errCount = 0
            sessionUntil = System.currentTimeMillis() + 60000L
            if (audioManager.isMusicActive) musicSession = true
            h.removeCallbacks(endAwake)
            h.postDelayed(endAwake, 25000)
            // Solta o reconhecedor atual e espera um pouco antes de criar outro
            try {
                sr?.cancel()
            } catch (e: Exception) {
            }
            sr?.destroy()
            sr = null
            again(800)
        }
        return START_STICKY
    }

    private var triedGoogleTts = false

    // Anti-eco: o microfone às vezes ouve a própria voz do Jarvis e acha que é você falando
    private var lastReplyNorm = ""
    private var lastSpokeAt = 0L

    private fun isEcho(heard: String): Boolean {
        if (lastReplyNorm.isEmpty() || System.currentTimeMillis() - lastSpokeAt > 8000) return false
        val hw = Brain.norm(heard).split(Regex("\\W+")).filter { it.isNotEmpty() }
        if (hw.size < 4) return false
        val rw = lastReplyNorm.split(Regex("\\W+")).toSet()
        return hw.count { it in rw }.toDouble() / hw.size >= 0.5
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            if (!triedGoogleTts) {
                // O motor de voz padrão não abriu: tenta o do Google direto
                triedGoogleTts = true
                try {
                    tts?.shutdown()
                } catch (e: Exception) {
                }
                tts = TextToSpeech(this, this, "com.google.android.tts")
            } else {
                h.post { Toast.makeText(this, "Nenhuma voz de fala disponível no celular. Instale o Google Text-to-Speech.", Toast.LENGTH_LONG).show() }
            }
            return
        }
        if (status == TextToSpeech.SUCCESS) {
            // Fala sempre pelo volume de mídia (o mesmo dos botões de volume)
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val lr = tts?.setLanguage(Locale("pt", "BR"))
            if (lr == TextToSpeech.LANG_MISSING_DATA || lr == TextToSpeech.LANG_NOT_SUPPORTED) {
                val msg = onMessage
                if (msg != null) h.post { msg(false, "A voz do Android em português não está instalada, senhor.") }
            }
            // Voz mais grave e calma, mais perto do Jarvis
            tts?.setPitch(0.75f)
            tts?.setSpeechRate(0.92f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    h.post { afterSpeech() }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    h.post {
                        Toast.makeText(this@ListenService, "A voz do Android deu erro ao falar.", Toast.LENGTH_LONG).show()
                        afterSpeech()
                    }
                }
            })
            ttsReady = true
        }
    }

    // Terminou de falar: se a conversa ainda está ativa, continua ouvindo por mais 15s (sem precisar de palmas)
    private fun afterSpeech() {
        reactorActive(false)
        abandonFocus()
        lastSpokeAt = System.currentTimeMillis()
        if (!gestureMode && (endSession || musicSession || audioManager.isMusicActive)) {
            // Tem música tocando (ou acabou de pedir uma): volta a esperar palmas e deixa a música em paz
            endSession = false
            awake = false
            sessionUntil = 0L
            h.removeCallbacks(endAwake)
        } else if (gestureMode) {
            convUntil = System.currentTimeMillis() + 20000L
        } else if (System.currentTimeMillis() < sessionUntil) {
            awake = true
            h.removeCallbacks(endAwake)
            h.postDelayed(endAwake, 15000)
        }
        again(900)
    }

    private fun again(ms: Long) {
        h.removeCallbacks(restart)
        if (running) h.postDelayed(restart, ms)
    }

    private fun reactorActive(on: Boolean) {
        val b = OverlayService.bubble
        if (b is LogoBubble) {
            b.active = on
            if (on) b.visibility = View.VISIBLE
        } else if (b is ReactorView) {
            b.active = on
            if (on) b.visibility = View.VISIBLE
        }
    }

    // =====================================================================
    //  PALMAS
    // =====================================================================
    // Volta a tocar a música que o Android pausou quando o microfone ligou
    // Aviso curto na tela (só enquanto você está chamando o Jarvis) pra ver onde a escuta falha
    private fun dbg(msg: String) {
        if (System.currentTimeMillis() < armedUntil || awake || gestureMode) {
            h.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
        }
    }

    private fun resumeMusicIfNeeded() {
        if (!musicSession || stoppedByUser) return
        try {
            if (!audioManager.isMusicActive) {
                audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
                audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
            }
        } catch (e: Exception) {
        }
    }

    private fun startClap() {
        if (!running || clapRunning) return
        if (musicSession) {
            resumeMusicIfNeeded()
            musicSession = false
        }
        sr?.destroy()
        sr = null
        reactorActive(false)
        clapRunning = true
        val t = Thread { clapLoop() }
        clapThread = t
        t.start()
    }

    private fun stopClap() {
        clapRunning = false
        val t = clapThread
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(500)
            } catch (e: Exception) {
            }
        }
        clapThread = null
    }

    private fun clapLoop() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            clapRunning = false
            h.post { again(2000) }
            return
        }
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf, 4096)
            )
        } catch (e: Exception) {
            null
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            clapRunning = false
            h.post { again(2000) }
            return
        }

        val buf = ShortArray(320)
        var floor = 1000f
        var lastClap = 0L
        var inLoud = false
        var detected = false
        var musicOn = audioManager.isMusicActive
        var musicCheck = 0L
        try {
            rec.startRecording()
            while (clapRunning) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) {
                    Thread.sleep(20)
                    continue
                }
                var peak = 0
                for (k in 0 until n) {
                    val a = abs(buf[k].toInt())
                    if (a > peak) peak = a
                }
                val now = System.currentTimeMillis()
                if (now - musicCheck > 700) {
                    musicOn = audioManager.isMusicActive
                    musicCheck = now
                }
                // Com música tocando o som da própria música confunde: só palma bem forte conta
                val minPeak = if (musicOn) 10000f else CLAP_MIN.toFloat()
                val threshold = max(minPeak, floor * 5f)
                if (peak > threshold) {
                    if (!inLoud) {
                        inLoud = true
                        val gap = now - lastClap
                        if (lastClap != 0L && gap in CLAP_GAP_MIN..CLAP_GAP_MAX) {
                            detected = true
                            break
                        }
                        lastClap = now
                    }
                } else {
                    inLoud = false
                    floor = floor * 0.98f + peak * 0.02f
                }
            }
        } catch (e: Exception) {
        } finally {
            try {
                rec.stop()
            } catch (e: Exception) {
            }
            rec.release()
            clapRunning = false
        }
        if (detected) h.post { onDoubleClap() }
    }

    private fun onDoubleClap() {
        if (!running) return
        // Só arma: a interface e o scan só abrem depois da frase "Jarvis"
        musicSession = audioManager.isMusicActive
        stoppedByUser = false
        // Aviso rápido pra você saber que as palmas foram ouvidas
        Toast.makeText(this, "Palmas ouvidas. Diga: Jarvis", Toast.LENGTH_SHORT).show()
        armedUntil = System.currentTimeMillis() + ARMED_MS
        reactorActive(true)
        listen()
    }

    // =====================================================================
    //  VOZ
    // =====================================================================
    private fun newRecognizer(): SpeechRecognizer {
        if (forceGoogle) {
            try {
                val google = ComponentName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
                )
                packageManager.getServiceInfo(google, 0)
                return SpeechRecognizer.createSpeechRecognizer(this, google)
            } catch (e: Exception) {
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(this)
    }

    private fun listen() {
        if (!running) return
        // Esperando o scan do rosto: não liga o reconhecimento de voz agora
        if (waitingFace) return
        val armed = System.currentTimeMillis() < armedUntil
        // Sem palmas e sem conversa em andamento: fica só esperando as 2 palmas
        if (!armed && !awake && !gestureMode) {
            startClap()
            return
        }
        stopClap()
        if (!SpeechRecognizer.isRecognitionAvailable(this) && !errShown) {
            errShown = true
            val msg = onMessage
            if (msg != null) h.post { msg(false, "Este celular não está com o reconhecimento de voz do Google disponível, senhor.") }
        }
        try {
            sr?.cancel()
        } catch (e: Exception) {
        }
        if (sr == null || freshSr) {
            sr?.destroy()
            sr = newRecognizer()
            freshSr = false
        }
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                val list = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                errCount = 0
                val nowMs = System.currentTimeMillis()
                // Nas telas de câmera/notícias/globo ele escuta direto: não precisa dizer "Jarvis" antes
                val conv = gestureMode || System.currentTimeMillis() < armedUntil
                val t = if (awake || conv) {
                    list?.firstOrNull()
                } else {
                    list?.firstOrNull { Brain.isWake(it) } ?: list?.firstOrNull()
                }
                if (t != null && isEcho(t)) {
                    again(300)
                    return
                }
                if (t != null && (awake || conv || Brain.isWake(t))) {
                    armedUntil = 0L
                    stoppedByUser = Regex("\\b(para|parar|pare|pausa|pausar|pause|stop|silencio|cala|desliga\\w*)\\b")
                        .containsMatchIn(Brain.norm(t))
                    if (musicSession && !stoppedByUser) resumeMusicIfNeeded()
                    if (gestureMode) {
                        // Câmera/notícias: só mostra na tela do modo gestos, não acorda a tela principal
                        convUntil = nowMs + 40000L
                        val gm = onGestureMsg
                        if (gm != null) h.post { gm(true, t) }
                    } else {
                        val wake = onWake
                        // Câmera/notícias abrem a própria tela: não liga o scan de rosto (a câmera precisa ficar livre)
                        val nt = Brain.norm(t)
                        val opensScreen = nt.contains("camera") || nt.contains("noticia")
                        // Não espera mais o scan do rosto: o Jarvis já fica ouvindo o próximo comando logo depois de responder
                        if (wake != null && !opensScreen) h.post { wake() }
                        val msg = onMessage
                        if (msg != null && !opensScreen) h.post { msg(true, t) }
                    }
                    handle(t)
                } else {
                    // Falou outra coisa (não foi o Jarvis): volta a esperar as palmas
                    if (t != null) Toast.makeText(this@ListenService, "Ouvi: $t", Toast.LENGTH_SHORT).show()
                    armedUntil = 0L
                    again(300)
                }
            }
            override fun onError(e: Int) {
                dbg(if (e == SpeechRecognizer.ERROR_NO_MATCH) "Não entendi (código 7). Fala de novo." else "Erro de voz: código $e")
                if (e == 11 || e == 5 || e == 3 || e == 12 || e == 13 || e == 14) freshSr = true
                if (e == 11 || e == 5) {
                    serverErrs++
                    // Depois de 3 quedas seguidas, troca o serviço de voz (padrão <-> Google)
                    if (serverErrs % 3 == 0) {
                        forceGoogle = !forceGoogle
                        dbg(if (forceGoogle) "Trocando para a voz do Google..." else "Voltando para a voz padrão...")
                    }
                }
                val normal = e == SpeechRecognizer.ERROR_NO_MATCH ||
                    e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (!normal) errCount++
                // Só avisa na tela se o erro se repetir várias vezes seguidas
                val armedNow = System.currentTimeMillis() < armedUntil
                if ((awake || armedNow) && errCount >= 2 && !errShown) {
                    errShown = true
                    val msg = onMessage
                    if (msg != null) h.post { msg(false, "Erro no microfone, código $e.") }
                }
                // 11 = serviço de voz desconectou, 5 = erro interno: espera mais antes de tentar de novo
                val wait = when (e) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1500L
                    11, 5 -> minOf(1200L + serverErrs * 700L, 5000L)
                    else -> 400L
                }
                again(wait)
            }
            override fun onReadyForSpeech(p: Bundle?) {
                serverErrs = 0
                dbg("Pode falar...")
            }
            override fun onBeginningOfSpeech() { dbg("Ouvindo você...") }
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {
                // Mostra o que o Google está entendendo enquanto você fala (ajuda a achar o problema)
                val part = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!part.isNullOrBlank()) dbg("Entendi: $part")
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        // Espera um pouco mais de silêncio antes de desistir (ajuda com o erro 7 em frases curtas)
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        try {
            sr?.startListening(intent)
        } catch (e: Exception) {
            again(1500)
        }
    }

    // Fala pedindo só pra ABAIXAR a música (não pausar) enquanto o Jarvis responde
    private fun speakNow(reply: String) {
        lastReplyNorm = Brain.norm(reply)
        lastSpokeAt = System.currentTimeMillis()
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener { }
                .build()
            focusReq = req
            audioManager.requestAudioFocus(req)
        } catch (e: Exception) {
        }
        val params = Bundle()
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        val r = tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, params, "j")
        if (r != TextToSpeech.SUCCESS) {
            Toast.makeText(this, "A voz do Android não conseguiu falar (código " + r + ").", Toast.LENGTH_LONG).show()
            abandonFocus()
            reactorActive(false)
            again(500)
        }
    }

    fun sayAloud(reply: String) {
        if (!ttsReady) return
        reactorActive(true)
        speakNow(reply)
    }

    private fun abandonFocus() {
        try {
            focusReq?.let { audioManager.abandonAudioFocusRequest(it) }
        } catch (e: Exception) {
        }
        focusReq = null
    }

    private fun handle(text: String) {
        reactorActive(true)
        if (gestureMode) {
            val gm0 = onGestureMsg
            if (gm0 != null) gm0(false, "pensando...")
        }
        Brain.runAsync(this, text) { reply ->
            if (gestureMode) {
                convUntil = System.currentTimeMillis() + 40000L
                val gm = onGestureMsg
                if (gm != null) gm(false, reply)
            } else {
                val msg = onMessage
                if (msg != null) msg(false, reply)
            }
            if (!gestureMode) {
                sessionUntil = System.currentTimeMillis() + 60000L
            }
            if (!waitingFace && !gestureMode) {
                awake = true
                h.removeCallbacks(endAwake)
                h.postDelayed(endAwake, 15000)
            }
            endSession = reply.startsWith("Tocando ") || reply.startsWith("Procurando ") || reply.contains("Spotify")
            if (ttsReady) {
                if (musicSession && !stoppedByUser) {
                    h.postDelayed({ speakNow(reply) }, 600)
                } else {
                    speakNow(reply)
                }
            } else {
                Toast.makeText(this, "A voz ainda não está pronta. Resposta: " + reply, Toast.LENGTH_LONG).show()
                reactorActive(false)
                again(500)
            }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        running = false
        h.removeCallbacksAndMessages(null)
        stopClap()
        sr?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
