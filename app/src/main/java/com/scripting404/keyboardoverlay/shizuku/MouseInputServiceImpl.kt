package com.scripting404.keyboardoverlay.shizuku

import android.os.RemoteCallbackList
import java.io.BufferedReader
import java.io.InputStreamReader

class MouseInputServiceImpl : IMouseInputService.Stub() {

    private val callbacks = RemoteCallbackList<IMouseEventCallback>()
    private var process: Process? = null
    private var readerThread: Thread? = null
    @Volatile private var reading = false

    private val btnRegex = Regex("(BTN_LEFT|BTN_RIGHT|BTN_MIDDLE|BTN_SIDE|BTN_EXTRA)\\s+(DOWN|UP)")
    private val wheelRegex = Regex("(REL_WHEEL|REL_HWHEEL)\\s+([0-9a-fA-F]{8})")

    init {
        start()
    }

    private fun codeFor(name: String): Int = when (name) {
        "BTN_LEFT" -> 1
        "BTN_RIGHT" -> 2
        "BTN_MIDDLE" -> 3
        "BTN_SIDE" -> 4
        "BTN_EXTRA" -> 5
        else -> 0
    }

    private fun start() {
        if (reading) return
        try {
            val p = ProcessBuilder("sh", "-c", "getevent -lt")
                .redirectErrorStream(true)
                .start()
            process = p
            reading = true
            val thread = Thread {
                try {
                    val reader = BufferedReader(InputStreamReader(p.inputStream))
                    while (reading) {
                        val line = reader.readLine() ?: break
                        handleLine(line)
                    }
                } catch (e: Exception) {
                    broadcastError(e.message ?: "read_error")
                } finally {
                    reading = false
                }
            }
            thread.isDaemon = true
            thread.start()
            readerThread = thread
        } catch (e: Exception) {
            broadcastError(e.message ?: "spawn_error")
        }
    }

    private fun handleLine(line: String) {
        val btnMatch = btnRegex.find(line)
        if (btnMatch != null) {
            val code = codeFor(btnMatch.groupValues[1])
            val down = btnMatch.groupValues[2] == "DOWN"
            if (code != 0) broadcastButton(code, down)
            return
        }
        val wheelMatch = wheelRegex.find(line)
        if (wheelMatch != null) {
            val raw = wheelMatch.groupValues[2].toLong(16).toInt()
            broadcastScroll(raw)
        }
    }

    private fun broadcastButton(code: Int, down: Boolean) {
        val n = callbacks.beginBroadcast()
        for (i in 0 until n) {
            try { callbacks.getBroadcastItem(i).onButton(code, down) } catch (_: Exception) {}
        }
        callbacks.finishBroadcast()
    }

    private fun broadcastScroll(delta: Int) {
        val n = callbacks.beginBroadcast()
        for (i in 0 until n) {
            try { callbacks.getBroadcastItem(i).onScroll(delta) } catch (_: Exception) {}
        }
        callbacks.finishBroadcast()
    }

    private fun broadcastError(message: String) {
        val n = callbacks.beginBroadcast()
        for (i in 0 until n) {
            try { callbacks.getBroadcastItem(i).onError(message) } catch (_: Exception) {}
        }
        callbacks.finishBroadcast()
    }

    override fun registerCallback(callback: IMouseEventCallback?) {
        if (callback != null) callbacks.register(callback)
    }

    override fun unregisterCallback(callback: IMouseEventCallback?) {
        if (callback != null) callbacks.unregister(callback)
    }

    override fun isReading(): Boolean = reading

    override fun destroy() {
        reading = false
        try { process?.destroy() } catch (_: Exception) {}
        callbacks.kill()
    }
}
