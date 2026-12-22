package com.scripting404.keyboardoverlay.overlay

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScrollTick(val seq: Long = 0L, val at: Long = 0L, val dir: Int = 0)

object HardwareInputBus {
    private val _pressedKeys = MutableStateFlow<Set<String>>(emptySet())
    val pressedKeys: StateFlow<Set<String>> = _pressedKeys.asStateFlow()

    private val _mouseMask = MutableStateFlow(0)
    val mouseMask: StateFlow<Int> = _mouseMask.asStateFlow()

    private val _scroll = MutableStateFlow(ScrollTick())
    val scroll: StateFlow<ScrollTick> = _scroll.asStateFlow()
    private var scrollSeq = 0L

    private val _preciseMouseActive = MutableStateFlow(false)
    val preciseMouseActive: StateFlow<Boolean> = _preciseMouseActive.asStateFlow()

    private var heldMask = 0
    private var flashMask = 0

    fun maskFor(zone: Int): Int = if (zone in 1..5) 1 shl (zone - 1) else 0

    private fun publishMouse() {
        _mouseMask.value = heldMask or flashMask
    }

    private val _keyboardPresent = MutableStateFlow(false)
    val keyboardPresent: StateFlow<Boolean> = _keyboardPresent.asStateFlow()

    private val _mousePresent = MutableStateFlow(false)
    val mousePresent: StateFlow<Boolean> = _mousePresent.asStateFlow()

    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    // keyCode (fisik, sudah membedakan kiri/kanan) -> id spesifik sisi (mis. "shift_l")
    private val downCodes = HashMap<Int, String>()
    private val lastSeen = HashMap<Int, Long>()
    private val keyDevice = HashMap<Int, Int>()

    // Alias umum: dipublikasikan BERSAMA id spesifik sisi, supaya layout lama yang
    // cuma punya satu tombol "shift"/"ctrl"/"alt"/"win" tetap menyala walau yang
    // ditekan adalah sisi kiri ATAU kanan. Layout "standard" yang punya dua tombol
    // terpisah memakai id spesifik (shift_l/shift_r, dst) agar bisa dibedakan.
    private val genericOf = mapOf(
        "shift_l" to "shift", "shift_r" to "shift",
        "ctrl_l" to "ctrl", "ctrl_r" to "ctrl",
        "alt_l" to "alt", "alt_r" to "alt",
        "win_l" to "win", "win_r" to "win"
    )
    private val modifierIds = setOf(
        "shift_l", "shift_r", "ctrl_l", "ctrl_r", "alt_l", "alt_r", "win_l", "win_r", "caps"
    )

    // Catatan: dulu ada "watchdog" yang menganggap tombol basi (stale) dan otomatis
    // melepasnya kalau sudah ditekan lebih dari STALE_MS tanpa event baru. Itu
    // membuat tombol yang DITEKAN TERUS lebih dari batas waktu tsb terlihat hilang
    // di overlay padahal fisiknya masih ditekan. Sekarang semua tombol (bukan cuma
    // modifier) hanya dilepas oleh ACTION_UP, device dicabut, atau service
    // berhenti/diinterupsi — jadi selama benar-benar ditahan, dia tidak akan hilang.

    private val clearFlash = Runnable {
        flashMask = 0
        publishMouse()
    }

    private val systemKeys = setOf(
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP
    )

