package com.kashif.jarvis

import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telephony.SmsManager
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Tools {
    private fun fn(name: String, desc: String, props: Map<String, String>, req: List<String>): JSONObject {
        val p = JSONObject()
        for ((k, v) in props) {
            val type = if (k == "hour" || k == "minute") "INTEGER" else "STRING"
            p.put(k, JSONObject().put("type", type).put("description", v))
        }
        val o = JSONObject().put("name", name).put("description", desc)
        if (props.isNotEmpty()) {
            o.put("parameters", JSONObject().put("type", "OBJECT").put("properties", p).put("required", JSONArray(req)))
        }
        return o
    }

    fun declarations(): JSONArray = JSONArray()
        .put(fn("open_app", "Phone mein koi app kholo.", mapOf("app" to "App ka naam, jaise YouTube, WhatsApp"), listOf("app")))
        .put(fn("call_contact", "Kisi contact ya number ko call karo.", mapOf("who" to "Contact ka naam ya phone number"), listOf("who")))
        .put(fn("send_sms", "SMS bhejo.", mapOf("who" to "Contact ka naam ya number", "message" to "Message ka text"), listOf("who", "message")))
        .put(fn("send_whatsapp", "WhatsApp message bhejo (khud Send dabata hai).", mapOf("who" to "Contact ka naam ya number", "message" to "Message ka text"), listOf("who", "message")))
        .put(fn("set_alarm", "Alarm lagao.", mapOf("hour" to "24 ghante ka hour", "minute" to "minute", "label" to "alarm ka naam"), listOf("hour", "minute")))
        .put(fn("get_datetime", "Abhi ki tareekh aur samay batao.", emptyMap(), emptyList()))

    fun run(name: String, a: JSONObject, s: JarvisService): String {
    return try {
        when (name) {
            "get_datetime" -> SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale("en", "IN")).format(Date())
            "open_app" -> openApp(a.optString("app"), s)
            "call_contact" -> {
                val c = resolve(a.optString("who"), s) ?: return "Contact nahi mila"
                if (!s.confirm("${c.first} ko call lagaun?")) return "User ne mana kar diya"
                s.launch(Intent(Intent.ACTION_CALL, Uri.parse("tel:${c.second}")))
                "Call lag gayi"
            }
            "send_sms" -> {
                val c = resolve(a.optString("who"), s) ?: return "Contact nahi mila"
                val msg = a.optString("message")
                if (!s.confirm("${c.first} ko SMS bhejun: $msg ?")) return "User ne mana kar diya"
                val sm = SmsManager.getDefault()
                sm.sendMultipartTextMessage(c.second, null, sm.divideMessage(msg), null, null)
                "SMS bhej diya (delivery guarantee nahi)"
            }
            "send_whatsapp" -> whatsapp(a.optString("who"), a.optString("message"), s)
            "set_alarm" -> {
                val i = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, a.optInt("hour"))
                    .putExtra(AlarmClock.EXTRA_MINUTES, a.optInt("minute"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Jarvis"))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                s.launch(i)
                "Alarm laga diya"
            }
            else -> "Ye tool nahi hai"
        }
    } catch (e: Exception) {
        Logx.add("Tool $name fail: ${e.javaClass.simpleName} ${e.message}")
        "Fail hua: ${e.javaClass.simpleName}"
    }
    }

    private fun openApp(app: String, s: JarvisService): String {
        val pm = s.packageManager
        val q = app.trim().lowercase()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(intent, 0)
        val hit = list.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
            ?: list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: return "App nahi mila"
        val launch = pm.getLaunchIntentForPackage(hit.activityInfo.packageName) ?: return "App khul nahi sakta"
        s.launch(launch)
        return "${hit.loadLabel(pm)} khol diya"
    }

    private fun whatsapp(who: String, msg: String, s: JarvisService): String {
        val c = resolve(who, s) ?: return "Contact nahi mila"
        if (JarvisAccessibility.instance == null) return "Accessibility service on nahi hai, auto-send nahi ho sakta"
        if (!s.confirm("${c.first} ko WhatsApp pe bhejun: $msg ?")) return "User ne mana kar diya"
        val digits = c.second.filter { it.isDigit() }
        val latch = JarvisAccessibility.arm()
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=${Uri.encode(msg)}"))
        i.setPackage("com.whatsapp")
        s.launch(i)
        latch.await(15, TimeUnit.SECONDS)
        return if (JarvisAccessibility.clicked) "WhatsApp message bhej diya" else "Chat khul gayi par Send button nahi mila"
    }

    /** returns (display name, number with country code) */
    private fun resolve(who: String, s: JarvisService): Pair<String, String>? {
        val raw = who.trim()
        val onlyNum = raw.filter { it.isDigit() || it == '+' }
        if (onlyNum.count { it.isDigit() } >= 7 && raw.count { it.isLetter() } == 0) return Pair(raw, norm(onlyNum))
        val cur = s.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$raw%"), null
        ) ?: return null
        cur.use { if (it.moveToFirst()) return Pair(it.getString(0), norm(it.getString(1))) }
        return null
    }

    private fun norm(n: String): String {
        val d = n.filter { it.isDigit() || it == '+' }
        return if (d.startsWith("+")) d else if (d.length == 10) "+91$d" else if (d.startsWith("91") && d.length == 12) "+$d" else d
    }
}
