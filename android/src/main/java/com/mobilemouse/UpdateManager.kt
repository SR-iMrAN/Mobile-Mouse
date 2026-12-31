package com.mobilemouse

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

internal data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

internal class UpdateManager(private val context: Context) {
    companion object {
        const val UPDATE_URL =
            "https://sr-imran.github.io/Mobile-Mouse/update.json"
    }

    suspend fun check(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val json = URL(UPDATE_URL).openConnection().run {
            connectTimeout = 10000
            readTimeout = 10000
            getInputStream().bufferedReader().use { it.readText() }
        }
        val root = JSONObject(json)
        val remoteCode = root.getInt("androidVersionCode")
        val localCode = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        if (remoteCode <= localCode) return@withContext null
        ReleaseInfo(
            remoteCode,
            root.getString("androidVersionName"),
            root.getString("apkUrl"),
            root.optString("notes")
        )
    }

    fun download(release: ReleaseInfo) {
        val request = DownloadManager.Request(Uri.parse(release.apkUrl))
            .setTitle("Mobile Mouse ${release.versionName}")
            .setDescription("Downloading update")
            .setMimeType("application/vnd.android.package-archive")
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MobileMouse-${release.versionName}.apk")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        context.getSystemService(DownloadManager::class.java).enqueue(request)
    }
}
