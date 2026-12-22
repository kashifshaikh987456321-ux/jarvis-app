package com.kashif.jarvis

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Phone ki files par kaam. Sab state Documents/Jarvis/state.json mein rehti hai, taaki
 * uninstall ya reinstall ke baad bhi yaad rahe (All files access chahiye).
 * Delete ya overwrite seedha nahi hota: purani file pehle Documents/Jarvis/Trash mein jaati hai,
 * aur 60 din baad apne aap khatam hoti hai.
 */
object JFiles {
    const val APP_VER = "v134"
    private const val DAY = 86400000L
    private const val TRASH_DAYS = 60
    private const val WARN_FROM_DAY = 57
    private const val ASK_TIMEOUT = 120000L
    private const val NO_PERM = "Files ke kaam ke liye Settings mein Jarvis ko All files access do."
    private const val TRASH_REL = "Documents/Jarvis/Trash"
    private const val STATE_REL = "Documents/Jarvis/state.json"

    private class Ask(val desc: String, val at: Long, val act: () -> String)
    @Volatile private var pending: Ask? = null

    fun allowed(): Boolean = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

    /** Kya abhi koi "haan / nahi" ka sawal khula hai (tab Jarvis ka naam zaroori nahi) */
    fun waiting(): Boolean {
        val a = pending ?: return false
        return System.currentTimeMillis() - a.at < ASK_TIMEOUT
    }

    private fun root(): File = Environment.getExternalStorageDirectory()
    private fun base(): File = File(root(), "Documents/Jarvis")
    private fun trashDir(): File = File(base(), "Trash")
    private fun stateFile(): File = File(base(), "state.json")

    private fun rel(f: File): String = f.absolutePath.removePrefix(root().absolutePath).trimStart('/')
    private fun top(f: File): String = rel(f).substringBefore('/')

    /** Rasta root se (jaise Documents/Jarvis/notes.txt). Bina folder ke naam par seedha Documents mein. */
    private fun resolve(p: String): File? {
        var r = p.trim().replace('\\', '/').trimStart('/')
        if (r.isBlank() || r.split('/').any { it == ".." }) return null
        if (r == "Android" || r.startsWith("Android/")) return null
        if (r == STATE_REL || r == TRASH_REL || r.startsWith("$TRASH_REL/")) return null
        // "Jarvis" naam ka folder Jarvis ke apne folder se takra jayega, isliye us naam ke saath (2) lagta hai
        if (!r.contains('/')) r = if (r.equals("Jarvis", ignoreCase = true)) "Documents/Jarvis (2)" else "Documents/$r"
        return File(root(), r)
    }

    /** Documents ya Download se bahar le jana: ye khatarnaak hai, isliye poochha jayega. */
    private fun outside(src: File, dst: File): Boolean {
        val s = top(src)
        return (s == "Documents" || s == "Download") && top(dst) != s
    }

    private fun readState(): JSONObject {
        val f = stateFile()
        if (!f.exists()) return JSONObject()
        return try { JSONObject(f.readText()) } catch (e: Exception) {
            // kharab file ko mitao nahi, alag naam se rakh do
            f.renameTo(File(base(), "state_broken_${System.currentTimeMillis()}.json"))
            Logx.add("State file kharab thi, alag rakh di")
            JSONObject()
        }
    }

    private fun writeState(o: JSONObject) {
        try {
            base().mkdirs()
            val tmp = File(base(), "state.tmp")
            tmp.writeText(o.toString())
            val f = stateFile()
            if (!tmp.renameTo(f)) { f.writeText(o.toString()); tmp.delete() }
        } catch (e: Exception) { Logx.add("State save fail: ${e.javaClass.simpleName}") }
    }

    @Synchronized
    private fun logOp(op: String, path: String) {
        val st = readState()
        val h = st.optJSONArray("history") ?: JSONArray()
        h.put(JSONObject().put("op", op).put("path", path).put("status", "done")
            .put("at", System.currentTimeMillis()).put("ver", APP_VER))
        st.put("history", h)
        writeState(st)
    }

