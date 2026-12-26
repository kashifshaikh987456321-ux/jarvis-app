package com.kashif.jarvis

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Yaad dilane wali baatein. Har reminder phone ke alarm se lagta hai, samay par notification aati hai,
 * aur Jarvis chal raha ho to wahi bolta hai. Reminders app ki memory (SharedPreferences) mein save rehte hain.
 */
object Reminders {
    private const val PREFS = "jarvis"
    private const val KEY = "reminders"
    private const val CHANNEL = "jarvis_reminders"
    private val FORMATS = listOf("yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun all(ctx: Context): JSONArray =
        try { JSONArray(prefs(ctx).getString(KEY, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }

    private fun save(ctx: Context, arr: JSONArray) {
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    private fun parse(s: String): Long {
        for (f in FORMATS) {
            try {
                val d = SimpleDateFormat(f, Locale.US).parse(s.trim())
                if (d != null) return d.time
            } catch (e: Exception) {}
        }
        return 0L
    }

    private fun pending(ctx: Context, id: Int, text: String): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id).putExtra("text", text)
        return PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Naya reminder save karke alarm lagao. Jo string return ho wahi model ko jaata hai. */
    fun add(ctx: Context, text: String, whenText: String): String {
        val t = text.trim()
        if (t.isBlank()) return "Reminder mein kya yaad dilana hai, wo nahi mila."
        val at = parse(whenText)
        if (at <= 0L) return "Samay samajh nahi aaya. Tareekh aur time boss se poochho, phir YYYY-MM-DDTHH:mm mein bharo."
        if (at < System.currentTimeMillis()) return "Ye samay beet chuka hai. Aage ka samay boss se poochho."
        val id = (System.nanoTime() and 0x7fffffffL).toInt()
        val arr = all(ctx)
        arr.put(JSONObject().put("id", id).put("text", t).put("at", at))
        save(ctx, arr)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, id, t))
        Logx.add("Reminder set: $t")
        val shown = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(at))
        return "Save ho gaya. Reminder: $t, samay $shown. Ab boss ko bata sakte ho ki samay par yaad dilaya jayega."
    }

    /** Keyword wale reminders hatao, aur unke alarm bhi band karo */
    fun cancel(ctx: Context, keyword: String): String {
        val k = keyword.trim()
        val arr = all(ctx)
        val keep = JSONArray()
        var n = 0
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (x in 0 until arr.length()) {
            val o = arr.getJSONObject(x)
            if (k.isNotBlank() && o.optString("text").contains(k, ignoreCase = true)) {
                n++
                val i = Intent(ctx, ReminderReceiver::class.java)
                val pi = PendingIntent.getBroadcast(ctx, o.optInt("id"), i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                if (pi != null) { am.cancel(pi); pi.cancel() }
            } else {
                keep.put(o)
            }
        }
        save(ctx, keep)
        return if (n == 0) "Is naam ka koi reminder nahi mila." else "$n reminder hata diye."
    }

    /** Saare reminders ek line mein */
    fun listText(ctx: Context): String {
        val arr = all(ctx)
        if (arr.length() == 0) return "Koi reminder set nahi hai."
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val out = ArrayList<String>()
        for (x in 0 until arr.length()) {
            val o = arr.getJSONObject(x)
            out.add(o.optString("text") + " (" + f.format(Date(o.optLong("at"))) + ")")
        }
        return out.joinToString("; ")
    }

    /** Samay aane par: list se hatao, notification dikhao, aur agar Jarvis chal raha ho to bolo */
    fun fire(ctx: Context, id: Int, text: String) {
        val arr = all(ctx)
        val keep = JSONArray()
        for (x in 0 until arr.length()) {
            val o = arr.getJSONObject(x)
            if (o.optInt("id") != id) keep.put(o)
        }
        save(ctx, keep)
        Logx.add("Reminder: $text")
        notify(ctx, id, text)
        JarvisService.inst?.reminderSpeak(text)
    }

    private fun notify(ctx: Context, id: Int, text: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val b: Notification.Builder
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminder", NotificationManager.IMPORTANCE_HIGH))
                b = Notification.Builder(ctx, CHANNEL)
            } else {
                b = Notification.Builder(ctx)
            }
            val n = b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Jarvis reminder")
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            nm.notify(id, n)
        } catch (e: Exception) {}
    }
}

/** Alarm ka signal aane par reminder chalao */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent?) {
        val text = i?.getStringExtra("text") ?: return
        Reminders.fire(ctx.applicationContext, i?.getIntExtra("id", 0) ?: 0, text)
    }
}
