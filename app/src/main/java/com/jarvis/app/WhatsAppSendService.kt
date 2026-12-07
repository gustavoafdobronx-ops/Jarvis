package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// Aperta o botão "Enviar" do WhatsApp quando o Jarvis abre uma conversa com mensagem pronta.
// Só age por 20 segundos depois de um comando de mensagem, e só dentro do WhatsApp.
class WhatsAppSendService : AccessibilityService() {

    companion object {
        @Volatile
        var armedUntil = 0L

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
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (System.currentTimeMillis() > armedUntil) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (!pkg.startsWith("com.whatsapp")) return
        val send = findSend(root, pkg) ?: return
        if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            armedUntil = 0L
        }
    }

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
