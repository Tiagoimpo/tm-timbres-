package com.tmtimbres.app.network

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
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
            pkg.longVersionCode.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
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
        try {
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = JSONObject(raw)
            val fallbackUrl = "https://github.com/Tiagoimpo/tm-timbres-/releases"
            val candidateUrl = obj.optString("apkUrl", fallbackUrl).trim()
            val safeApkUrl = if (
                candidateUrl.startsWith("https://", ignoreCase = true) ||
                candidateUrl.startsWith("http://", ignoreCase = true)
            ) {
                candidateUrl
            } else {
                fallbackUrl
            }

            AppUpdateInfo(
                versionCode = obj.optInt("versionCode", 1),
                versionName = obj.optString("versionName", ""),
                title = obj.optString("title", "Nova atualização disponível"),
                notes = obj.optString("notes", ""),
                apkUrl = safeApkUrl
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
