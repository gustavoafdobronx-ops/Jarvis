package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

// Serviço de acessibilidade do Jarvis. Faz 3 coisas:
// 1) Aperta o botão "Enviar" do WhatsApp quando o Jarvis abre uma conversa com mensagem pronta
//    (só por 20 segundos depois de um comando de mensagem, e só dentro do WhatsApp).
// 2) Comenta em voz alta quando você abre certos apps (lista "comentarios" abaixo).
// 3) Lê o texto que está na tela, pra você perguntar "Jarvis, o que tu acha disso?".
class WhatsAppSendService : AccessibilityService() {

    companion object {
        @Volatile
        var armedUntil = 0L

        @Volatile
        var instance: WhatsAppSendService? = null

        // ====== AQUI VOCÊ ADICIONA APPS E FRASES ======
        // "nome do pacote do app" to "o que o Jarvis fala quando você abrir"
        private val comentarios = mapOf(
            "com.zhiliaoapp.musically" to "Nossa, senhor Stark, já entrando no TikTok de novo?",
            "com.ss.android.ugc.trill" to "Nossa, senhor Stark, já entrando no TikTok de novo?",
            "com.instagram.android" to "Instagram outra vez, senhor? O trabalho não vai se fazer sozinho.",
            "com.google.android.youtube" to "YouTube? Só mais um vídeo, certo, senhor?"
        )
        // ==============================================

        private var lastPkg = ""
        private var lastQuipAt = 0L

        fun arm() {
            armedUntil = System.currentTimeMillis() + 20000
        }

        fun isEnabled(ctx: Context): Boolean {
            val en = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ctx.packageName + "/" + WhatsAppSendService::class.java.name
            val short = ctx.packageName + "/.WhatsAppSendService"
            return en.contains(me) || en.contains(short)
        }

        // Texto que está na tela agora (vazio se o serviço não estiver ligado)
        fun readScreen(): String = instance?.lerTela() ?: ""
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e != null && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            comentar(e.packageName?.toString())
        }

        if (System.currentTimeMillis() > armedUntil) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (!pkg.startsWith("com.whatsapp")) return
        val send = findSend(root, pkg) ?: return
        if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            armedUntil = 0L
        }
    }

    // ---------- Comentário ao abrir um app ----------
    private fun comentar(pkg: String?) {
        if (pkg == null || pkg == lastPkg) return
        lastPkg = pkg
        val frase = comentarios[pkg] ?: return
        val agora = System.currentTimeMillis()
        if (agora - lastQuipAt < 60000) return // no máximo 1 comentário por minuto
        lastQuipAt = agora
        ListenService.speak(frase)
    }

    // ---------- Ler o texto da tela ----------
    private fun lerTela(): String {
        var raiz: AccessibilityNodeInfo? = null
        try {
            // Pega a janela de app que NÃO é do Jarvis (a que você está olhando)
            val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val escolhida = apps.firstOrNull { it.isActive && it.root?.packageName != packageName }
                ?: apps.firstOrNull { it.root?.packageName != packageName }
            raiz = escolhida?.root
        } catch (ex: Exception) {
        }
        if (raiz == null) raiz = rootInActiveWindow
        if (raiz == null) return ""

        val sb = StringBuilder()
        sb.append("App aberto: ").append(raiz.packageName).append('\n')
        coletar(raiz, sb, 0)
        return sb.toString().take(5000)
    }

    private fun coletar(no: AccessibilityNodeInfo?, sb: StringBuilder, fundo: Int) {
        if (no == null || sb.length > 5000 || fundo > 40) return
        val t = no.text?.toString() ?: no.contentDescription?.toString()
        if (!t.isNullOrBlank()) sb.append(t).append('\n')
        for (i in 0 until no.childCount) coletar(no.getChild(i), sb, fundo + 1)
    }

    // ---------- WhatsApp: achar o botão Enviar ----------
    private fun findSend(root: AccessibilityNodeInfo, pkg: String): AccessibilityNodeInfo? {
        val byId = root.findAccessibilityNodeInfosByViewId("$pkg:id/send")
        if (byId != null) {
            for (n in byId) if (n.isEnabled) return n
        }
        return scan(root)
    }

    // Plano B: procura um botão com descrição "Enviar" / "Send"
    private fun scan(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        val d = n.contentDescription?.toString()?.trim()?.lowercase()
        if (n.isEnabled && (d == "enviar" || d == "send")) return n
        for (i in 0 until n.childCount) {
            val r = scan(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    override fun onInterrupt() {}
}

// Responde perguntas sobre o que está na tela ("Jarvis, o que tu acha disso?")
object ScreenReader {
    private val re = Regex(
        listOf(
            """\bo que (tu |voce |vc |ce )?(acha|pensa) (disso|disto|desse|dessa|deste|desta|daquilo)""",
            """\b(explic\w*|resum\w*|analis\w*|le|leia|ler) (isso|isto|a tela|essa tela|esta tela|essa pagina|esta pagina)""",
            """\bo que (esta|ta|tem) (escrito )?na (minha )?tela""",
            """\bo que (eu )?(to|estou) (vendo|lendo|olhando)""",
            """\b(tua|sua|a tua|a sua) opiniao (sobre|de) (isso|isto)"""
        ).joinToString("|")
    )

    // t = frase já normalizada (minúscula, sem acento) pelo Brain
    fun wants(t: String): Boolean = re.containsMatchIn(t)

    fun answer(ctx: Context, question: String): String {
        if (!WhatsAppSendService.isEnabled(ctx)) {
            return "Para ler a tela, ative o Jarvis em Configurações, Acessibilidade, senhor."
        }
        val tela = WhatsAppSendService.readScreen()
        if (tela.isBlank()) {
            return "Não consegui ler nada na tela, senhor. Este aplicativo pode bloquear a leitura."
        }
        return Ai.ask(
            ctx,
            "Texto que está na tela do meu celular agora:\n" + tela +
                "\n\nPergunta: " + question +
                "\n(Responda sobre o conteúdo da tela, em no máximo duas frases curtas.)"
        )
    }
}
