package com.kashif.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings

/**
 * Jarvis ki apni jaanch: permissions, internet, Gemini keys.
 * Jo gadbad mile use bolta hai, aur jo settings se theek ho sake uska page khud khol deta hai.
 */
object Health {
    private const val ACC = "com.kashif.jarvis/"

    /** Abhi kya gadbad hai (kuch badalta nahi). */
    fun problems(ctx: Context): List<String> {
        val bad = mutableListOf<String>()
        if (!micOk(ctx)) bad.add("mic ki permission do")
        if (!accessibilityOn(ctx)) bad.add("Accessibility on karo")
        if (!online(ctx)) bad.add("internet nahi hai")
        if (Keys.count() == 0) bad.add("Gemini key Settings mein daalo")
        else if (Gemini.isDead() || limitedToday(ctx)) bad.add("Gemini ki aaj ki limit khatam, ${resetText()} mein reset hogi, tab tak backup chalega")
        return bad
    }

    /** Pehli gadbad jo Jarvis khud settings khol kar theek karne mein madad kar sake. Null = kuch khulne ko nahi. */
    fun fix(ctx: Context): Pair<String, Intent>? {
        if (!accessibilityOn(ctx)) return "Maine Accessibility settings khol di hain boss, Jarvis ko ON karke wapas aayein." to Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (!micOk(ctx)) return "Maine Jarvis ki app settings khol di hain boss, Microphone ko allow karein." to
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        return null
    }

    /** Aaj Gemini ki limit khatam hui thi ya nahi (app restart ke baad bhi yaad rehta hai). */
    private fun limitedToday(ctx: Context): Boolean =
        ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("gem_limit_day", "") == Gemini.today()

    /** Google ki daily limit Pacific midnight par reset hoti hai, uska time digits mein. */
    private fun resetText(): String {
        val m = (Keys.msToPtMidnight() / 60000L).coerceAtLeast(0L)
        return "${m / 60} ghante ${m % 60} minute"
    }

    private fun micOk(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun accessibilityOn(ctx: Context): Boolean = try {
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains(ACC)
    } catch (e: Exception) { true }

    private fun online(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) { true }
}
