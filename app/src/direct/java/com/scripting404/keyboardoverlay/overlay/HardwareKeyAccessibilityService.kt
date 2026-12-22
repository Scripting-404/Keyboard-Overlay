package com.scripting404.keyboardoverlay.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class HardwareKeyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        HardwareInputBus.clear()
        HardwareInputBus.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        HardwareInputBus.clear()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        HardwareInputBus.setServiceConnected(false)
        HardwareInputBus.clear()
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null) HardwareInputBus.onKeyEvent(event)

        return false
    }
}
