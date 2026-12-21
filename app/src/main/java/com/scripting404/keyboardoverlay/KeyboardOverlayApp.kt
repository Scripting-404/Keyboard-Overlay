package com.scripting404.keyboardoverlay

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.scripting404.keyboardoverlay.data.AppPrefs
import com.scripting404.keyboardoverlay.data.AppTranslator
import com.scripting404.keyboardoverlay.data.DeveloperMessenger

class KeyboardOverlayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPrefs.init(this)
        AppTranslator.init(this)
        DeveloperMessenger.init(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val overlay = NotificationChannel(
                CHANNEL_OVERLAY,
                getString(R.string.notif_channel_overlay),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(overlay)
        }
    }

    companion object {
        const val CHANNEL_OVERLAY = "keyboard_overlay_channel"
    }
}
