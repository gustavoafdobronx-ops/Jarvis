package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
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
    private var torchOn = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#050b14"))
        root.setPadding(p, p * 2, p, p)

        val title = TextView(this)
        title.text = "J.A.R.V.I.S"
        title.textSize = 22f
        title.setTextColor(Color.parseColor("#3de0ff"))
        title.gravity = android.view.Gravity.CENTER
        root.addView(title)

        scroll = ScrollView(this)
        log = TextView(this)
        log.textSize = 16f
        log.setTextColor(Color.parseColor("#d8f6ff"))
        log.setPadding(0, p, 0, p)
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this)
        input = EditText(this)
        input.hint = "Fale ou escreva..."
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        val mic = Button(this)
        mic.text = "🎤"
        mic.setOnClickListener { listen() }
        row.addView(mic)
        val go = Button(this)
        go.text = "➤"
        go.setOnClickListener { send() }
        row.addView(go)
        root.addView(row)

        setContentView(root)
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("pt", "BR")
            ttsReady = true
        }
        say("Online, senhor. Posso abrir apps, ligar a lanterna, abrir o Wi-Fi e pesquisar. Toque no microfone e fale.")
    }

    private fun say(t: String) {
        log.append("\nJarvis: $t\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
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
        log.append("\nVocê: $raw\n")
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
                else -> say("Ainda não sei fazer isso, senhor. Tente: abrir WhatsApp, ligar lanterna, wifi, pesquisar algo.")
            }
        } catch (e: Exception) {
            say("Não consegui executar isso.")
        }
    }

    private fun torch(on: Boolean) {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.setTorchMode(cm.cameraIdList[0], on)
        torchOn = on
        say(if (on) "Lanterna ligada." else "Lanterna desligada.")
    }

    private fun openApp(name: String) {
        val pm = packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = pm.queryIntentActivities(i, 0).firstOrNull { norm(it.loadLabel(pm).toString()).contains(name) }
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
                r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { handle(it) }
            }
            override fun onError(e: Int) { say("Não entendi. Toque no microfone e tente de novo.") }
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
        sr?.startListening(intent)
        log.append("\n(ouvindo...)\n")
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
