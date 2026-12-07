package com.jarvis.app

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.widget.Toast

class NotifService : NotificationListenerService() {

    companion object {
        class Msg(val quem: String, val texto: String, val sbn: StatusBarNotification)

        @Volatile var ultima: Msg? = null
    }

    private fun aviso(t: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, t, Toast.LENGTH_LONG).show()
        }
    }

    override fun onListenerConnected() {
        aviso("Jarvis conectado às notificações")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        aviso("Notif de: " + sbn.packageName)
        if (!sbn.packageName.startsWith("com.whatsapp")) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val quem = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val texto = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        if (quem == "WhatsApp") return

        ultima = Msg(quem, texto, sbn)
        aviso("Jarvis viu: $quem")
        ListenService.speak("Mensagem de $quem, senhor.")
    }
}