    /** Purani file ko Trash mein daalo, aur index mein likh do. */
    @Synchronized
    private fun trashPut(f: File): String {
        trashDir().mkdirs()
        val name = "${System.currentTimeMillis()}_${f.name}"
        val target = File(trashDir(), name)
        val from = rel(f)
        if (!f.renameTo(target)) { f.copyRecursively(target, overwrite = true); f.deleteRecursively() }
        val st = readState()
        val t = st.optJSONArray("trash") ?: JSONArray()
        t.put(JSONObject().put("name", name).put("from", from).put("at", System.currentTimeMillis()).put("warned", false))
        st.put("trash", t)
        writeState(st)
        return name
    }

    /** Khatarnaak kaam: pehle poochho. "haan" par chalega, "nahi" par ruk jayega. */
    private fun askFirst(desc: String, act: () -> String): String {
        pending = Ask(desc, System.currentTimeMillis(), act)
        return "Pakka $desc? Haan ya nahi bolo."
    }

    /** User ka jawab dekho. Null = ye jawab is kaam ka nahi hai, ya koi sawaal pending nahi. */
    fun answer(said: String): String? {
        val p = pending ?: return null
        if (System.currentTimeMillis() - p.at > ASK_TIMEOUT) { pending = null; return null }
        val s = said.lowercase()
        val yes = Regex("\\b(haan|haa|ha|yes|kar do|theek hai|ok|bilkul)\\b").containsMatchIn(s) ||
            listOf("हाँ", "हां", "कर दो").any { s.contains(it) }
        val no = Regex("\\b(nahi|nahin|mat|rehne do|cancel)\\b").containsMatchIn(s) ||
            listOf("नहीं", "मत", "रहने दो").any { s.contains(it) }
        if (!yes && !no) return null
        if (yes && no) return "Saaf bolo boss, haan ya nahi."
        pending = null
        if (no) { Logx.add("File kaam cancel"); return "Theek hai boss, kuch nahi kiya." }
        return try { p.act() } catch (e: Exception) {
            Logx.add("File fail: ${e.javaClass.simpleName}")
            "File kaam mein dikkat aayi, kuch nahi badla."
        }
    }

    fun makeFolder(path: String): String {
        if (!allowed()) return NO_PERM
        val f = resolve(path) ?: return "Ye rasta allowed nahi hai."
        if (f.exists()) return "Ye folder pehle se hai: ${rel(f)}"
        if (!f.mkdirs()) return "Folder nahi ban paaya: ${rel(f)}"
        logOp("make_folder", rel(f))
        Logx.add("Folder bana: ${rel(f)}")
        return "Folder ban gaya: ${rel(f)}"
    }

    fun write(path: String, content: String): String {
        if (!allowed()) return NO_PERM
        val f = resolve(path) ?: return "Ye rasta allowed nahi hai."
        if (f.isDirectory) return "Ye folder hai, file ka naam do."
        if (f.exists()) return askFirst("${rel(f)} ki purani file Trash mein jayegi aur ye nayi likhi jayegi") { doWrite(f, content) }
        return doWrite(f, content)
    }

    private fun doWrite(f: File, content: String): String {
        if (f.exists()) trashPut(f)
        f.parentFile?.mkdirs()
        f.writeText(content)
        logOp("write", rel(f))
        Logx.add("File save: ${rel(f)}")
        return "File save ho gayi: ${rel(f)}"
    }

    /** Same jagah par, ya folder ko khud ke andar daalna: ye nahi karenge. */
    private fun clash(src: File, dst: File): String? {
        val a = src.absolutePath.trimEnd('/')
        val b = dst.absolutePath.trimEnd('/')
        return when {
            a == b -> "Dono rasta same hain, kuch nahi badla."
            b.startsWith("$a/") -> "Folder ko khud ke andar nahi daal sakte."
            else -> null
        }
    }

