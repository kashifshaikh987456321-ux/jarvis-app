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

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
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
