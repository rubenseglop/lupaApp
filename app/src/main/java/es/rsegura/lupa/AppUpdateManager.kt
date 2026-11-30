package es.rsegura.lupa

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateManager {
    data class Update(val versionName: String, val apkUrl: String)

    fun checkForUpdate(context: Context, callback: (Update?) -> Unit) {
        Thread {
            var update: Update? = null
            try {
                val connection = (URL("https://api.github.com/repos/rubenseglop/lupaApp/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "LupaApp-Android")
                }
                try {
                    if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        if (!json.optBoolean("draft") && !json.optBoolean("prerelease")) {
                            val latest = json.optString("tag_name").removePrefix("v").removePrefix(".")
                            val current = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                            val apkUrl = json.optJSONArray("assets")?.let { assets ->
                                (0 until assets.length()).map { assets.getJSONObject(it) }
                                    .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                                    ?.optString("browser_download_url")
                            }.orEmpty()
                            if (apkUrl.isNotBlank() && isNewer(latest, current)) update = Update(latest, apkUrl)
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                // La comprobación no debe impedir abrir la lupa.
            }
            android.os.Handler(context.mainLooper).post { callback(update) }
        }.start()
    }

    fun download(context: Context, update: Update): Long {
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("Lupa ${update.versionName}")
            .setDescription("Descargando actualización")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "LupaApp-${update.versionName}.apk")
        return (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }

    private fun isNewer(remote: String, local: String): Boolean {
        fun parts(value: String) = value.trim().trimStart('v', '.')
            .split('.', '-', '+')
            .map { it.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(i) { 0 }
            val right = b.getOrElse(i) { 0 }
            if (left != right) return left > right
        }
        return false
    }
}
