package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.Settings
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Brain {
    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    fun isWake(raw: String): Boolean {
        val t = norm(raw)
        return t.contains("jarvis") || t.contains("jarvi") || t.contains("papai chegou")
    }

    fun run(ctx: Context, raw: String): String {
        if (raw.trim().lowercase().startsWith("chave ")) {
            Ai.saveKey(ctx, raw.trim().substringAfter(" "))
            return "Chave salva, senhor Stark. Agora podemos conversar."
        }
        val t = norm(raw)
            .replace(Regex("^.*?(jarvis|jarvi)[,.!?]*\\s*"), "")
            .replace(Regex("^acorda,? (nenem|crianca),? o papai chegou[,.!?]*\\s*"), "")
            .trim()
        val question = raw.replace(Regex("(?i)jarvis[,.!?]*"), "").trim()
        return try {
            when {
                t.isEmpty() || t == "o papai chegou" -> "Às suas ordens, senhor Stark."
                t.contains("lanterna") -> torch(ctx, !(t.contains("apag") || t.contains("desl")))
                t.contains("wifi") || t.contains("wi-fi") -> {
                    settings(ctx, Settings.ACTION_WIFI_SETTINGS)
                    "Abrindo o Wi-Fi, senhor."
                }
                t.contains("bluetooth") -> {
                    settings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
                    "Abrindo o Bluetooth, senhor."
                }
                t.startsWith("abrir ") || t.startsWith("abre ") || t.startsWith("abra ") -> {
                    val name = t.substringAfter(" ").removePrefix("o ").removePrefix("a ").trim()
                    openApp(ctx, name)
                }
                Regex("\\bque horas?\\b|\\bhoras? (sao|e)\\b").containsMatchIn(t) -> {
                    val f = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
                    f.timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
                    "Agora são ${f.format(Date())} no horário de Brasília, senhor."
                }
                Regex("\\bque dia\\b|\\bdata de hoje\\b|\\bqual a data\\b").containsMatchIn(t) -> {
                    val f = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
                    f.timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
                    "Hoje é ${f.format(Date())}, senhor."
                }
                t.startsWith("pesquis") || t.startsWith("busca") -> {
                    val q = t.substringAfter(" ", "")
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(i)
                    "Pesquisando $q, senhor."
                }
                else -> Ai.ask(ctx, question)
            }
        } catch (e: Exception) {
            "Não consegui executar isso, senhor."
        }
    }

    private fun settings(ctx: Context, action: String) {
        val i = Intent(action)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private fun torch(ctx: Context, on: Boolean): String {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.setTorchMode(cm.cameraIdList[0], on)
        return if (on) "Lanterna ligada, senhor." else "Lanterna desligada."
    }

    private fun openApp(ctx: Context, name: String): String {
        val key = name.replace(" ", "")
        if (key.isEmpty()) return "Qual app, senhor?"
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = pm.queryIntentActivities(i, 0).firstOrNull {
            norm(it.loadLabel(pm).toString()).replace(" ", "").contains(key)
        } ?: return "Não encontrei o app $name no celular."
        val launch = pm.getLaunchIntentForPackage(app.activityInfo.packageName)
            ?: return "Não consegui abrir esse app, senhor."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(launch)
        return "Abrindo ${app.loadLabel(pm)}, senhor."
    }
}