    fun copy(from: String, to: String): String {
        if (!allowed()) return NO_PERM
        val src = resolve(from) ?: return "Pehla rasta allowed nahi hai."
        val dst = resolve(to) ?: return "Doosra rasta allowed nahi hai."
        if (!src.exists()) return "Ye file mili nahi: ${rel(src)}"
        clash(src, dst)?.let { return it }
        if (dst.exists()) return askFirst("${rel(dst)} ki purani file Trash mein jayegi") { doCopy(src, dst) }
        return doCopy(src, dst)
    }

    private fun doCopy(src: File, dst: File): String {
        if (dst.exists()) trashPut(dst)
        dst.parentFile?.mkdirs()
        src.copyRecursively(dst, overwrite = true)
        logOp("copy", rel(dst))
        Logx.add("Copy: ${rel(src)} -> ${rel(dst)}")
        return "Copy ho gaya: ${rel(dst)}"
    }

    /** Move bhi hai aur naam badalna bhi (from aur to mein naya naam do). */
    fun move(from: String, to: String): String {
        if (!allowed()) return NO_PERM
        val src = resolve(from) ?: return "Pehla rasta allowed nahi hai."
        val dst = resolve(to) ?: return "Doosra rasta allowed nahi hai."
        if (!src.exists()) return "Ye file mili nahi: ${rel(src)}"
        clash(src, dst)?.let { return it }
        val reasons = mutableListOf<String>()
        if (dst.exists()) reasons.add("${rel(dst)} ki purani file Trash mein jayegi")
        if (outside(src, dst)) reasons.add("${rel(src)} ko ${top(src)} folder se bahar le jaana hai")
        if (reasons.isNotEmpty()) return askFirst(reasons.joinToString(" aur ")) { doMove(src, dst) }
        return doMove(src, dst)
    }

    private fun doMove(src: File, dst: File): String {
        if (dst.exists()) trashPut(dst)
        dst.parentFile?.mkdirs()
        if (!src.renameTo(dst)) { src.copyRecursively(dst, overwrite = true); src.deleteRecursively() }
        logOp("move", rel(dst))
        Logx.add("Move: ${rel(src)} -> ${rel(dst)}")
        return "Move ho gaya: ${rel(dst)}"
    }

    fun delete(path: String): String {
        if (!allowed()) return NO_PERM
        val f = resolve(path) ?: return "Ye rasta allowed nahi hai."
        if (!f.exists()) return "Ye file mili nahi: ${rel(f)}"
        return askFirst("${rel(f)} ko Trash mein daalna hai (60 din tak wahan se wapas le sakte ho)") { doDelete(f) }
    }

    private fun doDelete(f: File): String {
        val from = rel(f)
        trashPut(f)
        logOp("delete", from)
        Logx.add("Trash mein: $from")
        return "Trash mein daal diya. Documents/Jarvis/Trash mein hai, 60 din tak wahan se wapas le sakte ho."
    }

    fun list(path: String): String {
        if (!allowed()) return NO_PERM
        val f = if (path.isBlank()) base() else (resolve(path) ?: return "Ye rasta allowed nahi hai.")
        if (!f.isDirectory) return "Ye folder nahi mila: ${rel(f)}"
        val names = (f.listFiles() ?: emptyArray()).map { if (it.isDirectory) it.name + "/" else it.name }.sorted()
        if (names.isEmpty()) return "${rel(f)} khaali hai."
        return "${rel(f)} mein ${names.size} cheezein: " + names.take(20).joinToString(", ") +
            if (names.size > 20) " aur bhi hain" else ""
    }

    fun emptyTrash(): String {
        if (!allowed()) return NO_PERM
        val n = (readState().optJSONArray("trash") ?: JSONArray()).length()
        if (n == 0) return "Trash khaali hai."
        return askFirst("Trash ki $n cheezein hamesha ke liye delete karni hain") { doEmpty() }
    }

    @Synchronized
    private fun doEmpty(): String {
        val st = readState()
        val t = st.optJSONArray("trash") ?: JSONArray()
        var n = 0
        for (i in 0 until t.length()) {
            val f = File(trashDir(), t.getJSONObject(i).optString("name"))
            if (f.exists() && f.deleteRecursively()) n++
        }
        st.put("trash", JSONArray())
        writeState(st)
        logOp("empty_trash", TRASH_REL)
        Logx.add("Trash khali: $n cheezein")
        return "Trash khali kar diya, $n cheezein delete ho gayi."
    }

