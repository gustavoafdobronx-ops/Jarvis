package com.jarvis.app

import android.app.SearchManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.io.StringReader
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
        // O reconhecedor de voz erra o nome: aceita variações (jarves, garvis, xarvis, já vis...)
        return t.contains("jarvis") || t.contains("jarvi") || t.contains("papai chegou") ||
            Regex("\\b(jarv\\w{0,3}|garvis|garvi|gervis|xarvis|charvis|jarbis|ja vis|ja vi|jar vis|jarvs)\\b").containsMatchIn(t)
    }

    private val visionRe = Regex(
        "(o que (e|eh) (isso|isto|aquilo|esse|essa|este|esta)|que (coisa|objeto|cor|animal|planta|marca) (e|eh)|" +
        "o que (voce|vc) (ve|esta vendo|enxerga)|o que (tem|ha) (aqui|na camera|na imagem|na minha frente)|" +
        "o que estou (segurando|mostrando)|descrev|identifi(que|ca)|(olha|veja|ve) (isso|isto|aqui)|" +
        "(leia|le|traduz|traduza) (isso|isto|esse texto|este texto))"
    )

    // Olha pela câmera (precisa estar aberta) e responde com a IA
    private fun seeAndAnswer(ctx: Context, question: String): String {
        val g = GestureActivity.current
            ?: return "Preciso que a câmera esteja aberta, senhor. Diga: Jarvis, abrir câmera."
        val box = arrayOfNulls<String>(1)
        val latch = java.util.concurrent.CountDownLatch(1)
        g.snapshot { b ->
            box[0] = b
            latch.countDown()
        }
        latch.await(4, java.util.concurrent.TimeUnit.SECONDS)
        val img = box[0] ?: return "Não consegui captar a imagem da câmera, senhor."
        return Ai.ask(ctx, question, img)
    }

    // Abre uma tela do Jarvis pela Activity que está na frente (o Android bloqueia abrir tela a partir de serviço)
    fun launch(ctx: Context, i: Intent) {
        Handler(Looper.getMainLooper()).post {
            val a = MainActivity.current
            try {
                if (a != null) {
                    a.startActivity(i)
                } else {
                    ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } catch (e: Exception) {
            }
        }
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
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
        return c.inputStream.bufferedReader().readText()
    }

    // Notícias de fundos imobiliários (Google Notícias RSS, de graça e sem chave)
    fun headlines(): JSONArray {
        val out = parseRss(
            get("https://news.google.com/rss/search?q=" + Uri.encode("fundos imobiliários FII") + "&hl=pt-BR&gl=BR&ceid=BR:pt-419")
        )
        if (out.length() > 0) return out
        return parseRss(get("https://g1.globo.com/rss/g1/"))
    }

    private fun parseRss(xml: String): JSONArray {
        val p = Xml.newPullParser()
        p.setInput(StringReader(xml))
        val out = JSONArray()
        var inItem = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT && out.length() < 6) {
            if (ev == XmlPullParser.START_TAG) {
                if (p.name == "item") inItem = true
                else if (inItem && p.name == "title") out.put(p.nextText().trim())
            } else if (ev == XmlPullParser.END_TAG && p.name == "item") {
                inItem = false
            }
            ev = p.next()
        }
        return out
    }

    // Cotações dos últimos 30 dias de alguns fundos imobiliários (Yahoo Finance)
    fun quotes(): JSONArray {
        val out = JSONArray()
        for (tk in listOf("HGLG11", "MXRF11", "KNRI11", "XPML11", "VISC11")) {
            try {
                val j = JSONObject(get("https://query1.finance.yahoo.com/v8/finance/chart/" + tk + ".SA?range=1mo&interval=1d"))
                val r = j.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
                val cl = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close")
                val h = JSONArray()
                for (i in 0 until cl.length()) {
                    if (!cl.isNull(i)) h.put(cl.getDouble(i))
                }
                if (h.length() < 2) continue
                val last = h.getDouble(h.length() - 1)
                val prev = h.getDouble(h.length() - 2)
                val o = JSONObject()
                o.put("s", tk)
                o.put("p", Math.round(last * 100) / 100.0)
                o.put("c", Math.round((last / prev - 1) * 10000) / 100.0)
                o.put("h", h)
                out.put(o)
            } catch (e: Exception) {
            }
        }
        return out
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
            return "Para a previsão do tempo, preciso da sua cidade, senhor. Segure o dedo na tela para configurar."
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

    // Dados do clima pra tela deitada (temperatura, umidade, chance de chuva)
    fun weatherNow(ctx: Context): JSONObject? {
        val city = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("city", "") ?: ""
        if (city.isEmpty()) return null
        return try {
            val g = JSONObject(
                get("https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(city) + "&count=1&language=pt")
            )
            val results = g.optJSONArray("results") ?: return null
            val o = results.getJSONObject(0)
            val lat = o.getDouble("latitude")
            val lon = o.getDouble("longitude")
            val name = o.optString("name", city)
            val w = JSONObject(
                get(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,weather_code" +
                        "&daily=precipitation_probability_max&timezone=America%2FSao_Paulo&forecast_days=1"
                )
            )
            val cur = w.getJSONObject("current")
            JSONObject()
                .put("temp", cur.getDouble("temperature_2m").roundToInt())
                .put("hum", cur.optInt("relative_humidity_2m", -1))
                .put("rain", w.getJSONObject("daily").getJSONArray("precipitation_probability_max").optInt(0, -1))
                .put("city", name)
        } catch (e: Exception) {
            null
        }
    }

    // Alarme de verdade no relógio do celular
    private fun alarm(ctx: Context, t: String): String {
        if (Regex("cancel|apag|delet|desativ|remov|tirar").containsMatchIn(t)) {
            ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Abrindo seus alarmes, senhor. Lá o senhor pode apagar o que quiser."
        }
        val words = mapOf(
            "uma" to 1, "duas" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6,
            "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10, "onze" to 11, "doze" to 12
        )
        var h = -1
        var m = 0
        val d = Regex("(\\d{1,2})\\s*(?::|h|hrs?|horas?)\\s*(\\d{2})?").find(t)
            ?: Regex("\\bas\\s+(\\d{1,2})\\b").find(t)
            ?: Regex("\\b(\\d{1,2})\\s+da\\s+(?:manha|tarde|noite)").find(t)
        if (d != null) {
            h = d.groupValues[1].toInt()
            if (d.groupValues.size > 2 && d.groupValues[2].length == 2 && d.groupValues[2].all { it.isDigit() }) {
                m = d.groupValues[2].toInt()
            }
        } else {
            val w = Regex("\\b(uma|duas|tres|quatro|cinco|seis|sete|oito|nove|dez|onze|doze)\\s+horas?").find(t)
            if (w != null) h = words[w.groupValues[1]] ?: -1
        }
        if (t.contains("meio dia")) { h = 12; m = 0 }
        if (t.contains("meia noite")) { h = 0; m = 0 }
        if (h < 0) return "Não entendi o horário do alarme, senhor. Diga, por exemplo: alarme às 7 e meia da manhã."
        if (m == 0 && Regex("\\be meia\\b").containsMatchIn(t)) m = 30
        if (m == 0 && Regex("\\be (um )?quarto\\b").containsMatchIn(t)) m = 15
        if ((t.contains("da tarde") || t.contains("da noite")) && h in 1..11) h += 12
        if (t.contains("da manha") && h == 12) h = 0
        if (h > 23 || m > 59) return "Esse horário não existe, senhor."

        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
            return "Não achei o app de relógio no celular, senhor."
        }
        val hhmm = String.format(Locale.US, "%02d:%02d", h, m)
        val c = Calendar.getInstance(brt)
        val nowMin = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        if (t.contains("amanha") && h * 60 + m > nowMin) {
            return "Alarme marcado para as $hhmm, senhor. Atenção: o relógio do celular só aceita o próximo horário, então ele toca hoje ainda."
        }
        return "Alarme marcado para as $hhmm, senhor."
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

                // ---- NOVOS COMANDOS ----
                // Fechar globo / notícias / câmera (um, dois ou os três; "tudo" fecha todos e volta pra tela inicial)
                Regex("\\b(fech\\w*|some|sumir|tira\\w*|remov\\w*|esconde\\w*|encerr\\w*)\\b").containsMatchIn(t) &&
                    (t.contains("noticia") || t.contains("camera") || t.contains("cotac") || t.contains("tudo") ||
                        t.contains("todos") || t.contains("tres") ||
                        (t.contains("globo") && GestureActivity.current != null)) -> {
                    val g = GestureActivity.current
                    val all = t.contains("tudo") || t.contains("todos") || t.contains("tres")
                    val wantGlobe = all || t.contains("globo")
                    val wantNews = all || t.contains("noticia") || t.contains("cotac")
                    val wantCam = all || t.contains("camera")
                    if (wantGlobe) MainActivity.current?.hideMiniGlobe()
                    if (g == null) {
                        if (wantGlobe) "Fechado, senhor." else "Não tem nada aberto para fechar, senhor."
                    } else {
                        g.closeWidgets(wantGlobe, wantNews, wantCam)
                        if (all) "Tudo fechado, senhor."
                        else {
                            val parts = ArrayList<String>()
                            if (wantGlobe) parts.add("o globo")
                            if (wantNews) parts.add("as notícias")
                            if (wantCam) parts.add("a câmera")
                            "Fechei " + parts.joinToString(" e ") + ", senhor."
                        }
                    }
                }
                t.contains("camera") && (t.contains("traseira") || t.contains("de tras") || t.contains("virar") ||
                    t.contains("vira ") || t.contains("troca") || t.contains("frente") || t.contains("frontal")) -> {
                    val g = GestureActivity.current
                    if (g == null) {
                        "Abra a câmera primeiro, senhor."
                    } else if (t.contains("traseira") || t.contains("de tras")) {
                        g.flip("environment"); "Câmera traseira, senhor."
                    } else if (t.contains("frente") || t.contains("frontal")) {
                        g.flip("user"); "Câmera frontal, senhor."
                    } else {
                        g.flip(null); "Trocando a câmera, senhor."
                    }
                }
                visionRe.containsMatchIn(t) -> seeAndAnswer(ctx, question)
                // Tela de gestos aberta (câmera/notícias): o globo vira um painel junto com os outros
                t.contains("globo") && GestureActivity.current != null &&
                    !(t.contains("tela cheia") || t.contains("grande") || t.contains("completo")) -> {
                    val g = GestureActivity.current
                    if (Regex("\\b(fech\\w*|some|sumir|tira\\w*|remov\\w*|esconde\\w*)\\b").containsMatchIn(t)) {
                        g?.closeGlobe(); "Globo fechado, senhor."
                    } else {
                        g?.openGlobe(); "Globo aberto, senhor. Use a pinça para girar e duas mãos para o zoom."
                    }
                }
                t.contains("globo") && Regex("\\b(fech\\w*|some|sumir|tira\\w*|remov\\w*|esconde\\w*)\\b").containsMatchIn(t) -> {
                    MainActivity.current?.hideMiniGlobe()
                    "Globo fechado, senhor."
                }
                t.contains("globo") && (t.contains("tela cheia") || t.contains("grande") || t.contains("completo")) -> {
                    MainActivity.current?.hideMiniGlobe()
                    GestureActivity.current?.closeGlobe()
                    launch(ctx, Intent(ctx, GlobeActivity::class.java)); "Abrindo o globo em tela cheia, senhor."
                }
                t.contains("globo") -> {
                    val m = MainActivity.current
                    if (m != null) {
                        m.showMiniGlobe(); "Globo no canto, senhor. Toque nele para abrir."
                    } else {
                        launch(ctx, Intent(ctx, GlobeActivity::class.java)); "Abrindo o globo, senhor."
                    }
                }
                t.contains("alarme") || t.contains("despertador") -> alarm(ctx, t)
                t.contains("camera") -> { launch(ctx, Intent(ctx, GestureActivity::class.java).putExtra("cam", true)); "Abrindo a câmera, senhor." }
                t.contains("noticia") && Regex("\\b(leia|ler|le|resum\\w*)\\b").containsMatchIn(t) -> {
                    val hl = headlines()
                    val sb = StringBuilder("Senhor, as principais notícias. ")
                    for (k in 0 until minOf(3, hl.length())) sb.append(hl.getString(k)).append(". ")
                    sb.toString()
                }
                t.contains("noticia") -> { launch(ctx, Intent(ctx, GestureActivity::class.java).putExtra("news", true)); "Abrindo as notícias, senhor." }
                t.contains("gesto") -> { launch(ctx, Intent(ctx, GestureActivity::class.java)); "Modo gestos ativado, senhor." }
                t.contains("averigu") && t.contains("resenha") -> "Todos os betinhas estão moggados Senhor Stark."
                t.contains("hora do hentai") -> "Sim senhor, seu hentai está pronto pra assistir."
                t.contains("chupa minha pika") -> "Beleza chefinho, irei engolir tudo."
                isWhatsApp(t) -> whatsapp(ctx, raw, t)
                t.contains("volume") -> volume(ctx, t)
                isMusicControl(t) -> musicControl(ctx, t)
                isPlayMusic(t) -> playSpotify(ctx, t)
                // ---- FIM DOS NOVOS COMANDOS ----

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
                isSite(t) -> openSite(ctx, t)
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
            "Não consegui executar isso, senhor. (" + e.javaClass.simpleName + ": " + (e.message ?: "") + ")"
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

    // =====================================================================
    //  VOLUME
    // =====================================================================
    private fun volume(ctx: Context, t: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val step = maxOf(1, max / 5)
        val num = Regex("\\b(\\d{1,3})\\b").find(t)?.value?.toIntOrNull()
        val lower = Regex("\\b(abaix\\w*|diminu\\w*|baix\\w*|menos|reduz\\w*)\\b").containsMatchIn(t)
        val raise = Regex("\\b(aument\\w*|sobe|suba|sub\\w*|mais|alto|elev\\w*)\\b").containsMatchIn(t)

        val novo = when {
            t.contains("maximo") -> max
            t.contains("minimo") || t.contains("mudo") || t.contains("zero") -> 0
            num != null -> (num.coerceIn(0, 100) * max) / 100
            lower -> (cur - step).coerceAtLeast(0)
            raise -> (cur + step).coerceAtMost(max)
            else -> return "Quer aumentar ou abaixar o volume, senhor?"
        }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, novo, AudioManager.FLAG_SHOW_UI)
        val pct = if (max > 0) (novo * 100) / max else 0
        return "Volume em $pct por cento, senhor."
    }

    // =====================================================================
    //  SPOTIFY
    // =====================================================================
    private fun isMusicControl(t: String): Boolean =
        Regex("\\b(pausa|pausar|pause)\\b|\\b(para|parar|pare)\\b.*\\bmusica\\b|\\b(proxima|pula|pular)\\b.*\\bmusica\\b|\\bmusica\\b.*\\b(proxima|pula|pular)\\b|\\b(continua|continuar|retoma|despausa)\\b.*\\bmusica\\b")
            .containsMatchIn(t)

    private fun isPlayMusic(t: String): Boolean =
        t.contains("spotify") && !t.startsWith("abrir ") && !t.startsWith("abre ") && !t.startsWith("abra ") ||
            Regex("^(toca|tocar|toque)\\s+\\S").containsMatchIn(t) ||
            (Regex("^(coloca|colocar|coloque|bota|botar|bote|poe|ponha)\\b").containsMatchIn(t) && t.contains("musica"))

    private fun mediaKey(ctx: Context, key: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private fun musicControl(ctx: Context, t: String): String {
        return when {
            Regex("\\b(proxima|pula|pular)\\b").containsMatchIn(t) -> {
                mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
                "Próxima música, senhor."
            }
            Regex("\\b(continua|continuar|retoma|despausa)\\b").containsMatchIn(t) -> {
                mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
                "Retomando, senhor."
            }
            else -> {
                mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
                "Música pausada, senhor."
            }
        }
    }

    private fun playSpotify(ctx: Context, t: String): String {
        var q = t.replace(Regex("\\b(no|do|pelo|na|em)\\s+spotify\\b"), " ").replace("spotify", " ")
        q = q.replace(Regex("^(toca|tocar|toque|coloca|colocar|coloque|bota|botar|bote|poe|ponha|reproduz|reproduza|play)\\s+"), "")
        q = q.replace(Regex("^(a |uma |umas )?(musica|musicas|cancao|som)\\s*(da |de |do |dos |das )?"), "")
        q = q.replace(Regex("\\s+"), " ").trim()

        if (q.isEmpty()) {
            val launch = ctx.packageManager.getLaunchIntentForPackage("com.spotify.music")
                ?: return "Não encontrei o Spotify no celular, senhor."
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(launch)
            return "Abrindo o Spotify, senhor."
        }
        return try {
            val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            i.setPackage("com.spotify.music")
            i.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            i.putExtra(SearchManager.QUERY, q)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            "Tocando $q no Spotify, senhor."
        } catch (e: Exception) {
            try {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q)))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
                "Procurando $q no Spotify, senhor."
            } catch (e2: Exception) {
                "Não consegui abrir o Spotify, senhor."
            }
        }
    }

    // Música de abertura: toca "Back in Black" no Spotify quando o Jarvis abre
    fun playIntro(ctx: Context) {
        try {
            playSpotify(ctx, "back in black acdc")
        } catch (e: Exception) {
        }
    }

    // =====================================================================
    //  SITES
    // =====================================================================
    private val knownSites = mapOf(
        "youtube" to "https://www.youtube.com",
        "google" to "https://www.google.com",
        "gmail" to "https://mail.google.com",
        "instagram" to "https://www.instagram.com",
        "facebook" to "https://www.facebook.com",
        "twitter" to "https://x.com",
        "x" to "https://x.com",
        "tiktok" to "https://www.tiktok.com",
        "github" to "https://github.com",
        "netflix" to "https://www.netflix.com",
        "wikipedia" to "https://pt.wikipedia.org",
        "g1" to "https://g1.globo.com",
        "chatgpt" to "https://chatgpt.com",
        "reddit" to "https://www.reddit.com",
        "twitch" to "https://www.twitch.tv",
        "amazon" to "https://www.amazon.com.br",
        "mercadolivre" to "https://www.mercadolivre.com.br",
        "whatsappweb" to "https://web.whatsapp.com"
    )

    // "abrir site ...", "abrir google.com", "abrir youtube ponto com"
    private fun isSite(t: String): Boolean {
        if (!Regex("^(abrir|abre|abra|acessar|acessa|acesse)\\b").containsMatchIn(t)) return false
        return Regex("\\b(site|pagina)\\b").containsMatchIn(t) ||
            t.contains("ponto com") ||
            Regex("[a-z0-9]\\.(com|br|org|net|io|gov|edu|tv|me)\\b").containsMatchIn(t)
    }

    private fun openSite(ctx: Context, t: String): String {
        var s = t.replace(Regex("^(abrir|abre|abra|acessar|acessa|acesse)\\s+"), "")
        s = s.replace(Regex("^(o |a )?(site|pagina)\\s+(do |da |de )?"), "")
        s = s.replace("ponto com ponto br", ".com.br")
            .replace("ponto com", ".com")
            .replace("ponto br", ".br")
            .replace("ponto org", ".org")
            .replace("ponto net", ".net")
        s = s.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return "Qual site, senhor?"
        val key = s.replace(" ", "")
        val known = knownSites[key]
        val isDomain = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+(/\\S*)?$").matches(key)
        val url: String = when {
            known != null -> known
            key.startsWith("http") -> key
            isDomain -> "https://$key"
            else -> "https://www.google.com/search?q=" + Uri.encode(s)
        }
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launch(ctx, i)
        return if (known != null || key.startsWith("http") || isDomain) {
            "Abrindo $s, senhor."
        } else {
            "Não achei esse site, senhor. Pesquisei $s no Google."
        }
    }

    // =====================================================================
    //  WHATSAPP
    // =====================================================================
    private val actionWords =
        Regex("\\b(liga|ligar|ligue|chama|chame|chamar|telefona|ligacao|mensagem|msg|manda|mande|envia|envie|enviar|escreve|escreva)\\b")

    private fun isWhatsApp(t: String): Boolean {
        val mentions = t.contains("whatsapp") || t.contains("zap")
        if (mentions && actionWords.containsMatchIn(t)) return true
        return Regex("^(manda|mande|envia|envie|enviar|escreve|escreva)\\b.*\\b(mensagem|msg)\\b").containsMatchIn(t)
    }

    private val nameRegex = Regex(
        "(?i)\\b(?:para o|para a|para|pro|pra|ao|pela|pelo)\\s+(.+?)" +
            "(?=\\s+(?:no|pelo|via)\\s+(?:whatsapp|zap)|\\s+(?:dizendo|falando|escrevendo|escrito|com o texto|com a mensagem)\\b|\\s+que\\s|\\s*:|[,.!?]|$)"
    )
    private val callNameRegex = Regex(
        "(?i)\\b(?:liga|ligue|ligar|chama|chame|chamar|telefona)\\s+(?:para\\s+|pra\\s+|pro\\s+|o\\s+|a\\s+)?(.+?)" +
            "(?=\\s+(?:no|pelo|via)\\s+(?:whatsapp|zap)|[,.!?]|$)"
    )
    private val textRegex = Regex("(?i)(?:dizendo que|dizendo|falando que|falando|escrevendo|escrito|que diz|com o texto|com a mensagem|:)\\s*:?\\s*(.+)$")

    private fun whatsapp(ctx: Context, raw: String, t: String): String {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "Preciso da permissão de contatos, senhor. Abra o Jarvis e aceite o pedido."
        }
        val hasText = Regex("\\b(mensagem|msg|dizendo|falando|escrevendo|escrito)\\b").containsMatchIn(t)
        val isCall = Regex("\\b(liga|ligar|ligue|chama|chame|chamar|telefona|ligacao)\\b").containsMatchIn(t) && !hasText

        val name = (if (isCall) callNameRegex.find(raw) ?: nameRegex.find(raw) else nameRegex.find(raw))
            ?.groupValues?.get(1)?.trim()
            ?.replace(Regex("(?i)^(?:o\\s+|a\\s+)?(?:contato\\s+)?(?:salvo\\s+como\\s+|chamado\\s+|chamada\\s+)?(?:meu\\s+|minha\\s+)?"), "")
            ?.trim()
        if (name.isNullOrEmpty()) return "Para quem, senhor?"

        if (isCall) {
            val voip = findWhatsAppCall(ctx, name)
            if (voip != null) {
                val i = Intent(Intent.ACTION_VIEW)
                i.setDataAndType(
                    ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, voip.second),
                    "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
                )
                i.setPackage("com.whatsapp")
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
                return "Ligando para ${voip.first} no WhatsApp, senhor."
            }
            val c = findContact(ctx, name) ?: return "Não encontrei $name nos contatos, senhor."
            openChat(ctx, c.second, null)
            return "Abri a conversa com ${c.first}, senhor. Toque no telefone para ligar."
        }

        val c = findContact(ctx, name) ?: return "Não encontrei $name nos contatos, senhor."
        val msg = textRegex.find(raw)?.groupValues?.get(1)?.trim()
            ?.replaceFirstChar { it.uppercase() }
        if (msg.isNullOrEmpty()) {
            openChat(ctx, c.second, null)
            return "Abri a conversa com ${c.first}, senhor."
        }
        // Se o serviço de acessibilidade estiver ligado, o Jarvis aperta "enviar" sozinho
        val auto = WhatsAppSendService.isEnabled(ctx)
        if (auto) WhatsAppSendService.arm()
        openChat(ctx, c.second, msg)
        return if (auto) {
            "Enviando para ${c.first}, senhor."
        } else {
            "Mensagem pronta para ${c.first}, senhor. Toque em enviar. Para eu enviar sozinho, ative o Jarvis em Acessibilidade."
        }
    }

    private fun openChat(ctx: Context, number: String, text: String?) {
        var digits = number.filter { it.isDigit() }
        if (digits.length <= 11) digits = "55$digits"
        var url = "https://wa.me/$digits"
        if (!text.isNullOrEmpty()) url += "?text=" + Uri.encode(text)
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            i.setPackage("com.whatsapp")
            ctx.startActivity(i)
        } catch (e: Exception) {
            i.setPackage(null)
            ctx.startActivity(i)
        }
    }

    // Procura o contato pelo nome (ignora acento e maiúscula). Devolve (nome, número).
    private fun findContact(ctx: Context, name: String): Pair<String, String>? {
        val want = norm(name).trim()
        if (want.isEmpty()) return null
        var best: Pair<String, String>? = null
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                val nn = norm(n).trim()
                if (nn == want) return Pair(n, num)
                if (best == null && (nn.contains(want) || (nn.length >= 3 && want.contains(nn)))) {
                    best = Pair(n, num)
                }
            }
        }
        return best
    }

    // Procura o contato que tem ligação pelo WhatsApp. Devolve (nome, id do registro).
    private fun findWhatsAppCall(ctx: Context, name: String): Pair<String, Long>? {
        val want = norm(name).trim()
        if (want.isEmpty()) return null
        var best: Pair<String, Long>? = null
        ctx.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME),
            ContactsContract.Data.MIMETYPE + "=?",
            arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.voip.call"),
            null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val n = c.getString(1) ?: continue
                val nn = norm(n).trim()
                if (nn == want) return Pair(n, id)
                if (best == null && (nn.contains(want) || (nn.length >= 3 && want.contains(nn)))) {
                                        best = Pair(n, id)
                }
            }
        }
        return best
    }
}
