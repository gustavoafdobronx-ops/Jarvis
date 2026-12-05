package com.jarvis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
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
import android.view.View
import java.util.Locale

class ListenService : Service(), TextToSpeech.OnInitListener {
    private var sr: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var awake = false
    private var running = false
    private lateinit var audioManager: AudioManager
    private val h = Handler(Looper.getMainLooper())
    private val restart = Runnable { listen() }

    companion object {
        @Volatile
        var onWake: (() -> Unit)? = null

        @Volatile
        var onMessage: ((Boolean, String) -> Unit)? = null
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "jarvis_listen"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(ch, "Jarvis ouvindo", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Jarvis ouvindo")
            .setContentText("Diga: Jarvis")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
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
        if (i?.action == "WAKE") {
            awake = true
            h.postDelayed({ awake = false }, 8000)
            again(100)
        }
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    h.post { reactorActive(false); again(400) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    h.post { reactorActive(false); again(400) }
                }
            })
            ttsReady = true
        }
    }

    private fun again(ms: Long) {
        h.removeCallbacks(restart)
        if (running) h.postDelayed(restart, ms)
    }

    private fun reactorActive(on: Boolean) {
        val v = OverlayService.bubble as? ReactorView
        if (v != null) {
            v.active = on
            if (on) v.visibility = View.VISIBLE
        }
    }

    private fun listen() {
        if (!running) return
        if (audioManager.isMusicActive) {
            again(2000)
            return
        }
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this)
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t != null && (awake || Brain.isWake(t))) {
                    val wake = onWake
                    if (wake != null) h.post { wake() }
                    val msg = onMessage
                    if (msg != null) h.post { msg(true, t) }
                    handle(t)
                } else {
                    again(300)
                }
            }
            override fun onError(e: Int) {
                again(if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500 else 400)
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        try {
            sr?.startListening(intent)
        } catch (e: Exception) {
            again(1500)
        }
    }

    private fun handle(text: String) {
        reactorActive(true)
        Brain.runAsync(this, text) { reply ->
            val msg = onMessage
            if (msg != null) msg(false, reply)
            awake = reply.startsWith("Às suas ordens") ||
                reply.startsWith("Bom dia") || reply.startsWith("Boa tarde") || reply.startsWith("Boa noite")
            if (awake) h.postDelayed({ awake = false }, 8000)
            if (ttsReady) {
                tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "j")
            } else {
                reactorActive(false)
                again(500)
            }
        }
    }

    override fun onDestroy() {
        running = false
        h.removeCallbacksAndMessages(null)
        sr?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
