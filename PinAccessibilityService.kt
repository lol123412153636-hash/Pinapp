package com.example.screenpintest

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Watches window state changes and system announcements to detect
 * screen-pinning transitions.
 *
 * The system "Screen pinned" / "Screen unpinned" toast is announced
 * as TYPE_ANNOUNCEMENT (and sometimes TYPE_NOTIFICATION_STATE_CHANGED)
 * with package com.android.systemui. We also inspect window title/text
 * on TYPE_WINDOW_STATE_CHANGED for the pinning confirmation dialog.
 */
class PinAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var isRunning: Boolean = false
            private set

        @Volatile var lastKnownPinned: Boolean? = null
            private set

        // Simple listener so MainActivity can be notified live
        @Volatile var listener: ((Boolean?, String) -> Unit)? = null

        private val PIN_HINTS = listOf(
            "screen pinned", "screen pinning", "pinning", "pinned",
            "screen unpinned", "unpinned", "pin off"
        )
        private val UNPIN_HINTS = listOf(
            "unpinned", "pin off", "screen is no longer pinned", "exit pin"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        notify(listener?.let { (lastKnownPinned) }, "service connected")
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

        // Only react to system UI / launcher / system dialogs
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
