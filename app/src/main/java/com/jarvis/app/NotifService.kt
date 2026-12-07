package com.jarvis.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {

    companion object {
        class Msg(val quem: String, val texto: String, val sbn: StatusBarNotification)

        @Volatile var ultima: Msg? = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!sbn.packageName.startsWith("com.whatsapp")) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val quem = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val texto = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        if (quem == "WhatsApp") return

        val antes = ultima
        if (antes != null && antes.quem == quem && antes.texto == texto) return

        ultima = Msg(quem, texto, sbn)
        ListenService.speak("Mensagem de $quem, senhor.")
    }
}
