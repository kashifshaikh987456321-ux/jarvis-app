package com.kashif.jarvis

import android.content.Context
import java.io.File

/** Remembers why the app crashed, and shows it in the log next time (so a crash is never silent). */
object CrashLog {
    private var done = false
    fun install(ctx: Context) {
        val f = File(ctx.applicationContext.filesDir, "crash.txt")
        if (f.exists()) {
            try {
                val raw = f.readText()
                val p = ctx.applicationContext.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
                if (p.getString("crash_seen", "") != raw) {
                    p.edit().putString("crash_seen", raw).apply()
                    val t = raw.lines().filter { it.isNotBlank() }.take(4).joinToString(" | ")
                    Logx.add("Error: app crashed last time: $t")
                }
            } catch (e: Exception) {}
        }
        if (done) return
        done = true
        exitReason(ctx)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            try {
                val st = e.stackTrace.firstOrNull { it.className.startsWith("com.kashif") } ?: e.stackTrace.firstOrNull()
                f.writeText("${e.javaClass.simpleName}: ${e.message}\nat ${st?.fileName}:${st?.lineNumber} (${th.name})")
            } catch (x: Exception) {}
            old?.uncaughtException(th, e)
        }
    }

    /** Android remembers why our process last died (crash, low memory, killed by the system ...). Show it in the log. */
    private fun exitReason(ctx: Context) {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val p = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
            val seen = p.getLong("exit_seen", 0L)
            val list = am.getHistoricalProcessExitReasons(null, 0, 3).filter { it.timestamp > seen }
            if (list.isEmpty()) return
            p.edit().putLong("exit_seen", list.maxOf { it.timestamp }).apply()
            val names = mapOf(1 to "EXIT_SELF", 2 to "SIGNALED", 3 to "LOW_MEMORY", 4 to "CRASH", 5 to "CRASH_NATIVE", 6 to "ANR",
                7 to "INIT_FAILURE", 8 to "PERMISSION_CHANGE", 9 to "EXCESSIVE_RESOURCE_USAGE", 10 to "USER_REQUESTED", 11 to "USER_STOPPED",
                12 to "DEPENDENCY_DIED", 13 to "OTHER", 14 to "FREEZER", 15 to "PACKAGE_STATE_CHANGE", 16 to "PACKAGE_UPDATED")
            val tf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
            for (r in list.reversed()) {
                if (r.reason in listOf(1, 10, 11, 16, 15)) continue   // normal: self exit, you stopped it, app updated
                val oem = (r.description ?: "").contains("o-kill") || (r.description ?: "").contains("kill(")
                if (oem) { Logx.add("Error: closed by the phone's own battery manager at ${tf.format(java.util.Date(r.timestamp))}. Fix: Settings > Battery > Jarvis > No restrictions, and lock Jarvis in recent apps."); continue }
                Logx.add("Error: app was closed at ${tf.format(java.util.Date(r.timestamp))}: ${names[r.reason] ?: r.reason} ${r.description ?: ""}".trim())
            }
        } catch (e: Exception) {}
    }
}