    /** App start par: 60 din purani Trash cheezein hatao, 3 din pehle ek baar notification do. Bolta kuch nahi. */
    @Synchronized
    fun sweep(ctx: Context) {
        if (!allowed()) return
        try {
            val st = readState()
            val t = st.optJSONArray("trash") ?: return
            val now = System.currentTimeMillis()
            val keep = JSONArray()
            var gone = 0
            var warn = 0
            for (i in 0 until t.length()) {
                val o = t.getJSONObject(i)
                val age = now - o.optLong("at", now)
                val f = File(trashDir(), o.optString("name"))
                if (age >= TRASH_DAYS * DAY && (!f.exists() || f.deleteRecursively())) { gone++; continue }
                if (age >= WARN_FROM_DAY * DAY && !o.optBoolean("warned", false)) { warn++; o.put("warned", true) }
                keep.put(o)
            }
            if (gone > 0 || warn > 0) {
                st.put("trash", keep)
                writeState(st)
            }
            if (gone > 0) Logx.add("Trash: 60 din purani $gone cheezein delete hui")
            if (warn > 0) showNote(ctx, "Jarvis Trash: $warn cheez 3 din mein apne aap delete ho jayegi. Wapas chahiye to Documents/Jarvis/Trash se nikal lo.")
        } catch (e: Exception) { Logx.add("Trash check fail: ${e.javaClass.simpleName}") }
    }

    private fun showNote(ctx: Context, text: String) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val n = Notification.Builder(ctx, "jarvis")
                .setContentTitle("Jarvis")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true)
                .build()
            nm.notify(77, n)
        } catch (e: Exception) { Logx.add("Notification fail: ${e.javaClass.simpleName}") }
    }

    private fun batteryOk(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (e: Exception) { true }

    private fun notifOk(ctx: Context): Boolean = try {
        ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    } catch (e: Exception) { true }

    /**
     * Update ke baad pehli baar: pichla record check karo.
     * Sab theek ho to "sab revise ho gaya" bolo, gadbad ho to sirf wahi batao. Null = kuch nahi bolna.
     */
    @Synchronized
    /** Abhi ki jaanch: kya gadbad hai (kuch badalta nahi) */
    fun checkText(ctx: Context): String {
        val files = if (allowed()) problems(ctx) else listOf("files ki permission do")
        return msgFor(files + Health.problems(ctx))
    }

    private fun msgFor(bad: List<String>): String =
        if (bad.isEmpty()) "boss, system mein sab thik hai." else "boss, system mein ye gadbad hai: " + bad.take(3).joinToString(", ") + "."

    private fun problems(ctx: Context): List<String> {
        val st = readState()
        val bad = mutableListOf<String>()
        val h = st.optJSONArray("history") ?: JSONArray()
        for (i in 0 until h.length()) {
            val o = h.getJSONObject(i)
            val op = o.optString("op")
            if (o.optString("status") != "done" || op == "delete" || op == "empty_trash") continue
            val p = o.optString("path")
            if (!File(root(), p).exists()) bad.add("$p nahi mili")
        }
        val t = st.optJSONArray("trash") ?: JSONArray()
        for (i in 0 until t.length()) {
            val o = t.getJSONObject(i)
            if (!File(trashDir(), o.optString("name")).exists()) bad.add("Trash se ${o.optString("from")} nahi mili")
        }
        if (!batteryOk(ctx)) bad.add("battery setting mein Jarvis ko allow karo")
        if (!notifOk(ctx)) bad.add("notification on karo")
        return bad
    }

    fun revision(ctx: Context): String? {
        if (!allowed()) return null
        val st = readState()
        val last = st.optString("ver", "")
        if (last == APP_VER) return null
        st.put("ver", APP_VER)
        writeState(st)
        if (last.isEmpty()) return null   // pehli baar: sirf yaad rakho
        val bad = problems(ctx)
        Logx.add("Revise: ${bad.size} gadbad")
        return msgFor(bad)
    }
}
