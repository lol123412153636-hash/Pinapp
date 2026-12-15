package com.example.screenpintest

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvA11y: TextView
    private lateinit var tvLog: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var lastPollState: Int = ActivityManager.LOCK_TASK_MODE_NONE

    private val logBuffer = StringBuilder()

    private val pollRunnable = object : Runnable {
        override fun run() {
            pollPinState()
            updateA11yStatus()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvA11y = findViewById(R.id.tvA11y)
        tvLog = findViewById(R.id.tvLog)

        findViewById<Button>(R.id.btnPin).setOnClickListener {
            try {
                startLockTask()
                appendLog("startLockTask() called")
            } catch (e: Exception) {
                appendLog("startLockTask failed: ${e.message}")
            }
        }

        findViewById<Button>(R.id.btnUnpin).setOnClickListener {
            try {
                stopLockTask()
                appendLog("stopLockTask() called")
            } catch (e: Exception) {
                appendLog("stopLockTask failed: ${e.message}")
            }
        }

        findViewById<Button>(R.id.btnA11ySettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // Subscribe to accessibility service live events
        PinAccessibilityService.listener = { pinned, msg ->
            runOnUiThread {
                appendLog(msg)
                if (pinned != null) {
                    appendLog("A11y says: ${if (pinned) "PINNED" else "UNPINNED"}")
                }
                refreshStatus()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(pollRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(pollRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        PinAccessibilityService.listener = null
    }

    private fun pollPinState() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val state = am.lockTaskModeState
        if (state != lastPollState) {
            lastPollState = state
            appendLog("LockTaskModeState changed -> ${stateName(state)}")
            refreshStatus()
        }
    }

    private fun refreshStatus() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val state = am.lockTaskModeState
        val pinned = state != ActivityManager.LOCK_TASK_MODE_NONE

        val apiText = when (state) {
            ActivityManager.LOCK_TASK_MODE_NONE -> "not pinned"
            ActivityManager.LOCK_TASK_MODE_PINNED -> "PINNED (screen pinning)"
            ActivityManager.LOCK_TASK_MODE_LOCKED -> "LOCKED (lock task / device owner)"
            else -> "unknown ($state)"
        }

        val a11y = PinAccessibilityService.lastKnownPinned
        val a11yText = when (a11y) {
            true -> "A11y: PINNED"
            false -> "A11y: UNPINNED"
            null -> "A11y: no signal yet"
        }

        tvStatus.text = "API status: $apiText\n$a11yText"
        tvStatus.setBackgroundColor(
            if (pinned || a11y == true) 0xFFC8E6C9.toInt() else 0xFFFFCDD2.toInt()
        )
    }

    private fun updateA11yStatus() {
        val enabled = isAccessibilityServiceEnabled()
        tvA11y.text = if (enabled) {
            "Accessibility service: ENABLED"
        } else {
            "Accessibility service: DISABLED\nTap the button below and enable \"Screen Pin Test\""
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        if (PinAccessibilityService.isRunning) return true
        val expected = "$packageName/${PinAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun stateName(state: Int) = when (state) {
        ActivityManager.LOCK_TASK_MODE_NONE -> "NONE"
        ActivityManager.LOCK_TASK_MODE_PINNED -> "PINNED"
        ActivityManager.LOCK_TASK_MODE_LOCKED -> "LOCKED"
        else -> "UNKNOWN($state)"
    }

    private fun appendLog(line: String) {
        logBuffer.append(line).append('\n')
        // Keep last ~100 lines
        val lines = logBuffer.lines()
        if (lines.size > 100) {
            logBuffer.setLength(0)
            logBuffer.append(lines.takeLast(100).joinToString("\n")).append('\n')
        }
        tvLog.text = "Event log:\n$logBuffer"
    }
}
