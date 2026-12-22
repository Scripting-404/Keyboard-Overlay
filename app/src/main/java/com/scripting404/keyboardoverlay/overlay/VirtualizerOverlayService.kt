package com.scripting404.keyboardoverlay.overlay

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.content.pm.ServiceInfo
import android.view.InputDevice
import android.view.ScaleGestureDetector
import androidx.core.app.ServiceCompat
import android.widget.Toast
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.scripting404.keyboardoverlay.KeyboardOverlayApp
import com.scripting404.keyboardoverlay.R
import com.scripting404.keyboardoverlay.data.AppPrefs
import com.scripting404.keyboardoverlay.model.ClickAnimation
import com.scripting404.keyboardoverlay.model.CustomKeySpec
import com.scripting404.keyboardoverlay.model.KeyboardAnimation
import com.scripting404.keyboardoverlay.model.MouseProfile
import com.scripting404.keyboardoverlay.model.OverlayEditState
import com.scripting404.keyboardoverlay.model.VirtualizerConfig
import com.scripting404.keyboardoverlay.model.VirtualizerMode
import com.scripting404.keyboardoverlay.shizuku.ShizukuMouseBridge
import rikka.shizuku.Shizuku
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sin

class VirtualizerOverlayService : Service() {

    private lateinit var wm: WindowManager
    private var kbView: KeyboardOverlayView? = null
    private var mouseView: MouseOverlayView? = null
    private lateinit var kbParams: WindowManager.LayoutParams
    private lateinit var mouseParams: WindowManager.LayoutParams
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var actionReceiver: BroadcastReceiver? = null
    private lateinit var nm: NotificationManager
    private var shizukuEnabledState = false

