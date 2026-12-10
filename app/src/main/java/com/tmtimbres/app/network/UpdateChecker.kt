package com.tmtimbres.app.network

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
    val versionName: String,
    val title: String,
    val notes: String,
    val apkUrl: String
)

fun currentVersionCode(context: Context): Int {
    return runCatching {
        val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        val rawCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkg.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            pkg.versionCode
        }
        rawCode.coerceAtLeast(1)
    }.getOrDefault(1)
}

suspend fun checkRemoteUpdate(
    jsonUrl: String = "https://raw.githubusercontent.com/Tiagoimpo/tm-timbres-/main/version.json"
): AppUpdateInfo? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = (URL(jsonUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@runCatching null
        }
        val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        val obj = JSONObject(raw)
        AppUpdateInfo(
            versionCode = obj.optInt("versionCode", 1),
            versionName = obj.optString("versionName", ""),
            title = obj.optString("title", "Nova atualização disponível"),
            notes = obj.optString("notes", ""),
            apkUrl = obj.optString("apkUrl", "https://github.com/Tiagoimpo/tm-timbres-/releases")
                .ifBlank { "https://github.com/Tiagoimpo/tm-timbres-/releases" }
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
