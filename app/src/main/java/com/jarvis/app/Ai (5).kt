package com.jarvis.app

import android.content.Context
import android.os.StrictMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

object Ai {
    private val models = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-3.8-flash")
    private val history = ArrayList<Pair<String, String>>()
    @Volatile private var good: String? = null
    private const val SYSTEM =
        "Você é J.A.R.V.I.S, o assistente de IA do Tony Stark. Fale em português do Brasil, " +
        "chame o usuário de senhor Stark, seja elegante e espirituoso, e responda em no máximo " +
        "duas frases curtas, sem markdown, pois sua resposta será lida em voz alta."

    fun saveKey(ctx: Context, k: String) {
        ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
            .edit().putString("gkey", k.trim()).apply()
    }

    private fun key(ctx: Context): String =
        ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("gkey", "") ?: ""

    // Lê a mensagem de erro que o Google devolveu (pra gente saber o motivo de verdade)
    private fun errText(c: HttpURLConnection): String {
        return try {
            val b = c.errorStream?.bufferedReader()?.readText() ?: ""
            JSONObject(b).optJSONObject("error")?.optString("message", b) ?: b
        } catch (e: Exception) {
            ""
        }
    }

    fun ask(ctx: Context, text: String, imageB64: String? = null): String {
        val k = key(ctx)
        if (k.isEmpty()) {
            return "Para conversar, preciso da chave do Gemini, senhor. Segure o dedo na tela para configurar."
        }
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().permitAll().build())

        val contents = JSONArray()
        for ((role, msg) in history.takeLast(8)) {
            contents.put(
                JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", msg)))
            )
        }
        val userParts = JSONArray().put(JSONObject().put("text", text))
        if (imageB64 != null) {
            userParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", imageB64)
                )
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", userParts))
        val body = JSONObject()
        body.put("contents", contents)
        body.put(
            "system_instruction",
            JSONObject().put(
                "parts",
                JSONArray().put(
                    JSONObject().put(
                        "text",
                        if (imageB64 != null) SYSTEM + " A imagem anexada é o que a câmera do celular está vendo agora; " +
                            "responda à pergunta com base nela, dizendo o que você enxerga."
                        else SYSTEM
                    )
                )
            )
        )

        var busy = false
        var limited = false
        var slow = false
        val gm = good
        val order = if (gm != null) listOf(gm) + models.filter { it != gm } else models
        for (m in order) {
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                    val c = url.openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.connectTimeout = 6000
                    c.readTimeout = if (imageB64 != null) 25000 else 15000
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("x-goog-api-key", k)
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                    val code = c.responseCode
                    if (code == 404) break
                    if (code == 400 || code == 401 || code == 403) {
                        val why = errText(c)
                        return if (why.contains("API key", true) || why.contains("API_KEY", true)) {
                            "A chave parece inválida, senhor."
                        } else {
                            "A IA recusou o pedido, senhor. Motivo: " + why.take(140)
                        }
                    }
                    if (code == 429) {
                        limited = true
                        break
                    }
                    if (code == 500 || code == 502 || code == 503 || code == 504) {
                        busy = true
                        Thread.sleep(600)
                        continue
                    }
                    if (code != 200) return "O serviço de IA falhou, código $code. " + errText(c).take(100)
                    val raw = c.inputStream.bufferedReader().readText()
                    val root = JSONObject(raw)
                    val cands = root.optJSONArray("candidates")
                    val sb = StringBuilder()
                    val parts = cands?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                    if (parts != null) {
                        for (pi in 0 until parts.length()) {
                            val po = parts.optJSONObject(pi) ?: continue
                            if (po.optBoolean("thought", false)) continue
                            sb.append(po.optString("text", ""))
                        }
                    }
                    val reply = sb.toString().replace("*", "").trim()
                    if (reply.isEmpty()) {
                        val fr = cands?.optJSONObject(0)?.optString("finishReason", "") ?: ""
                        return "A IA não devolveu texto, senhor. Motivo: " + (if (fr.isEmpty()) "resposta vazia" else fr)
                    }
                    good = m
                    history.add("user" to (if (imageB64 != null) "[mostrei a câmera] " + text else text))
                    history.add("model" to reply)
                    return reply
                } catch (e: SocketTimeoutException) {
                    slow = true
                    break
                } catch (e: IOException) {
                    return "Sem conexão com a IA, senhor. (${e.javaClass.simpleName}: ${e.message}) [$m]"
                } catch (e: Exception) {
                    return "Não entendi a resposta da IA, senhor. (${e.javaClass.simpleName}: ${e.message})"
                }
            }
        }
        return if (limited) {
            "Atingi o limite gratuito por agora, senhor. Tente em instantes."
        } else if (slow) {
            "A IA demorou demais para responder, senhor. Tente de novo."
        } else if (busy) {
            "Os servidores do Google estão sobrecarregados agora, senhor. Tente de novo em instantes."
        } else {
            "Não encontrei um modelo de IA disponível, senhor."
        }
    }
}
