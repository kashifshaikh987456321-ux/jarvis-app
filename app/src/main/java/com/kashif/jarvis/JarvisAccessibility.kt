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

    override fun onInterrupt() {}
}