    private val shizukuPermListener = object : Shizuku.OnRequestPermissionResultListener {
        override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                ShizukuMouseBridge.bind(this@VirtualizerOverlayService)
            } else {
                Toast.makeText(this@VirtualizerOverlayService, "Izin Shizuku ditolak", Toast.LENGTH_SHORT).show()
                AppPrefs.updateVirtualizer(AppPrefs.virtualizer.value.copy(useShizukuMouse = false))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(OverlayEditState.LOCKED), type)
        } catch (_: Exception) {}
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izin 'Tampil di atas aplikasi lain' belum diberikan", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }
        registerActionReceiver()
        registerScreenOffReceiver()
        ShizukuMouseBridge.onButton = { code, down -> HardwareInputBus.onPreciseButton(code, down) }
        ShizukuMouseBridge.onScroll = { d -> HardwareInputBus.onPreciseScroll(d) }
        ShizukuMouseBridge.onKey = { c, d -> HardwareInputBus.onShizukuKey(c, d) }
        ShizukuMouseBridge.onStatus = { s ->
            if (s == "untrusted_shizuku") {
                Toast.makeText(this, "Shizuku ditolak: server bukan UID shell/root", Toast.LENGTH_LONG).show()
            }
            val active = s == "connected"
            HardwareInputBus.setPreciseMouseActive(active)
            updateMouseWatcher(AppPrefs.virtualizer.value.mode != VirtualizerMode.KEYBOARD_ONLY && !active, AppPrefs.virtualizer.value.clickAnimDurationMs)
        }
        try {
            setupOverlays()
            AppPrefs.setVirtOverlayActive(true)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun applyShizukuPreference(enabled: Boolean) {
        if (enabled == shizukuEnabledState) return
        shizukuEnabledState = enabled
        if (!enabled) {
            ShizukuMouseBridge.unbind(this)
            HardwareInputBus.setPreciseMouseActive(false)
            return
        }
        ShizukuMouseBridge.onNeedPermission = {
            ShizukuMouseBridge.requestPermission(shizukuPermListener)
        }
        ShizukuMouseBridge.bind(this)
        if (!ShizukuMouseBridge.isAvailable()) {
            Toast.makeText(this, "Menunggu Shizuku berjalan... overlay akan tersambung otomatis", Toast.LENGTH_LONG).show()
        } else if (!ShizukuMouseBridge.hasPermission()) {
            ShizukuMouseBridge.requestPermission(shizukuPermListener)
        }
    }

    private fun buildNotification(editState: OverlayEditState): android.app.Notification {
        val exitPi = actionPendingIntent(ACTION_EXIT, 1)
        val setPi = actionPendingIntent(ACTION_SET, 2)
        val savePi = actionPendingIntent(ACTION_SAVE, 3)
        val text = if (editState == OverlayEditState.EDITING)
            getString(R.string.virt_notif_text_editing) else getString(R.string.virt_notif_text_locked)
        return NotificationCompat.Builder(this, KeyboardOverlayApp.CHANNEL_OVERLAY)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(getString(R.string.virt_overlay))
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.virt_action_set), setPi)
            .addAction(0, getString(R.string.virt_action_save), savePi)
            .addAction(0, getString(R.string.virt_action_exit), exitPi)
            .build()
    }

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(action).setPackage(packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(this, reqCode, i, flags)
    }

    private fun refreshNotification() {
        val cfg = AppPrefs.virtualizer.value
        try { nm.notify(NOTIF_ID, buildNotification(cfg.editState)) } catch (_: Exception) {}
    }

    private var screenOffReceiver: BroadcastReceiver? = null

    private fun registerScreenOffReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                HardwareInputBus.clear()
            }
        }
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(r, filter)
            screenOffReceiver = r
        } catch (_: Exception) {}
    }

    private fun registerActionReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    ACTION_EXIT -> stopSelf()
                    ACTION_SET -> {
                        val next = if (AppPrefs.virtualizer.value.editState == OverlayEditState.EDITING)
                            OverlayEditState.LOCKED else OverlayEditState.EDITING
                        AppPrefs.setOverlayEditState(next)
                        if (next == OverlayEditState.EDITING) {
                            Toast.makeText(this@VirtualizerOverlayService, getString(R.string.virt_toast_edit_on), Toast.LENGTH_SHORT).show()
                        }
                        refreshNotification()
                    }
                    ACTION_SAVE -> {
                        AppPrefs.saveAndLockVirtualizer(
                            kbX = kbParams.x, kbY = kbParams.y, scale = AppPrefs.virtualizer.value.scale,
                            mouseX = mouseParams.x, mouseY = mouseParams.y, mouseSizeDp = AppPrefs.virtualizer.value.mouseSizeDp
                        )
                        Toast.makeText(this@VirtualizerOverlayService, getString(R.string.virt_toast_saved_locked), Toast.LENGTH_SHORT).show()
                        refreshNotification()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_EXIT); addAction(ACTION_SET); addAction(ACTION_SAVE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        actionReceiver = receiver
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlays() {
        val dm = resources.displayMetrics
        val type = ScreenUtil.overlayType()

        HardwareInputBus.clear()
        HardwareInputBus.startDeviceWatch(this)

        val cfg0 = AppPrefs.virtualizer.value

        kbParams = WindowManager.LayoutParams(
            (cfg0.kbWidthDp * cfg0.scale * dm.density).toInt(),
            (cfg0.kbHeightDp * cfg0.scale * dm.density).toInt(),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cfg0.kbX
            y = cfg0.kbY
        }

        val mW0 = (cfg0.mouseSizeDp * cfg0.scale * dm.density).toInt()
        val mH0 = (cfg0.mouseSizeDp * 1.38f * cfg0.scale * dm.density).toInt()
        mouseParams = WindowManager.LayoutParams(
            mW0, mH0, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cfg0.mouseX
            y = cfg0.mouseY
        }

        val kv = KeyboardOverlayView(this)
        val mv = MouseOverlayView(this)
        kbView = kv
        mouseView = mv

        var kx = 0; var ky = 0; var tx = 0f; var ty = 0f; var draggingKb = false
        var resizingKbHandle = false; var kbHandleScaleAtStart = 1f; var handleStartX = 0f; var handleStartY = 0f
        var kbScaleAtStart = 1f
        val kbScaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                kbScaleAtStart = AppPrefs.virtualizer.value.scale
                return true
            }
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (AppPrefs.virtualizer.value.editState != OverlayEditState.EDITING) return false
                val newScale = (kbScaleAtStart * detector.scaleFactor).coerceIn(VirtualizerConfig.SCALE_MIN, VirtualizerConfig.SCALE_MAX)
                kbScaleAtStart = newScale / detector.scaleFactor.coerceAtLeast(0.0001f)
                val c = AppPrefs.virtualizer.value
                kbParams.width = (c.kbWidthDp * newScale * dm.density).toInt().coerceAtLeast(40)
                kbParams.height = (c.kbHeightDp * newScale * dm.density).toInt().coerceAtLeast(24)
                try { wm.updateViewLayout(kv, kbParams) } catch (_: Exception) {}
                AppPrefs.updateVirtualizer(c.copy(scale = newScale))
                return true
            }
        })
        kv.setOnTouchListener { _, e ->
            val current = AppPrefs.virtualizer.value
            val editing = current.editState == OverlayEditState.EDITING
            kbScaleDetector.onTouchEvent(e)
            // Mode pakai: setiap jari dilacak sendiri agar bisa kombinasi banyak tombol.
            if (!editing) {
                val i = e.actionIndex
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                        kv.press(e.getPointerId(i), e.getX(i), e.getY(i))
                    MotionEvent.ACTION_MOVE ->
                        for (p in 0 until e.pointerCount) kv.slide(e.getPointerId(p), e.getX(p), e.getY(p))
                    MotionEvent.ACTION_POINTER_UP -> kv.release(e.getPointerId(i))
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> kv.releaseAll()
                }
                return@setOnTouchListener true
            }
            if (e.pointerCount >= 2) return@setOnTouchListener true
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    kv.releaseAll()
                    if (editing && kv.isInHandleZone(e.x, e.y)) {
                        resizingKbHandle = true
                        kbHandleScaleAtStart = AppPrefs.virtualizer.value.scale
                        handleStartX = e.rawX; handleStartY = e.rawY
                        return@setOnTouchListener true
                    }
                    resizingKbHandle = false
                    kx = kbParams.x; ky = kbParams.y; tx = e.rawX; ty = e.rawY
                    draggingKb = false
                    kv.press(e.getPointerId(0), e.x, e.y)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (resizingKbHandle) {
                        val delta = ((e.rawX - handleStartX) + (e.rawY - handleStartY)) / 2f
                        val newScale = (kbHandleScaleAtStart + delta / 220f).coerceIn(VirtualizerConfig.SCALE_MIN, VirtualizerConfig.SCALE_MAX)
                        val c = AppPrefs.virtualizer.value
                        kbParams.width = (c.kbWidthDp * newScale * dm.density).toInt().coerceAtLeast(40)
                        kbParams.height = (c.kbHeightDp * newScale * dm.density).toInt().coerceAtLeast(24)
                        try { wm.updateViewLayout(kv, kbParams) } catch (_: Exception) {}
                        AppPrefs.updateVirtualizer(c.copy(scale = newScale))
                        return@setOnTouchListener true
                    }
                    if (editing && !kbScaleDetector.isInProgress) {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) draggingKb = true
                        if (draggingKb) {
                            kbParams.x = (kx + dx).coerceIn(0, (dm.widthPixels - kbParams.width).coerceAtLeast(0))
                            kbParams.y = (ky + dy).coerceIn(0, (dm.heightPixels - kbParams.height).coerceAtLeast(0))
                            wm.updateViewLayout(kv, kbParams)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resizingKbHandle = false
                    kv.releaseAll()
                    if (draggingKb) {
                        AppPrefs.updateVirtualizer(AppPrefs.virtualizer.value.copy(kbX = kbParams.x, kbY = kbParams.y))
                    }
                    true
                }
                else -> false
            }
        }

        var mx = 0; var my = 0; var mtx = 0f; var mty = 0f; var draggingMouse = false
        var resizingMouseHandle = false; var mouseHandleSizeAtStart = 110; var mHandleStartX = 0f; var mHandleStartY = 0f
        var mouseSizeAtStart = 110
        val mouseScaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                mouseSizeAtStart = AppPrefs.virtualizer.value.mouseSizeDp
                return true
            }
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (AppPrefs.virtualizer.value.editState != OverlayEditState.EDITING) return false
                val newSize = (mouseSizeAtStart * detector.scaleFactor).toInt().coerceIn(50, 260)
                mouseSizeAtStart = (newSize / detector.scaleFactor.coerceAtLeast(0.0001f)).toInt()
                val c = AppPrefs.virtualizer.value
                mouseParams.width = (newSize * c.scale * dm.density).toInt().coerceAtLeast(30)
                mouseParams.height = (newSize * 1.38f * c.scale * dm.density).toInt().coerceAtLeast(40)
                try { wm.updateViewLayout(mv, mouseParams) } catch (_: Exception) {}
                AppPrefs.updateVirtualizer(c.copy(mouseSizeDp = newSize))
                return true
            }
        })
        mv.setOnTouchListener { _, e ->
            val current = AppPrefs.virtualizer.value
            val editing = current.editState == OverlayEditState.EDITING
            mouseScaleDetector.onTouchEvent(e)
            if (e.pointerCount >= 2) return@setOnTouchListener true
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (editing && mv.isInHandleZone(e.x, e.y)) {
                        resizingMouseHandle = true
                        mouseHandleSizeAtStart = AppPrefs.virtualizer.value.mouseSizeDp
                        mHandleStartX = e.rawX; mHandleStartY = e.rawY
                        return@setOnTouchListener true
                    }
                    resizingMouseHandle = false
                    mx = mouseParams.x; my = mouseParams.y; mtx = e.rawX; mty = e.rawY
                    draggingMouse = false
                    mv.activeZone = mv.hitZone(e.x, e.y)
                    mv.zoneStartAt = SystemClock.uptimeMillis()
                    mv.invalidate()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (resizingMouseHandle) {
                        val delta = ((e.rawX - mHandleStartX) + (e.rawY - mHandleStartY)) / 2f
                        val newSize = (mouseHandleSizeAtStart + (delta / 2.2f).toInt()).coerceIn(50, 260)
                        val c = AppPrefs.virtualizer.value
                        mouseParams.width = (newSize * c.scale * dm.density).toInt().coerceAtLeast(30)
                        mouseParams.height = (newSize * 1.38f * c.scale * dm.density).toInt().coerceAtLeast(40)
                        try { wm.updateViewLayout(mv, mouseParams) } catch (_: Exception) {}
                        AppPrefs.updateVirtualizer(c.copy(mouseSizeDp = newSize))
                        return@setOnTouchListener true
                    }
                    if (editing && !mouseScaleDetector.isInProgress) {
                        val dx = (e.rawX - mtx).toInt()
                        val dy = (e.rawY - mty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) draggingMouse = true
                        if (draggingMouse) {
                            mouseParams.x = (mx + dx).coerceIn(0, (dm.widthPixels - mouseParams.width).coerceAtLeast(0))
                            mouseParams.y = (my + dy).coerceIn(0, (dm.heightPixels - mouseParams.height).coerceAtLeast(0))
                            wm.updateViewLayout(mv, mouseParams)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resizingMouseHandle = false
                    mv.activeZone = 0
                    mv.invalidate()
                    if (draggingMouse) {
                        AppPrefs.updateVirtualizer(AppPrefs.virtualizer.value.copy(mouseX = mouseParams.x, mouseY = mouseParams.y))
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(kv, kbParams)
        wm.addView(mv, mouseParams)

        scope.launch {
            HardwareInputBus.pressedKeys.collectLatest { pressed ->
                val now = SystemClock.uptimeMillis()
                for (id in pressed) if (!kv.hardwarePressStart.containsKey(id)) kv.hardwarePressStart[id] = now
                kv.hardwarePressStart.keys.retainAll(pressed)
                kv.hardwarePressedKeys = pressed
                kv.invalidate()
            }
        }
        scope.launch {
            HardwareInputBus.mouseMask.collectLatest { m ->
                if (m and mv.hwMask.inv() != 0) mv.hwZoneStartAt = SystemClock.uptimeMillis()
                mv.hwMask = m
                mv.invalidate()
            }
        }
        scope.launch {
            HardwareInputBus.scroll.collectLatest { tick ->
                if (tick.seq == 0L) return@collectLatest
                mv.scrollAt = tick.at
                mv.scrollDir = tick.dir
                mv.invalidate()
            }
        }
        scope.launch {
            HardwareInputBus.mousePresent.collectLatest { p ->
                mv.hwPresent = p
                mv.invalidate()
            }
        }
        scope.launch {
            AppPrefs.virtualizer.collectLatest { c ->
                applyShizukuPreference(c.useShizukuMouse)
                updateMouseWatcher(
                    c.mode != VirtualizerMode.KEYBOARD_ONLY && !HardwareInputBus.preciseMouseActive.value,
                    c.clickAnimDurationMs
                )
                kv.alpha = c.opacity
                mv.alpha = c.opacity
                kv.visibility = if (c.mode == VirtualizerMode.MOUSE_ONLY) View.GONE else View.VISIBLE
                mv.visibility = if (c.mode == VirtualizerMode.KEYBOARD_ONLY) View.GONE else View.VISIBLE

                kv.keys = AppPrefs.parseKeysFromJson(c.customCodeJson, c.selectedKeyIds)
                kv.keyAnim = c.keyboardAnimation
                kv.keyAnimDurationMs = c.keyAnimDurationMs
                kv.slant = try {
                    JSONObject(c.customCodeJson).optDouble("slant", c.slant.toDouble()).toFloat()
                } catch (_: Exception) { c.slant }

                mv.mouseProfile = c.mouseProfile
                mv.clickAnim = c.clickAnimation
                mv.clickAnimDurationMs = c.clickAnimDurationMs

                val s = c.scale.coerceIn(VirtualizerConfig.SCALE_MIN, VirtualizerConfig.SCALE_MAX)
                kbParams.width = (c.kbWidthDp * s * dm.density).toInt()
                kbParams.height = (c.kbHeightDp * s * dm.density).toInt()
                kbParams.x = c.kbX
                kbParams.y = c.kbY
                val editing = c.editState == OverlayEditState.EDITING
                kv.showHandle = editing
                mv.showHandle = editing
                kbParams.flags = if (editing) {
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                } else {
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                }

                val newMW = (c.mouseSizeDp * s * dm.density).toInt()
                val newMH = (c.mouseSizeDp * 1.38f * s * dm.density).toInt()
                mouseParams.width = newMW
                mouseParams.height = newMH
                mouseParams.x = c.mouseX
                mouseParams.y = c.mouseY
                mouseParams.flags = kbParams.flags

                try { wm.updateViewLayout(kv, kbParams) } catch (_: Exception) {}
                try { wm.updateViewLayout(mv, mouseParams) } catch (_: Exception) {}
                kv.invalidate()
                mv.invalidate()
            }
        }
    }

    private var watchView: View? = null
    private var currentClickAnimMs: Int = 160

    
    private fun updateMouseWatcher(enabled: Boolean, clickAnimMs: Int) {
        currentClickAnimMs = clickAnimMs
        if (enabled && watchView == null) {
            try {
                val v = OutsideWatchView(this)
                val lp = WindowManager.LayoutParams(
                    1, 1, ScreenUtil.overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                    PixelFormat.TRANSLUCENT
                ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 0 }
                wm.addView(v, lp)
                watchView = v
            } catch (_: Exception) {}
        } else if (!enabled && watchView != null) {
            try { wm.removeView(watchView) } catch (_: Exception) {}
            watchView = null
        }
    }

    private inner class OutsideWatchView(context: Context) : View(context) {
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                val isMouse = event.isFromSource(InputDevice.SOURCE_MOUSE) ||
                    (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
                if (isMouse) {
                    val bs = event.buttonState
                    var mask = 0
                    if (bs and MotionEvent.BUTTON_PRIMARY != 0) mask = mask or 1
                    if (bs and MotionEvent.BUTTON_SECONDARY != 0) mask = mask or 2
                    if (bs and MotionEvent.BUTTON_TERTIARY != 0) mask = mask or 4
                    if (bs and MotionEvent.BUTTON_BACK != 0) mask = mask or 8
                    if (bs and MotionEvent.BUTTON_FORWARD != 0) mask = mask or 16
                    if (mask == 0) mask = 1
                    HardwareInputBus.flashMouse(mask, currentClickAnimMs.toLong())
                }
            }
            return false
        }
    }

    override fun onDestroy() {
        updateMouseWatcher(false, currentClickAnimMs)
        ShizukuMouseBridge.unbind(this)
        HardwareInputBus.setPreciseMouseActive(false)
        HardwareInputBus.stopDeviceWatch(this)
        HardwareInputBus.clear()
        AppPrefs.setVirtOverlayActive(false)
        AppPrefs.setOverlayEditState(OverlayEditState.LOCKED)
        actionReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        actionReceiver = null
        screenOffReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        screenOffReceiver = null
        scope.cancel()
        kbView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        mouseView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        kbView = null
        mouseView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    
    private class KeyboardOverlayView(context: Context) : View(context) {
        var keys: List<CustomKeySpec> = emptyList()
        var slant: Float = 0.22f
        var showHandle: Boolean = false
        private val touches = HashMap<Int, String>()
        private val touchStart = HashMap<String, Long>()
        var hardwarePressedKeys: Set<String> = emptySet()
        val hardwarePressStart = HashMap<String, Long>()
        var keyAnim: KeyboardAnimation = KeyboardAnimation.INSTANT
        var keyAnimDurationMs: Int = 90

        private val rectMap = mutableMapOf<String, RectF>()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeJoin = Paint.Join.ROUND
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val keyPath = Path()

        fun hitTestKey(x: Float, y: Float): String? {
            return rectMap.entries.firstOrNull { it.value.contains(x, y) }?.key
        }

        fun press(pointer: Int, x: Float, y: Float) {
            val id = hitTestKey(x, y) ?: return
            if (!touches.containsValue(id)) touchStart[id] = SystemClock.uptimeMillis()
            touches[pointer] = id
            invalidate()
        }

        fun slide(pointer: Int, x: Float, y: Float) {
            if (hitTestKey(x, y) == touches[pointer]) return
            release(pointer)
            press(pointer, x, y)
        }

        fun release(pointer: Int) {
            if (touches.remove(pointer) != null) invalidate()
        }

        fun releaseAll() {
            touches.clear()
            invalidate()
        }

        fun isInHandleZone(x: Float, y: Float): Boolean {
            if (!showHandle) return false
            val r = (minOf(width, height) * 0.16f).coerceIn(22f, 44f)
            val cx = width - r * 0.9f
            val cy = height - r * 0.9f
            val dx = x - cx; val dy = y - cy
            return dx * dx + dy * dy <= r * r * 1.6f
        }

        private fun drawHandle(canvas: Canvas) {
            if (!showHandle) return
            val r = (minOf(width, height) * 0.16f).coerceIn(22f, 44f)
            val cx = width - r * 0.9f
            val cy = height - r * 0.9f
            fillPaint.alpha = 255
            fillPaint.color = Color.argb(230, 232, 53, 94)
            canvas.drawCircle(cx, cy, r, fillPaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(cx, cy, r, strokePaint)
            val arm = r * 0.42f
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, strokePaint)
            canvas.drawLine(cx + arm * 0.2f, cy - arm, cx + arm, cy - arm * 0.2f, strokePaint)
            canvas.drawLine(cx - arm, cy + arm * 0.2f, cx - arm * 0.2f, cy + arm, strokePaint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            rectMap.clear()
            if (keys.isEmpty()) { drawHandle(canvas); return }

            val maxX = keys.maxOf { it.x + it.w }.coerceAtLeast(1f)
            val maxY = keys.maxOf { it.y + it.h }.coerceAtLeast(1f)
            val slantMargin = (height * slant * 0.26f).coerceAtLeast(10f)
            val padY = 8f
            val unitW = (width - slantMargin * 2f) / maxX
            val unitH = (height - padY * 2f) / maxY
            val cfg = AppPrefs.virtualizer.value
            val now = SystemClock.uptimeMillis()
            var anyAnimating = false

            textPaint.textSize = (minOf(unitW, unitH) * 0.42f).coerceIn(11f, 34f)
            textPaint.textSkewX = -slant * 0.85f

            for (k in keys) {
                val left = slantMargin + k.x * unitW + 2.5f
                val top = padY + k.y * unitH + 2.5f
                val right = slantMargin + (k.x + k.w) * unitW - 2.5f
                val bottom = padY + (k.y + k.h) * unitH - 2.5f
                var r = RectF(left, top, right, bottom)
                rectMap[k.id] = r

                val isTouch = touches.containsValue(k.id)
                val isHw = hardwarePressedKeys.contains(k.id)
                val isActive = isTouch || isHw
                val startedAt = if (isHw) hardwarePressStart[k.id] ?: now else if (isTouch) touchStart[k.id] ?: now else now
                val elapsed = (now - startedAt).coerceAtLeast(0L)
                val dur = keyAnimDurationMs.coerceAtLeast(1)
                val t = (elapsed.toFloat() / dur).coerceIn(0f, 1f)
                if (isActive && t < 1f) anyAnimating = true

                var drawRect = r
                var strokeAlphaBoost = 1f
                when {
                    !isActive -> {  }
                    keyAnim == KeyboardAnimation.SCALE || keyAnim == KeyboardAnimation.CUSTOM -> {
                        val grow = 0.14f * easeOutBack(t)
                        val cx = r.centerX(); val cy = r.centerY()
                        val w2 = r.width() * (1f + grow) / 2f; val h2 = r.height() * (1f + grow) / 2f
                        drawRect = RectF(cx - w2, cy - h2, cx + w2, cy + h2)
                    }
                    keyAnim == KeyboardAnimation.GLOW -> { strokeAlphaBoost = 1f }
                    else -> {  }
                }

                val skewPx = drawRect.height() * slant
                keyPath.reset()
                keyPath.moveTo(drawRect.left + skewPx * 0.55f, drawRect.top)
                keyPath.lineTo(drawRect.right + skewPx * 0.55f, drawRect.top)
                keyPath.lineTo(drawRect.right - skewPx * 0.45f, drawRect.bottom)
                keyPath.lineTo(drawRect.left - skewPx * 0.45f, drawRect.bottom)
                keyPath.close()

                val fillAlpha = if (isActive && keyAnim == KeyboardAnimation.FADE) (t * 255).toInt().coerceIn(60, 255) else 255
                fillPaint.alpha = fillAlpha
                fillPaint.color = when {
                    isActive -> if (k.selected) cfg.clickColorHex.toInt() else k.activeColorHex.toInt()
                    k.selected -> cfg.idleColorHex.toInt()
                    else -> k.idleColorHex.toInt()
                }
                fillPaint.alpha = (Color.alpha(fillPaint.color) * (fillAlpha / 255f)).toInt()
                strokePaint.color = if (isActive || k.selected) Color.WHITE else k.borderColorHex.toInt()
                strokePaint.strokeWidth = if (isActive) 4.5f else 2.5f

                canvas.drawPath(keyPath, fillPaint)
                canvas.drawPath(keyPath, strokePaint)

                if (isActive && keyAnim == KeyboardAnimation.GLOW) {
                    glowPaint.color = cfg.clickColorHex.toInt()
                    glowPaint.alpha = (200 * (1f - t * 0.5f)).toInt().coerceIn(40, 200)
                    glowPaint.strokeWidth = 10f + 6f * sin(t * Math.PI).toFloat()
                    canvas.drawPath(keyPath, glowPaint)
                }

                if (k.label.isNotEmpty()) {

                    val baseSize = (minOf(unitW, unitH) * 0.42f).coerceIn(11f, 34f)
                    textPaint.textSize = if (k.label.length >= 4) baseSize * 0.68f else baseSize
                    textPaint.color = if (isActive) Color.BLACK else k.textColorHex.toInt()
                    val textY = drawRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(k.label, drawRect.centerX() + skewPx * 0.05f, textY, textPaint)
                }
            }
            drawHandle(canvas)
            if (anyAnimating) postInvalidateOnAnimation()
        }

        private fun easeOutBack(t: Float): Float {
            val c1 = 1.70158f; val c3 = c1 + 1f
            val x = t - 1f
            return 1f + c3 * x * x * x + c1 * x * x
        }
    }

    
    private class MouseOverlayView(context: Context) : View(context) {
        var activeZone: Int = 0
        var hwMask: Int = 0
        var scrollAt: Long = 0L
        var scrollDir: Int = 1
        var hwZoneStartAt: Long = 0L
        var zoneStartAt: Long = 0L
        var hwPresent: Boolean = false
        var mouseProfile: MouseProfile = MouseProfile.STANDARD
        var clickAnim: ClickAnimation = ClickAnimation.FLASH
        var clickAnimDurationMs: Int = 160
        var showHandle: Boolean = false

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val lmbPath = Path()
        private val rmbPath = Path()
        private val bodyPath = Path()
        private val sideBtnPath = Path()
        private val wheelRect = RectF()

        fun hitZone(x: Float, y: Float): Int {
            if (isInHandleZone(x, y)) return 0
            if (wheelRect.contains(x, y)) return 3
            if (y < height * 0.44f) {
                return if (x < width / 2f) 1 else 2
            }
            return 0
        }

        fun isInHandleZone(x: Float, y: Float): Boolean {
            if (!showHandle) return false
            val r = (minOf(width, height) * 0.18f).coerceIn(20f, 40f)
            val cx = width - r * 0.9f
            val cy = height - r * 0.9f
            val dx = x - cx; val dy = y - cy
            return dx * dx + dy * dy <= r * r * 1.6f
        }

        private fun drawHandle(canvas: Canvas) {
            if (!showHandle) return
            val r = (minOf(width, height) * 0.18f).coerceIn(20f, 40f)
            val cx = width - r * 0.9f
            val cy = height - r * 0.9f
            fillPaint.alpha = 255
            fillPaint.color = Color.argb(230, 232, 53, 94)
            canvas.drawCircle(cx, cy, r, fillPaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(cx, cy, r, strokePaint)
            val arm = r * 0.42f
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, strokePaint)
            canvas.drawLine(cx + arm * 0.2f, cy - arm, cx + arm, cy - arm * 0.2f, strokePaint)
            canvas.drawLine(cx - arm, cy + arm * 0.2f, cx - arm * 0.2f, cy + arm, strokePaint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val theme = AppPrefs.theme.value
            val mask = if (activeZone != 0) HardwareInputBus.maskFor(activeZone) else hwMask
            fun on(z: Int) = mask and (1 shl (z - 1)) != 0
            val startedAt = if (activeZone != 0) zoneStartAt else hwZoneStartAt
            val now = SystemClock.uptimeMillis()
            val dur = clickAnimDurationMs.coerceAtLeast(1)
            val t = ((now - startedAt).toFloat() / dur).coerceIn(0f, 1f)
            val animating = mask != 0 && t < 1f

            val w = width.toFloat()
            val h = height.toFloat()
            val pad = 8f
            val midX = w / 2f
            val gap = w * 0.035f
            val topBtnBottom = h * 0.42f
            val wheelW = w * 0.14f
            val wheelTop = h * 0.14f
            val wheelBottom = h * 0.39f

            wheelRect.set(midX - wheelW / 2f, wheelTop, midX + wheelW / 2f, wheelBottom)

            val idleFill = Color.argb(180, 12, 16, 46)
            val activeFill = theme.primaryHex.toInt()
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = (w * 0.028f).coerceIn(3f, 6.5f)

            val bodyScale = when (clickAnim) {
                ClickAnimation.PULSE -> 1f + 0.05f * sin(t * Math.PI).toFloat()
                ClickAnimation.BOUNCE -> 1f + 0.08f * (1f - t) * sin(t * Math.PI * 3).toFloat()
                else -> 1f
            }
            if (bodyScale != 1f) {
                canvas.save()
                canvas.scale(bodyScale, bodyScale, midX, h / 2f)
            }

            lmbPath.reset()
            lmbPath.moveTo(pad + w * 0.06f, h * 0.09f)
            lmbPath.quadTo(pad + w * 0.09f, pad, pad + w * 0.22f, pad)
            lmbPath.lineTo(midX - gap, pad)
            lmbPath.lineTo(midX - gap, topBtnBottom)
            lmbPath.lineTo(pad, topBtnBottom)
            lmbPath.close()

            fillPaint.color = if (on(1)) activeFill else idleFill
            canvas.drawPath(lmbPath, fillPaint)
            fillPaint.alpha = 255
            canvas.drawPath(lmbPath, strokePaint)

            rmbPath.reset()
            rmbPath.moveTo(midX + gap, pad)
            rmbPath.lineTo(w - pad - w * 0.22f, pad)
            rmbPath.quadTo(w - pad - w * 0.09f, pad, w - pad - w * 0.06f, h * 0.09f)
            rmbPath.lineTo(w - pad, topBtnBottom)
            rmbPath.lineTo(midX + gap, topBtnBottom)
            rmbPath.close()

            fillPaint.color = if (on(2)) activeFill else idleFill
            canvas.drawPath(rmbPath, fillPaint)
            canvas.drawPath(rmbPath, strokePaint)

            val scrolling = scrollAt != 0L && now - scrollAt < SCROLL_VISIBLE_MS
            fillPaint.color = if (on(3) || scrolling) theme.accentHex.toInt() else Color.argb(230, 14, 20, 48)
            canvas.drawRoundRect(wheelRect, wheelW / 2f, wheelW / 2f, fillPaint)
            canvas.drawRoundRect(wheelRect, wheelW / 2f, wheelW / 2f, strokePaint)
            if (scrolling) {
                val sp = ((now - scrollAt).toFloat() / SCROLL_VISIBLE_MS).coerceIn(0f, 1f)
                val travel = (wheelBottom - wheelTop) * 0.22f * sp * (if (scrollDir > 0) -1f else 1f)
                val cy = (wheelTop + wheelBottom) / 2f + travel
                val sz = wheelW * 0.26f
                val tip = if (scrollDir > 0) -sz * 0.6f else sz * 0.6f
                val savedWidth = strokePaint.strokeWidth
                canvas.save()
                canvas.clipRect(wheelRect)
                strokePaint.color = Color.argb(((1f - sp) * 255).toInt().coerceIn(60, 255), 0, 0, 0)
                strokePaint.strokeWidth = (wheelW * 0.12f).coerceAtLeast(2f)
                canvas.drawLine(midX, cy + tip, midX - sz, cy - tip, strokePaint)
                canvas.drawLine(midX, cy + tip, midX + sz, cy - tip, strokePaint)
                canvas.restore()
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = savedWidth
            }

            val bodyTop = topBtnBottom + gap * 0.9f
            bodyPath.reset()
            bodyPath.moveTo(pad, bodyTop)
            bodyPath.lineTo(w - pad, bodyTop)
            bodyPath.lineTo(w - pad - w * 0.09f, h - pad - h * 0.07f)
            bodyPath.quadTo(w - pad - w * 0.12f, h - pad, w - pad - w * 0.24f, h - pad)
            bodyPath.lineTo(pad + w * 0.24f, h - pad)
            bodyPath.quadTo(pad + w * 0.12f, h - pad, pad + w * 0.09f, h - pad - h * 0.07f)
            bodyPath.close()

            fillPaint.color = idleFill
            canvas.drawPath(bodyPath, fillPaint)
            canvas.drawPath(bodyPath, strokePaint)

            if (mouseProfile == MouseProfile.GAMING) {
                val btnW = w * 0.09f; val btnH = h * 0.085f
                val bx = pad - btnW * 0.35f
                sideBtnPath.reset()
                sideBtnPath.addRoundRect(
                    RectF(bx, bodyTop + h * 0.06f, bx + btnW, bodyTop + h * 0.06f + btnH),
                    btnW * 0.3f, btnW * 0.3f, Path.Direction.CW
                )
                fillPaint.color = if (on(4)) activeFill else idleFill
                canvas.drawPath(sideBtnPath, fillPaint)
                canvas.drawPath(sideBtnPath, strokePaint)

                sideBtnPath.reset()
                sideBtnPath.addRoundRect(
                    RectF(bx, bodyTop + h * 0.06f + btnH + gap, bx + btnW, bodyTop + h * 0.06f + btnH * 2 + gap),
                    btnW * 0.3f, btnW * 0.3f, Path.Direction.CW
                )
                fillPaint.color = if (on(5)) activeFill else idleFill
                canvas.drawPath(sideBtnPath, fillPaint)
                canvas.drawPath(sideBtnPath, strokePaint)

                fillPaint.color = theme.accentHex.toInt()
                canvas.drawCircle(w / 2f, h - pad - h * 0.24f, (w * 0.025f).coerceAtLeast(3f), fillPaint)
            }

            if (mask != 0 && clickAnim == ClickAnimation.RIPPLE) {
                val maxR = w * 0.3f
                ripplePaint.color = activeFill
                ripplePaint.alpha = (220 * (1f - t)).toInt().coerceIn(0, 220)
                ripplePaint.strokeWidth = 4f + 3f * (1f - t)
                for (z in 1..3) {
                    if (!on(z)) continue
                    val cx = when (z) { 1 -> w * 0.27f; 2 -> w * 0.73f; else -> midX }
                    val cy = if (z == 3) (wheelTop + wheelBottom) / 2f else topBtnBottom * 0.5f
                    canvas.drawCircle(cx, cy, maxR * t, ripplePaint)
                }
            }

            if (bodyScale != 1f) canvas.restore()

            fillPaint.alpha = 255
            fillPaint.color = if (hwPresent) Color.rgb(0, 255, 163) else Color.argb(110, 255, 255, 255)
            canvas.drawCircle(w / 2f, h - pad - h * 0.12f, (w * 0.035f).coerceAtLeast(4f), fillPaint)

            drawHandle(canvas)
            if (animating || scrolling) postInvalidateOnAnimation()
        }
    }

    companion object {
        private const val SCROLL_VISIBLE_MS = 280L
        private const val NOTIF_ID = 1004
        private const val ACTION_EXIT = "com.scripting404.keyboardoverlay.virt.EXIT"
        private const val ACTION_SET = "com.scripting404.keyboardoverlay.virt.SET"
        private const val ACTION_SAVE = "com.scripting404.keyboardoverlay.virt.SAVE"

        fun start(context: Context) {
            val i = Intent(context, VirtualizerOverlayService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
                else context.startService(i)
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VirtualizerOverlayService::class.java))
        }
    }
}
