package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object Brain {
    private val brt = TimeZone.getTimeZone("America/Sao_Paulo")

    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    fun isWake(raw: String): Boolean {
        val t = norm(raw)
        return t.contains("jarvis") || t.contains("jarvi") || t.contains("papai chegou")
    }

    fun runAsync(ctx: Context, raw: String, cb: (String) -> Unit) {
        val h = Handler(Looper.getMainLooper())
        Thread {
            val r = try {
                run(ctx, raw)
            } catch (e: Exception) {
                "Não consegui executar isso, senhor."
            }
            h.post { cb(r) }
        }.start()
    }

    fun briefingAsync(ctx: Context, cb: (String) -> Unit) {
        val h = Handler(Looper.getMainLooper())
        Thread {
            val r = try {
                briefing(ctx)
            } catch (e: Exception) {
                "Online, senhor Stark."
            }
            h.post { cb(r) }
        }.start()
    }

    fun briefing(ctx: Context): String {
        val hour = Calendar.getInstance(brt).get(Calendar.HOUR_OF_DAY)
        val g = if (hour in 5..11) "Bom dia" else if (hour in 12..17) "Boa tarde" else "Boa noite"
        val f = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
        f.timeZone = brt
        return "$g, senhor Stark. São ${f.format(Date())}, horário de Brasília. " + weather(ctx)
    }

    private fun get(url: String): String {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().permitAll().build())
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        return c.inputStream.bufferedReader().readText()
    }

    private fun desc(code: Int): String = when (code) {
        0 -> "céu limpo"
        1, 2 -> "poucas nuvens"
        3 -> "nublado"
        45, 48 -> "neblina"
        in 51..57 -> "garoa"
        in 61..67 -> "chuva"
        in 71..77 -> "neve"
        in 80..82 -> "pancadas de chuva"
        in 95..99 -> "tempestade"
        else -> "tempo variável"
    }

    fun weather(ctx: Context): String {
        val city = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("city", "") ?: ""
        if (city.isEmpty()) {
            return "Para a previsão do tempo, digite no campo: cidade, e o nome da sua cidade."
        }
        return try {
            val g = JSONObject(
                get("https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(city) + "&count=1&language=pt")
            )
            val results = g.optJSONArray("results") ?: return "Não encontrei a cidade $city, senhor."
            val o = results.getJSONObject(0)
            val lat = o.getDouble("latitude")
            val lon = o.getDouble("longitude")
            val name = o.optString("name", city)
            val w = JSONObject(
                get(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code&daily=precipitation_probability_max" +
                        "&timezone=America%2FSao_Paulo&forecast_days=1"
                )
            )
            val cur = w.getJSONObject("current")
            val temp = cur.getDouble("temperature_2m").roundToInt()
            val code = cur.getInt("weather_code")
            val rain = w.getJSONObject("daily").getJSONArray("precipitation_probability_max").optInt(0, -1)
            val rainText = if (rain >= 0) " A chance de chuva hoje é de $rain por cento." else ""
            "Em $name faz $temp graus, com ${desc(code)}.$rainText"
        } catch (e: Exception) {
            "Não consegui consultar o clima agora, senhor."
        }
    }

    fun run(ctx: Context, raw: String): String {
        val low = raw.trim().lowercase()
        if (low.startsWith("chave ")) {
            Ai.saveKey(ctx, raw.trim().substringAfter(" "))
            return "Chave salva, senhor Stark. Agora podemos conversar."
        }
        if (low.startsWith("cidade ")) {
            val c = raw.trim().substringAfter(" ").trim()
            ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit().putString("city", c).apply()
            return "Cidade salva: $c, senhor."
        }
        val t = norm(raw)
            .replace(Regex("^.*?(jarvis|jarvi)[,.!?]*\\s*"), "")
            .replace(Regex("^acorda,? (nenem|crianca),? o papai chegou[,.!?]*\\s*"), "")
            .trim()
        val question = raw.replace(Regex("(?i)jarvis[,.!?]*"), "").trim()
        return try {
            when {
                norm(raw).contains("papai chegou") -> briefing(ctx)
                t.isEmpty() -> "Às suas ordens, senhor Stark."
                t.contains("bom dia") || t.contains("boa tarde") || t.contains("boa noite") ||
                    t.contains("resumo") || t.contains("briefing") -> briefing(ctx)
                t.contains("clima") || t.contains("previsao") || t.contains("chover") ||
                    t.contains("chuva") || t.contains("temperatura") ||
                    t.contains("como esta o tempo") || t.contains("como ta o tempo") -> weather(ctx)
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
                    f.timeZone = brt
                    "Agora são ${f.format(Date())} no horário de Brasília, senhor."
                }
                Regex("\\bque dia\\b|\\bdata de hoje\\b|\\bqual a data\\b").containsMatchIn(t) -> {
                    val f = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
                    f.timeZone = brt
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
