package com.example.screenpintest

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class PinAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var isRunning: Boolean = false
            private set

        @Volatile var lastKnownPinned: Boolean? = null
            private set

        @Volatile var listener: ((Boolean?, String) -> Unit)? = null

        private val PIN_HINTS = listOf(
            "screen pinned", "screen pinning", "pinning", "pinned"
        )
        private val UNPIN_HINTS = listOf(
            "unpinned", "pin off", "screen is no longer pinned", "exit pin"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        notify(lastKnownPinned, "service connected")
    }

    override fun onDestroy() {
        isRunning = false
        notify(lastKnownPinned, "service destroyed")
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return

        val pkg = event.packageName?.toString() ?: ""
        val texts = buildList {
            event.text?.forEach { add(it.toString()) }
            event.contentDescription?.let { add(it.toString()) }
            event.className?.let { add(it.toString()) }
        }
        val combined = texts.joinToString(" ").lowercase()
        if (combined.isBlank()) return

        val interestingPkg = pkg == "com.android.systemui" ||
                pkg == "android" ||
                pkg.contains("launcher")

        if (event.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT ||
            event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED ||
            (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && interestingPkg)
        ) {
            if (UNPIN_HINTS.any { combined.contains(it) }) {
                lastKnownPinned = false
                notify(false, "a11y: $pkg -> ${event.eventType}: \"$combined\"")
                return
            }
            if (PIN_HINTS.any { combined.contains(it) }) {
                lastKnownPinned = true
                notify(true, "a11y: $pkg -> ${event.eventType}: \"$combined\"")
                return
            }
        }
    }

    private fun notify(pinned: Boolean?, msg: String) {
        listener?.invoke(pinned, msg)
    }
}
