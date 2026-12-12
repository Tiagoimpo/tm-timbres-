package com.tmtimbres.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

suspend fun askGemini(apiKey: String, prompt: String, chords: String): String = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
        return@withContext "Cole sua chave da API Gemini para usar o assistente."
    }

    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isBlank() && chords.isBlank()) {
        return@withContext "Digite uma pergunta ou cifra para enviar ao assistente."
    }

    runCatching {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", cleanKey)
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }

        try {
            val text = buildString {
                append("Assistente de teclado e harmonia em português.\n")
                if (chords.isNotBlank()) {
                    append("Cifras:\n${chords.trim()}\n\n")
                }
                append("Pedido: ${cleanPrompt.ifBlank { "Analise as cifras e sugira harmonias ou voicings." }}")
            }

            val body = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text))
                    )
                )
            )

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code !in 200..299) {
                return@runCatching "Erro da API ($code)."
            }

            val parts = JSONObject(raw)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")

            val combinedText = if (parts != null) {
                buildString {
                    for (i in 0 until parts.length()) {
                        val partText = parts.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                        if (partText.isNotEmpty()) {
                            if (isNotEmpty()) append("\n")
                            append(partText)
                        }
                    }
                }
            } else {
                ""
            }

            combinedText.ifBlank { "Sem resposta." }
        } finally {
            conn.disconnect()
        }
    }.getOrElse { err ->
        val reason = err.message?.trim().orEmpty()
        if (reason.isNotEmpty()) "Falha de rede: $reason" else "Falha de rede."
    }
}
