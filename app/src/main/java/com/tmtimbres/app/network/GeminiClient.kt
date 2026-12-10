package com.tmtimbres.app.network

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String = "",
    val apkUrl: String = "",
    val notes: String = ""
)

suspend fun checkRemoteUpdate(manifestUrl: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
    if (manifestUrl.isBlank()) return@withContext null
    runCatching {
        val url = URL(manifestUrl.trim())
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 15000
        }
        val code = conn.responseCode
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
        }.orEmpty()
        conn.disconnect()
        if (code !in 200..299 || raw.isBlank()) return@withContext null
        val obj = JSONObject(raw)
        val vCode = obj.optInt("versionCode", -1)
        if (vCode <= 0) return@withContext null
        AppUpdateInfo(
            versionCode = vCode,
            versionName = obj.optString("versionName", ""),
            apkUrl = obj.optString("apkUrl", ""),
            notes = obj.optString("notes", "")
        )
    }.getOrNull()
}

suspend fun askGemini(apiKey: String, prompt: String, chords: String): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) return@withContext "Cole sua chave da API Gemini para usar o assistente."
    runCatching {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${Uri.encode(apiKey.trim())}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }
        val text = buildString {
            append("Assistente de teclado e harmonia em português.\n")
            if (chords.isNotBlank()) append("Cifras:\n$chords\n\n")
            append("Pedido: $prompt")
        }
        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text))))
        )
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
            it.write(body.toString())
            it.flush()
        }
        val code = conn.responseCode
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
        }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) "Erro da API ($code)."
        else JSONObject(raw).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim().takeUnless { it.isNullOrBlank() } ?: "Sem resposta."
    }.getOrElse { "Falha de rede: ${it.message}" }
}
