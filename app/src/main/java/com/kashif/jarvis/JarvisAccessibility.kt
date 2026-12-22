package com.kashif.jarvis

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch

class JarvisAccessibility : AccessibilityService() {
    companion object {
        @Volatile var instance: JarvisAccessibility? = null
        @Volatile var armedUntil = 0L
        @Volatile var latch: CountDownLatch? = null
        @Volatile var clicked = false
        @Volatile var currentPkg = ""
        /** Aakhri baar jo screen ka text dekha: sirf phone ki memory mein (file ya Gemini mein nahi) */
        @Volatile var snapshot = ""
        @Volatile var snapshotPkg = ""
        private var lastCap = 0L
        const val BLOCKED = "__BLOCKED__"
        private val BANK_APPS = setOf(
            "net.one97.paytm", "com.phonepe.app", "com.google.android.apps.nbu.paisa.user", "in.org.npci.upiapp",
            "com.sbi.lotusintouch", "com.snapwork.hdfc", "com.hdfcbank.mobilebanking", "com.axis.mobile",
            "com.csam.icici.bank.imobile", "com.msf.kbank.mobile", "com.dbs.in.digibank", "com.kotak.mobile",
            "com.bob.mobile", "com.indianbank.mobile", "com.pnb.pnbmobilebanking", "com.canarabank.mobility"
        )
        /** Bank / UPI apps: Jarvis never reads their screen */
        fun isBankApp(pkg: String): Boolean {
            val p = pkg.lowercase()
            return BANK_APPS.contains(pkg) || p.contains("bank") || p.contains("upi") || p.contains("paisa") || p.contains("phonepe") || p.contains("paytm")
        }

        @Volatile var playUntil = 0L
        @Volatile var playPkg = ""
        fun armPlay(pkg: String) { playPkg = pkg; playUntil = System.currentTimeMillis() + 20000 }

        fun arm(): CountDownLatch {
            val l = CountDownLatch(1)
            clicked = false
            latch = l
            armedUntil = System.currentTimeMillis() + 15000
            return l
        }
    }

    override fun onServiceConnected() { instance = this }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    private fun findPlay(n: AccessibilityNodeInfo?, pkg: String, depth: Int = 0): AccessibilityNodeInfo? {
        if (n == null || depth > 40) return null
        val d = (n.contentDescription?.toString() ?: "").lowercase()
        val t = (n.text?.toString() ?: "").lowercase()
        val hit = when {
            pkg == "com.google.android.youtube" -> d.contains("play video")
            pkg == "com.spotify.music" -> d == "play" || d == "shuffle play" || t == "play" || d.startsWith("play ") && d.length < 20
            else -> d == "play" || t == "play" || d.contains("play song")
        }
        if (hit) return n
        for (i in 0 until n.childCount) { val r = findPlay(n.getChild(i), pkg, depth + 1); if (r != null) return r }
        return null
    }

    private fun tryPlay(e: AccessibilityEvent) {
        if (System.currentTimeMillis() > playUntil) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg != playPkg) return
        val root = rootInActiveWindow ?: return
        var n = findPlay(root, pkg)
        while (n != null && !n.isClickable) n = n.parent
        if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { playUntil = 0; Logx.add("Auto-play: tapped play in $pkg") }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e != null && (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED || e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)) {
            try { captureScreen(e) } catch (ex: Exception) {}
        }
        if (e != null && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val p = e.packageName?.toString()
            if (!p.isNullOrBlank()) currentPkg = p
        }
        if (e != null) tryPlay(e)
        if (System.currentTimeMillis() > armedUntil) return
        val pkg = e?.packageName?.toString() ?: return
        if (!pkg.startsWith("com.whatsapp")) return
        val root = rootInActiveWindow ?: return
        var node: AccessibilityNodeInfo? = root.findAccessibilityNodeInfosByViewId("$pkg:id/send").firstOrNull()
        if (node == null) {
            for (label in listOf("Send", "भेजें")) {
                node = root.findAccessibilityNodeInfosByText(label).firstOrNull()
                if (node != null) break
            }
        }
        var n = node
        while (n != null && !n.isClickable) n = n.parent
        if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            armedUntil = 0
            clicked = true
            latch?.countDown()
        }
    }

    /** Text on the current screen (passwords skipped). Returns BLOCKED for bank / UPI apps. */
    fun readScreenText(maxChars: Int = 1500): String {
        val root = rootInActiveWindow ?: return ""
        val pkg = root.packageName?.toString() ?: ""
        if (isBankApp(pkg)) return BLOCKED
        val sb = StringBuilder()
        collectText(root, sb, 0, maxChars)
        return sb.toString()
    }

    private fun collectText(n: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int, max: Int) {
        if (n == null || depth > 40 || sb.length >= max) return
        if (!n.isPassword) {
            val t = n.text?.toString()?.trim().orEmpty()
            val s = if (t.isNotEmpty()) t else n.contentDescription?.toString()?.trim().orEmpty()
            if (s.isNotEmpty() && !sb.endsWith("$s | ")) sb.append(s).append(" | ")
        }
        for (i in 0 until n.childCount) collectText(n.getChild(i), sb, depth + 1, max)
    }

    /** Screen badalne par (3 second ke gap se) text phone mein hi rakhta hai. Bank/UPI ka text kabhi nahi. */
    private fun captureScreen(e: AccessibilityEvent) {
        val now = System.currentTimeMillis()
        if (now - lastCap < 3000L) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName) return
        lastCap = now
        if (isBankApp(pkg)) { snapshot = ""; snapshotPkg = pkg; return }
        val txt = readScreenText(1500)
        if (txt.isNotBlank() && txt != BLOCKED) { snapshot = txt; snapshotPkg = pkg }
    }

    override fun onInterrupt() {}
}
