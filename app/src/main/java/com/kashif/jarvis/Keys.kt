package com.kashif.jarvis

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

/**
 * Gemini keys ka pool. Settings mein 5 boxes: "key" (pehli), key2, key3, key4, key5.
 * Limit (429) aane par wo key thodi der ke liye chhod di jaati hai aur agli key try hoti hai.
 * Google ki limit PROJECT par lagti hai, isliye har key alag project se honi chahiye.
 */
object Keys {
    private const val PREFS = "jarvis"
    val SLOTS = listOf("key", "key2", "key3", "key4", "key5")
    @Volatile private var app: Context? = null
    private val cooled = HashMap<String, Long>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        normalize(ctx)
    }

    /** "key" hamesha pehli non-blank key rakhte hain, taaki purana code bhi kaam kare. */
    fun normalize(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val first = SLOTS.map { (p.getString(it, "") ?: "").trim() }.firstOrNull { it.isNotBlank() } ?: ""
        p.edit().putString("key", first).apply()
    }

    /** Saari saved Gemini keys (blank hata ke). */
    fun all(): List<String> {
        val ctx = app ?: return emptyList()
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return SLOTS.map { (p.getString(it, "") ?: "").trim() }.filter { it.isNotBlank() }.distinct()
    }

    fun count(): Int = all().size

    /** [first] sabse pehle, phir baaki keys. Jo abhi thandi (cooled) hain unhe chhod ke. */
    @Synchronized
    fun order(first: String, scope: String): List<String> {
        val now = System.currentTimeMillis()
        return (listOf(first) + all()).map { it.trim() }.filter { it.isNotBlank() }.distinct()
            .filter { (cooled["$scope|$it"] ?: 0L) < now }
    }

    @Synchronized
    fun cool(key: String, scope: String, ms: Long) {
        cooled["$scope|$key"] = System.currentTimeMillis() + ms
    }

    /** Log ke liye: key ka poora text kabhi nahi, sirf aakhri 4 akshar. */
    fun tag(key: String): String = "..." + key.takeLast(4)

    /** Google ki daily limit Pacific midnight par reset hoti hai. */
    fun msToPtMidnight(): Long {
        val c = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"))
        c.add(Calendar.DAY_OF_YEAR, 1)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis - System.currentTimeMillis()
    }
}
