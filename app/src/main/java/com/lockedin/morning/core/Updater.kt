package com.lockedin.morning.core

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject

/**
 * Updates from GitHub releases: finds the newest build, downloads the APK and opens
 * Android's installer. It installs over the top (keeping your data) because every
 * GitHub build is signed with the same key.
 */
object Updater {
    /** The permanent id of Pingobytes/Lockedin. It stays the same when the account or the repo gets a new name. */
    private const val REPO_ID = "1434386390"

    data class Release(val build: Int, val url: String, val notes: String)

    fun currentBuild(ctx: Context): Int {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
        return code - 100
    }

    /** Blocking. */
    fun latest(): Release {
        val j = JSONObject(Http.get("https://api.github.com/repositories/$REPO_ID/releases/latest",
            mapOf("User-Agent" to "LockedIn-app", "Accept" to "application/vnd.github+json"), timeoutSec = 20))
        val build = j.optString("tag_name").removePrefix("build-").toIntOrNull() ?: 0
        val assets = j.optJSONArray("assets")
        var url = ""
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
        }
        if (url.isEmpty()) throw Exception("No APK in the latest release")
        return Release(build, url, j.optString("body"))
    }

    fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun download(ctx: Context, r: Release) {
        val app = ctx.applicationContext
        val dm = app.getSystemService(DownloadManager::class.java) ?: return
        app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()?.forEach { it.delete() }
        val id = dm.enqueue(DownloadManager.Request(Uri.parse(r.url))
            .setTitle("Locked In update")
            .setMimeType("application/vnd.android.package-archive")
            .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, "LockedIn-build-${r.build}.apk")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE))
        Toast.makeText(app, "Downloading update…", Toast.LENGTH_SHORT).show()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (i?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                try { app.unregisterReceiver(this) } catch (_: Exception) {}
                val uri = dm.getUriForDownloadedFile(id) ?: run { Toast.makeText(app, "Update download failed", Toast.LENGTH_LONG).show(); return }
                try {
                    app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Toast.makeText(app, "Couldn't open the installer: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        val f = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED) else app.registerReceiver(receiver, f)
    }
}
