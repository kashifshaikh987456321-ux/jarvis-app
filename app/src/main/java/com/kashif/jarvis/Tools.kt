package com.kashif.jarvis

import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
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
        .put(fn("get_weather", "Mausam batao. city khali chhodo to user ki current location ka.", mapOf("city" to "Sheher ka naam (optional)"), emptyList()))
        .put(fn("read_notifications", "Phone ke haal ke notifications / messages padho.", emptyMap(), emptyList()))
        .put(fn("get_datetime", "Abhi ki tareekh aur samay batao.", emptyMap(), emptyList()))
        .put(fn("remember", "Kashif ke baare mein koi pakki, kaam ki baat hamesha ke liye yaad rakho (naam, pasand, rishte, routine, plan). Jab wo kuch aisa bataye ya bole 'yaad rakhna' to bulao.", mapOf("fact" to "Ek chhota saaf vakya, jaise 'Kashif ko chai pasand hai'"), listOf("fact")))
        .put(fn("forget", "Koi yaad ki hui baat bhula do (jab user bhulane ko kahe).", mapOf("topic" to "Us baat ka keyword"), listOf("topic")))
        .put(fn("search_memory", "Pichli baat-cheet mein dhundo: user ne kal/pehle kya poocha ya bola tha. Date YYYY-MM-DD mein do (aaj ki tareekh system mein hai), ya keyword do, ya dono.", mapOf("date" to "YYYY-MM-DD (optional)", "query" to "keyword (optional)"), emptyList()))
        .put(fn("learn_skill", "Nayi skill seekho: ek naam dekar bar-bar aane wala kaam shortcut bana lo, jo maujooda tools se hota hai. Jab user kahe 'ye seekh lo' ya 'jab main X bolu to Y karna'.", mapOf("name" to "Skill ka chhota naam", "when" to "Kab/kaun se shabdon par use ho", "how" to "Kya kya karna hai, tools ke naam ke saath, Hinglish mein"), listOf("name", "when", "how")))
        .put(fn("look_camera", "Phone ke camera se photo lekar dekho ki kya dikh raha hai (user ko ya saamne ki cheez).", mapOf("which" to "front (user ki taraf) ya back (peeche ka camera)", "question" to "User ka sawal photo ke baare mein (optional)"), emptyList()))
        .put(fn("media_control", "Chal rahe music/video ko control karo (kisi bhi app mein): play, pause, next, previous.", mapOf("action" to "play, pause, next ya previous"), listOf("action")))
        .put(fn("play_music", "YouTube, YouTube Music ya Spotify par gaana/video dhundh kar kholo.", mapOf("app" to "youtube, youtube music ya spotify", "query" to "Gaane ya video ka naam / artist"), listOf("app", "query")))
        .put(fn("open_instagram", "Instagram kholo, chaho to kisi username ki profile.", mapOf("username" to "Username (optional)"), emptyList()))
        .put(fn("save_file", "Phone ki Documents/Jarvis folder mein text file save karo (notes, list, kuch bhi likha hua).", mapOf("filename" to "File ka naam, jaise notes.txt", "content" to "File mein kya likhna hai"), listOf("filename", "content")))
        .put(fn("export_my_data", "Jarvis ka saara data (yaad ki hui baatein, skills, haal ki baat-cheet) ek file mein save karo, Documents/Jarvis folder mein.", mapOf("filename" to "File ka naam (optional)"), emptyList()))
        .put(fn("forget_skill", "Seekhi hui skill hata do.", mapOf("name" to "Skill ka naam"), listOf("name")))

    fun run(name: String, a: JSONObject, s: JarvisService): String {
    return try {
        when (name) {
            "remember" -> Memory.addFact(a.optString("fact"))
            "forget" -> Memory.forgetFact(a.optString("topic"))
            "search_memory" -> Memory.search(a.optString("date"), a.optString("query"))
            "learn_skill" -> Memory.addSkill(a.optString("name"), a.optString("when"), a.optString("how"), false).also { Memory.takeUntoldDiary() }
            "forget_skill" -> Memory.deleteSkill(a.optString("name"))
            "media_control" -> mediaControl(a.optString("action"), s)
            "play_music" -> playMusic(a.optString("app"), a.optString("query"), s)
            "open_instagram" -> {
                val u = a.optString("username").trim().removePrefix("@")
                try { s.launch(Intent(Intent.ACTION_VIEW, Uri.parse(if (u.isEmpty()) "instagram://app" else "instagram://user?username=$u")).setPackage("com.instagram.android")); "Instagram khul gaya" }
                catch (e: Exception) { "Instagram app nahi mila" }
            }
            "save_file" -> saveFile(a.optString("filename"), a.optString("content"), s)
            "export_my_data" -> saveFile(a.optString("filename").ifBlank { "Jarvis_data_" + Memory.today() + ".txt" },
                "JARVIS DATA (" + Memory.today() + ")\n\nYAAD KI HUI BAATEIN\n" + Memory.dumpFacts() + "\n\nSKILLS\n" + Memory.dumpSkills() + "\n\nHAAL KI BAAT-CHEET\n" + Memory.dumpRecent(), s)
            "look_camera" -> {
                val key = s.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("key", "") ?: ""
                val jpg = Cam.snap(s, a.optString("which").lowercase().startsWith("f"))
                if (jpg == null || jpg.isEmpty()) "Camera se photo nahi mil payi (permission ya camera busy). User ko batao."
                else Gemini.vision(key, jpg, a.optString("question")).ifBlank { "Photo se kuch samajh nahi aaya." }
            }
            "get_datetime" -> SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale("en", "IN")).format(Date())
            "get_weather" -> weather(a.optString("city"), s)
            "read_notifications" -> JarvisNotifications.text()
            "open_app" -> openApp(a.optString("app"), s)
            "call_contact" -> {
                val c = resolve(a.optString("who"), s) ?: return "Is naam ka contact nahi mila, user se naam dobara bolne ko kaho"
                if (!s.confirm("${c.first} ko call lagaun?")) return "User ne mana kar diya"
                s.launch(Intent(Intent.ACTION_CALL, Uri.parse("tel:${c.second}")))
                "Call lag gayi"
            }
            "send_sms" -> {
                val c = resolve(a.optString("who"), s) ?: return "Is naam ka contact nahi mila, user se naam dobara bolne ko kaho"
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

    private fun http(u: String): JSONObject {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        return JSONObject(c.inputStream.bufferedReader().readText())
    }

    @Suppress("MissingPermission")
    private fun location(s: JarvisService): Pair<Double, Double>? {
        val lm = s.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in lm.getProviders(true)) {
            val l = try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } ?: continue
            val cur = best
            if (cur == null || l.time > cur.time) best = l
        }
        if (best == null && Build.VERSION.SDK_INT >= 30) {
            val latch = CountDownLatch(1)
            for (p in lm.getProviders(true)) {
                try {
                    lm.getCurrentLocation(p, null, s.mainExecutor) { l -> if (l != null) best = l; latch.countDown() }
                    latch.await(10, TimeUnit.SECONDS)
                    if (best != null) break
                } catch (e: Exception) {}
            }
        }
        return best?.let { Pair(it.latitude, it.longitude) }
    }

    private fun wmo(c: Int) = when (c) {
        0 -> "saaf aasmaan"; 1, 2 -> "halke baadal"; 3 -> "badal chhaye"; 45, 48 -> "kohra"
        in 51..57 -> "halki phuhaar"; in 61..67 -> "baarish"; in 71..77 -> "barfbaari"
        in 80..82 -> "tez baarish ke jhonke"; in 95..99 -> "bijli ke saath toofan"; else -> "mixed"
    }

    fun weather(city: String, s: JarvisService): String {
        var lat: Double; var lon: Double; var place = "aapki location"
        if (city.isNotBlank()) {
            val g = http("https://geocoding-api.open-meteo.com/v1/search?count=1&name=${Uri.encode(city)}")
                .optJSONArray("results")?.optJSONObject(0) ?: return "Wo sheher nahi mila"
            lat = g.getDouble("latitude"); lon = g.getDouble("longitude"); place = g.optString("name", city)
        } else {
            val l = location(s)
            if (l != null) {
                lat = l.first; lon = l.second
            } else {
                Logx.add("GPS location not found, trying IP")
                val ip = http("https://ipwho.is/")
                if (!ip.optBoolean("success", false)) return "Location nahi mili"
                lat = ip.getDouble("latitude"); lon = ip.getDouble("longitude")
                place = ip.optString("city", "aapka sheher")
            }
        }
        val w = http("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1")
        val c = w.getJSONObject("current"); val d = w.getJSONObject("daily")
        return "$place: abhi ${c.getDouble("temperature_2m")}°C (feels ${c.getDouble("apparent_temperature")}°C), " +
            "${wmo(c.getInt("weather_code"))}, humidity ${c.getInt("relative_humidity_2m")}%, hawa ${c.getDouble("wind_speed_10m")} km/h. " +
            "Aaj max ${d.getJSONArray("temperature_2m_max").getDouble(0)}°C, min ${d.getJSONArray("temperature_2m_min").getDouble(0)}°C, " +
            "baarish ka chance ${d.getJSONArray("precipitation_probability_max").getInt(0)}%"
    }

    private fun mediaControl(act: String, s: JarvisService): String {
        val code = when (act.lowercase().trim()) {
            "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            "pause", "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> return "Ye action samajh nahi aaya (play/pause/next/previous)"
        }
        val am = s.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
        return "Ho gaya: $act"
    }

    private fun playMusic(app: String, query: String, s: JarvisService): String {
        val a = app.lowercase(); val q = Uri.encode(query)
        try {
            if (a.contains("spot")) {
                val i = Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").setPackage("com.spotify.music")
                    .putExtra("android.intent.extra.focus", "vnd.android.cursor.item/*").putExtra("query", query)
                JarvisAccessibility.armPlay("com.spotify.music")
                s.launch(i)
                return "Spotify par '$query' chalane ki koshish ki. Agar na bajey to user ko batao ki Spotify mein login/Premium check kare"
            }
            val pkg = if (a.contains("music")) "com.google.android.apps.youtube.music" else "com.google.android.youtube"
            val url = if (a.contains("music")) "https://music.youtube.com/search?q=$q" else "https://www.youtube.com/results?search_query=$q"
            if (JarvisAccessibility.instance != null) JarvisAccessibility.armPlay(pkg)
            s.launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg))
            return if (JarvisAccessibility.instance != null) "'$query' search kholkar pehla result chalane ki koshish ki" else "'$query' ka search khol diya, par Accessibility off hai isliye khud play nahi hoga"
        } catch (e: Exception) {
            return "Wo app nahi mila ya khul nahi paya"
        }
    }

    private fun saveFile(name: String, content: String, s: JarvisService): String {
        val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "jarvis_note.txt" }
        var dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "Jarvis")
        try { dir.mkdirs(); java.io.File(dir, clean).writeText(content) ; return "File save ho gayi: Documents/Jarvis/$clean" }
        catch (e: Exception) {
            dir = java.io.File(s.getExternalFilesDir(null), "Jarvis"); dir.mkdirs()
            java.io.File(dir, clean).writeText(content)
            return "Documents mein permission nahi thi, app ke folder mein save ki: Android/data/com.kashif.jarvis/files/Jarvis/$clean"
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
        val c = resolve(who, s) ?: return "Is naam ka contact nahi mila, user se naam dobara bolne ko kaho"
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

    private var cache: List<Pair<String, String>> = emptyList()
    private var cacheAt = 0L

    fun contacts(s: JarvisService): List<Pair<String, String>> {
        if (System.currentTimeMillis() - cacheAt < 300000 && cache.isNotEmpty()) return cache
        val out = ArrayList<Pair<String, String>>()
        try {
            s.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { c -> while (c.moveToNext()) out.add(Pair(c.getString(0) ?: "", c.getString(1) ?: "")) }
        } catch (e: Exception) { Logx.add("Contacts error: ${e.javaClass.simpleName}") }
        cache = out.filter { it.first.isNotBlank() && it.second.isNotBlank() }
        cacheAt = System.currentTimeMillis()
        return cache
    }

    fun contactNames(s: JarvisService): String =
        contacts(s).map { it.first }.distinct().take(400).joinToString("; ")

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return d[b.length]
    }

    /** returns (display name, number with country code) */
    private fun resolve(who: String, s: JarvisService): Pair<String, String>? {
        val raw = who.trim()
        val onlyNum = raw.filter { it.isDigit() || it == '+' }
        if (onlyNum.count { it.isDigit() } >= 7 && raw.count { it.isLetter() } == 0) return Pair(raw, norm(onlyNum))
        val all = contacts(s)
        val q = raw.lowercase()
        all.firstOrNull { it.first.lowercase() == q }?.let { return Pair(it.first, norm(it.second)) }
        all.firstOrNull { it.first.lowercase().contains(q) }?.let { return Pair(it.first, norm(it.second)) }
        val best = all.minByOrNull { lev(q, it.first.lowercase()) }
        if (best != null && lev(q, best.first.lowercase()) <= maxOf(2, q.length / 3)) return Pair(best.first, norm(best.second))
        Logx.add("Contact not found: $raw")
        return null
    }

    private fun norm(n: String): String {
        val d = n.filter { it.isDigit() || it == '+' }
        return if (d.startsWith("+")) d else if (d.length == 10) "+91$d" else if (d.startsWith("91") && d.length == 12) "+$d" else d
    }
}