    private val keyMap: Map<Int, String> by lazy {
        val m = HashMap<Int, String>()
        for (i in 0..25) m[KeyEvent.KEYCODE_A + i] = ('a' + i).toString()
        for (i in 0..9) m[KeyEvent.KEYCODE_0 + i] = i.toString()
        for (i in 0..11) m[KeyEvent.KEYCODE_F1 + i] = "f${i + 1}"
        for (i in 0..9) m[KeyEvent.KEYCODE_NUMPAD_0 + i] = "num$i"
        m[KeyEvent.KEYCODE_SPACE] = "space"
        m[KeyEvent.KEYCODE_SHIFT_LEFT] = "shift_l"
        m[KeyEvent.KEYCODE_SHIFT_RIGHT] = "shift_r"
        m[KeyEvent.KEYCODE_CTRL_LEFT] = "ctrl_l"
        m[KeyEvent.KEYCODE_CTRL_RIGHT] = "ctrl_r"
        m[KeyEvent.KEYCODE_ALT_LEFT] = "alt_l"
        m[KeyEvent.KEYCODE_ALT_RIGHT] = "alt_r"
        m[KeyEvent.KEYCODE_META_LEFT] = "win_l"
        m[KeyEvent.KEYCODE_META_RIGHT] = "win_r"
        m[KeyEvent.KEYCODE_TAB] = "tab"
        m[KeyEvent.KEYCODE_CAPS_LOCK] = "caps"
        m[KeyEvent.KEYCODE_ENTER] = "enter"
        m[KeyEvent.KEYCODE_NUMPAD_ENTER] = "enter"
        m[KeyEvent.KEYCODE_ESCAPE] = "esc"
        m[KeyEvent.KEYCODE_DEL] = "bksp"
        m[KeyEvent.KEYCODE_FORWARD_DEL] = "del"
        m[KeyEvent.KEYCODE_INSERT] = "ins"
        m[KeyEvent.KEYCODE_MOVE_HOME] = "home"
        m[KeyEvent.KEYCODE_MOVE_END] = "end"
        m[KeyEvent.KEYCODE_PAGE_UP] = "pgup"
        m[KeyEvent.KEYCODE_PAGE_DOWN] = "pgdn"
        m[KeyEvent.KEYCODE_DPAD_UP] = "up"
        m[KeyEvent.KEYCODE_DPAD_DOWN] = "down"
        m[KeyEvent.KEYCODE_DPAD_LEFT] = "left"
        m[KeyEvent.KEYCODE_DPAD_RIGHT] = "right"
        m[KeyEvent.KEYCODE_GRAVE] = "tilde"
        m[KeyEvent.KEYCODE_MINUS] = "minus"
        m[KeyEvent.KEYCODE_EQUALS] = "equals"
        m[KeyEvent.KEYCODE_LEFT_BRACKET] = "lbracket"
        m[KeyEvent.KEYCODE_RIGHT_BRACKET] = "rbracket"
        m[KeyEvent.KEYCODE_BACKSLASH] = "backslash"
        m[KeyEvent.KEYCODE_SEMICOLON] = "semicolon"
        m[KeyEvent.KEYCODE_APOSTROPHE] = "quote"
        m[KeyEvent.KEYCODE_COMMA] = "comma"
        m[KeyEvent.KEYCODE_PERIOD] = "dot"
        m[KeyEvent.KEYCODE_SLASH] = "slash"
        m[KeyEvent.KEYCODE_NUMPAD_ADD] = "num_add"
        m[KeyEvent.KEYCODE_NUMPAD_SUBTRACT] = "num_sub"
        m[KeyEvent.KEYCODE_NUMPAD_MULTIPLY] = "num_mul"
        m[KeyEvent.KEYCODE_NUMPAD_DIVIDE] = "num_div"
        m[KeyEvent.KEYCODE_NUMPAD_DOT] = "num_dot"
        m[KeyEvent.KEYCODE_NUM_LOCK] = "numlock"
        m[KeyEvent.KEYCODE_SCROLL_LOCK] = "scrlk"
        m[KeyEvent.KEYCODE_BREAK] = "pause"
        m[KeyEvent.KEYCODE_SYSRQ] = "prtsc"
        m
    }

    
    fun mapKeyCodeToId(keyCode: Int): String? {
        keyMap[keyCode]?.let { return it }
        if (keyCode in systemKeys || keyCode == KeyEvent.KEYCODE_UNKNOWN) return null
        return KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").lowercase()
    }

