package com.kashif.jarvis

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import org.json.JSONObject
import java.io.File

/**
 * Jarvis ka khud update: GitHub par nayi release dekhna, aur boss ki haan par APK download karke installer kholna.
 * Install hamesha Android ke installer se hota hai (ek tap boss ka), chupke se nahi.
 */
object Updater {
    private const val REPO = "kashifshaikh987456321-ux/jarvis-app"
    private const val PREFS = "jarvis"
    private const val APK_NAME = "jarvis-update.apk"

    /** GitHub se latest release lo. Network chahiye, isliye background thread ya session thread par bulao. */
    fun check(ctx: Context): String {
        val c = java.net.URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "JarvisApp")
            val code = c.responseCode
            if (code == 404) return "GitHub par release nahi mili boss, shayad repo private hai."
            if (code != 200) return "GitHub ne jawab nahi diya (code $code), baad mein try karein."
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val pub = parseTime(o.optString("published_at"))
            var url = ""
            var name = ""
            val assets = o.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val n = a.optString("name")
                    if (n.startsWith("jarvis-build-") && n.endsWith(".apk")) {
                        url = a.optString("browser_download_url")
                        name = n
                        break
                    }
                }
            }
            if (url.isBlank()) return "GitHub release mein APK nahi mila boss."
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("upd_url", url).putString("upd_name", name).putLong("upd_pub", pub).apply()
            return if (isNewer(ctx)) "Boss, GitHub par naya build ($name) mila hai. Install karun? Haan bolein."
            else "Boss, app pehle se latest hai."
        } finally {
            c.disconnect()
        }
    }

    /** Kya GitHub ka latest build installed app se naya hai? Installed app ka install time se compare. */
    fun isNewer(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pub = p.getLong("upd_pub", 0L)
        if (pub <= 0L || (p.getString("upd_url", "") ?: "").isBlank()) return false
        val installed = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        } catch (e: Exception) { return false }
        return pub > installed + 60_000L
    }

    /**
     * Download karke installer kholta hai. Session thread par chalta hai (download ke dauran [say] se bolta rehta hai).
     * Return hone wala text aakhir mein bola jaata hai.
     */
    fun install(ctx: Context, say: (String) -> Unit): String {
        if (!isNewer(ctx)) return "Boss, abhi koi naya build nahi hai."
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { ctx.startActivity(i) } catch (e: Exception) {}
            return "Pehle ek baar 'Is source se allow' ON karein boss, settings khol di hain. Phir bolein 'update install karo'."
        }
        val url = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("upd_url", "") ?: ""
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        File(dir, APK_NAME).delete()
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Jarvis update")
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, APK_NAME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        val id = dm.enqueue(req)
        Logx.add("Update: download shuru ($APK_NAME)")
        say("Download shuru ho gaya boss, ek minute.")
        val end = System.currentTimeMillis() + 300_000L
        while (System.currentTimeMillis() < end) {
            dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
                if (c.moveToFirst()) {
                    val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (st == DownloadManager.STATUS_SUCCESSFUL) {
                        val uri = dm.getUriForDownloadedFile(id)
                            ?: return "Download to ho gaya, par file nahi khul paayi. Downloads mein $APK_NAME se install karein."
                        val i = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        return try {
                            ctx.startActivity(i)
                            Logx.add("Update: installer khula")
                            "Installer khul gaya boss. Install dabayein."
                        } catch (e: Exception) {
                            "Installer nahi khul paaya, Downloads mein $APK_NAME se install karein."
                        }
                    }
                    if (st == DownloadManager.STATUS_FAILED) {
                        Logx.add("Error: update download fail")
                        return "Download fail ho gaya boss, net check karke dobara bolein."
                    }
                }
            }
            Thread.sleep(1000)
        }
        return "Download bahut der laga boss, baad mein try karein."
    }

    private fun parseTime(s: String): Long = try {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .parse(s)?.time ?: 0L
    } catch (e: Exception) { 0L }
}