    private fun isHardwareKeyboardEvent(event: KeyEvent): Boolean {
        val dev = event.device ?: return event.keyCode !in systemKeys
        if (dev.isVirtual) return false
        if (dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC) return event.keyCode !in systemKeys

        return (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
            event.keyCode !in systemKeys && keyMap.containsKey(event.keyCode)
    }

    // Kode evdev Linux (dibaca Shizuku lewat getevent) -> keyCode Android.
    private val linuxToAndroid: Map<Int, Int> by lazy {
        val m = HashMap<Int, Int>()
        m[1] = KeyEvent.KEYCODE_ESCAPE
        val digits = intArrayOf(
            KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_0
        )
        for (i in 0 until 10) m[2 + i] = digits[i]
        m[12] = KeyEvent.KEYCODE_MINUS
        m[13] = KeyEvent.KEYCODE_EQUALS
        m[14] = KeyEvent.KEYCODE_DEL
        m[15] = KeyEvent.KEYCODE_TAB
        val row1 = intArrayOf(
            KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_T,
            KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_P
        )
        for (i in 0 until 10) m[16 + i] = row1[i]
        m[26] = KeyEvent.KEYCODE_LEFT_BRACKET
        m[27] = KeyEvent.KEYCODE_RIGHT_BRACKET
        m[28] = KeyEvent.KEYCODE_ENTER
        m[29] = KeyEvent.KEYCODE_CTRL_LEFT
        val row2 = intArrayOf(
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_G,
            KeyEvent.KEYCODE_H, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_L
        )
        for (i in 0 until 9) m[30 + i] = row2[i]
        m[39] = KeyEvent.KEYCODE_SEMICOLON
        m[40] = KeyEvent.KEYCODE_APOSTROPHE
        m[41] = KeyEvent.KEYCODE_GRAVE
        m[42] = KeyEvent.KEYCODE_SHIFT_LEFT
        m[43] = KeyEvent.KEYCODE_BACKSLASH
        val row3 = intArrayOf(
            KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V,
            KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_M
        )
        for (i in 0 until 7) m[44 + i] = row3[i]
        m[51] = KeyEvent.KEYCODE_COMMA
        m[52] = KeyEvent.KEYCODE_PERIOD
        m[53] = KeyEvent.KEYCODE_SLASH
        m[54] = KeyEvent.KEYCODE_SHIFT_RIGHT
        m[55] = KeyEvent.KEYCODE_NUMPAD_MULTIPLY
        m[56] = KeyEvent.KEYCODE_ALT_LEFT
        m[57] = KeyEvent.KEYCODE_SPACE
        m[58] = KeyEvent.KEYCODE_CAPS_LOCK
        val fkeys = intArrayOf(
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4, KeyEvent.KEYCODE_F5,
            KeyEvent.KEYCODE_F6, KeyEvent.KEYCODE_F7, KeyEvent.KEYCODE_F8, KeyEvent.KEYCODE_F9, KeyEvent.KEYCODE_F10
        )
        for (i in 0 until 10) m[59 + i] = fkeys[i]
        m[69] = KeyEvent.KEYCODE_NUM_LOCK
        m[70] = KeyEvent.KEYCODE_SCROLL_LOCK
        m[71] = KeyEvent.KEYCODE_NUMPAD_7
        m[72] = KeyEvent.KEYCODE_NUMPAD_8
        m[73] = KeyEvent.KEYCODE_NUMPAD_9
        m[74] = KeyEvent.KEYCODE_NUMPAD_SUBTRACT
        m[75] = KeyEvent.KEYCODE_NUMPAD_4
        m[76] = KeyEvent.KEYCODE_NUMPAD_5
        m[77] = KeyEvent.KEYCODE_NUMPAD_6
        m[78] = KeyEvent.KEYCODE_NUMPAD_ADD
        m[79] = KeyEvent.KEYCODE_NUMPAD_1
        m[80] = KeyEvent.KEYCODE_NUMPAD_2
        m[81] = KeyEvent.KEYCODE_NUMPAD_3
        m[82] = KeyEvent.KEYCODE_NUMPAD_0
        m[83] = KeyEvent.KEYCODE_NUMPAD_DOT
        m[87] = KeyEvent.KEYCODE_F11
        m[88] = KeyEvent.KEYCODE_F12
        m[96] = KeyEvent.KEYCODE_NUMPAD_ENTER
        m[97] = KeyEvent.KEYCODE_CTRL_RIGHT
        m[98] = KeyEvent.KEYCODE_NUMPAD_DIVIDE
        m[99] = KeyEvent.KEYCODE_SYSRQ
        m[100] = KeyEvent.KEYCODE_ALT_RIGHT
        m[102] = KeyEvent.KEYCODE_MOVE_HOME
        m[103] = KeyEvent.KEYCODE_DPAD_UP
        m[104] = KeyEvent.KEYCODE_PAGE_UP
        m[105] = KeyEvent.KEYCODE_DPAD_LEFT
        m[106] = KeyEvent.KEYCODE_DPAD_RIGHT
        m[107] = KeyEvent.KEYCODE_MOVE_END
        m[108] = KeyEvent.KEYCODE_DPAD_DOWN
        m[109] = KeyEvent.KEYCODE_PAGE_DOWN
        m[110] = KeyEvent.KEYCODE_INSERT
        m[111] = KeyEvent.KEYCODE_FORWARD_DEL
        m[119] = KeyEvent.KEYCODE_BREAK
        m[125] = KeyEvent.KEYCODE_META_LEFT
        m[126] = KeyEvent.KEYCODE_META_RIGHT
        m
    }

    fun onShizukuKey(linuxCode: Int, down: Boolean) {
        val androidCode = linuxToAndroid[linuxCode] ?: return
        handler.post {
            val id = mapKeyCodeToId(androidCode) ?: return@post
            if (down) {
                downCodes[androidCode] = id
                lastSeen[androidCode] = SystemClock.uptimeMillis()
            } else {
                downCodes.remove(androidCode)
                lastSeen.remove(androidCode)
            }
            publish()
        }
    }

    fun onKeyEvent(event: KeyEvent) {
        if (!isHardwareKeyboardEvent(event)) return
        val id = mapKeyCodeToId(event.keyCode) ?: return
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                downCodes[event.keyCode] = id
                lastSeen[event.keyCode] = SystemClock.uptimeMillis()
                keyDevice[event.keyCode] = event.deviceId
            }
            KeyEvent.ACTION_UP -> {
                downCodes.remove(event.keyCode)
                lastSeen.remove(event.keyCode)
                keyDevice.remove(event.keyCode)
            }
            else -> return
        }
        syncModifiers(event)
        publish()
    }

    
    private fun syncModifiers(event: KeyEvent) {
        val meta = event.metaState
        fun drop(ids: Set<String>) {
            val it = downCodes.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.value in ids && e.key != event.keyCode) { it.remove(); lastSeen.remove(e.key) }
            }
        }
        // meta flag mencakup sisi kiri DAN kanan sekaligus, jadi kalau flag-nya mati
        // berarti tidak ada sisi manapun yang seharusnya masih tertekan (jaga-jaga
        // kalau event ACTION_UP salah satu sisi hilang/tidak terkirim).
        if (meta and KeyEvent.META_SHIFT_ON == 0) drop(setOf("shift_l", "shift_r"))
        if (meta and KeyEvent.META_CTRL_ON == 0) drop(setOf("ctrl_l", "ctrl_r"))
        if (meta and KeyEvent.META_ALT_ON == 0) drop(setOf("alt_l", "alt_r"))
        if (meta and KeyEvent.META_META_ON == 0) drop(setOf("win_l", "win_r"))
    }

    private fun publish() {
        val specific = downCodes.values.toSet()
        val generic = specific.mapNotNull { genericOf[it] }
        _pressedKeys.value = specific + generic
    }

    
    private fun removeDeviceKeys(deviceId: Int) {
        val codes = keyDevice.entries.filter { it.value == deviceId }.map { it.key }
        if (codes.isEmpty()) return
        codes.forEach { downCodes.remove(it); lastSeen.remove(it); keyDevice.remove(it) }
        publish()
    }

    fun clear() {
        downCodes.clear()
        lastSeen.clear()
        keyDevice.clear()
        publish()
        heldMask = 0
        flashMask = 0
        publishMouse()
    }

    fun setServiceConnected(connected: Boolean) {
        _serviceConnected.value = connected
    }

    fun setPreciseMouseActive(active: Boolean) {
        handler.post {
            _preciseMouseActive.value = active
            if (!active) {
                heldMask = 0
                publishMouse()
            }
        }
    }

    fun onPreciseButton(code: Int, down: Boolean) {
        handler.post {
            val bit = maskFor(code)
            heldMask = if (down) heldMask or bit else heldMask and bit.inv()
            publishMouse()
        }
    }

    fun onPreciseScroll(delta: Int) {
        handler.post {
            _scroll.value = ScrollTick(++scrollSeq, SystemClock.uptimeMillis(), if (delta > 0) 1 else -1)
        }
    }

    fun flashMouse(mask: Int, durationMs: Long = 140L) {
        handler.post {
            flashMask = flashMask or mask
            publishMouse()
            handler.removeCallbacks(clearFlash)
            handler.postDelayed(clearFlash, durationMs.coerceAtLeast(90L))
        }
    }

    private var deviceListener: InputManager.InputDeviceListener? = null
    private var watchers = 0

    fun startDeviceWatch(context: Context) {
        watchers++
        if (deviceListener != null) { refreshDevices(); return }
        try {
            val im = context.applicationContext.getSystemService(Context.INPUT_SERVICE) as InputManager
            val l = object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) { refreshDevices() }
                override fun onInputDeviceRemoved(deviceId: Int) {
                    refreshDevices()
                    removeDeviceKeys(deviceId)
                    if (!_keyboardPresent.value) clear()
                }
                override fun onInputDeviceChanged(deviceId: Int) { refreshDevices() }
            }
            im.registerInputDeviceListener(l, handler)
            deviceListener = l
        } catch (_: Exception) {}
        refreshDevices()
    }

    fun stopDeviceWatch(context: Context) {
        watchers = (watchers - 1).coerceAtLeast(0)
        if (watchers > 0) return
        try {
            val im = context.applicationContext.getSystemService(Context.INPUT_SERVICE) as InputManager
            deviceListener?.let { im.unregisterInputDeviceListener(it) }
        } catch (_: Exception) {}
        deviceListener = null
    }

    fun refreshDevices() {
        var kb = false
        var ms = false
        try {
            for (id in InputDevice.getDeviceIds()) {
                val d = InputDevice.getDevice(id) ?: continue
                if (d.isVirtual) continue
                val src = d.sources
                if (d.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC &&
                    (src and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) kb = true
                if ((src and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) ms = true
            }
        } catch (_: Exception) {}
        _keyboardPresent.value = kb
        _mousePresent.value = ms
    }
}
