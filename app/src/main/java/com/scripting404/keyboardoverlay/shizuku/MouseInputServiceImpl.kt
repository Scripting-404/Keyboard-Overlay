package com.scripting404.keyboardoverlay.shizuku

import android.os.Binder
import android.os.RemoteCallbackList
import java.io.BufferedReader
import java.io.InputStreamReader

class MouseInputServiceImpl : IMouseInputService.Stub() {

    private val callbacks = RemoteCallbackList<IMouseEventCallback>()
    @Volatile private var process: Process? = null
    @Volatile private var reading = false
    @Volatile private var destroyed = false
    @Volatile private var ownerUid = -1

    private val numericButton = Regex(":\\s+0001\\s+(011[0-6])\\s+(0000000[01])\\b")
    private val numericWheel = Regex(":\\s+0002\\s+(0008|0006)\\s+([0-9a-fA-F]{8})\\b")
    private val labelButton = Regex("\\b(BTN_LEFT|BTN_MOUSE|BTN_RIGHT|BTN_MIDDLE|BTN_SIDE|BTN_EXTRA|BTN_FORWARD|BTN_BACK)\\s+(DOWN|UP)\\b")
    private val numericKey = Regex(":\\s+0001\\s+([0-9a-fA-F]{4})\\s+(0000000[01])\\b")
    private val labelWheel = Regex("\\b(REL_WHEEL|REL_HWHEEL)\\s+([0-9a-fA-F]{8})\\b")

    init {
        Thread({ loop() }, "mouse-getevent").apply { isDaemon = true }.start()
    }

    private fun codeForHex(hex: String): Int = when (hex.lowercase()) {
        "0110" -> 1
        "0111" -> 2
        "0112" -> 3
        "0113", "0116" -> 4
        "0114", "0115" -> 5
        else -> 0
    }

    private fun codeForName(name: String): Int = when (name) {
        "BTN_LEFT", "BTN_MOUSE" -> 1
        "BTN_RIGHT" -> 2
        "BTN_MIDDLE" -> 3
        "BTN_SIDE", "BTN_BACK" -> 4
        "BTN_EXTRA", "BTN_FORWARD" -> 5
        else -> 0
    }

    private fun loop() {
        while (!destroyed) {
            try {
                val p = ProcessBuilder("sh", "-c", "exec getevent -t")
                    .redirectErrorStream(true)
                    .start()
                process = p
                reading = true
                val reader = BufferedReader(InputStreamReader(p.inputStream))
                while (!destroyed) {
                    val line = reader.readLine() ?: break
                    handleLine(line)
                }
            } catch (e: Exception) {
                if (!destroyed) broadcastError(e.message ?: "read_error")
            } finally {
                reading = false
                try { process?.destroy() } catch (_: Exception) {}
            }
            if (!destroyed) {
                try { Thread.sleep(1000) } catch (_: InterruptedException) { return }
            }
        }
    }

    private fun handleLine(line: String) {
        if (!line.contains("0001") && !line.contains("0002") &&
            !line.contains("BTN_") && !line.contains("REL_")
        ) return
        numericButton.find(line)?.let { m ->
            val code = codeForHex(m.groupValues[1])
            if (code != 0) broadcastButton(code, m.groupValues[2].endsWith("1"))
            return
        }
        labelButton.find(line)?.let { m ->
            val code = codeForName(m.groupValues[1])
            if (code != 0) broadcastButton(code, m.groupValues[2] == "DOWN")
            return
        }
        numericKey.find(line)?.let { m ->
            val code = m.groupValues[1].toInt(16)
            if (code in 1..0xFF) broadcastKey(code, m.groupValues[2].endsWith("1"))
            return
        }
        val wheel = numericWheel.find(line) ?: labelWheel.find(line)
        if (wheel != null) {
            val raw = wheel.groupValues[2].toLong(16).toInt()
            if (raw != 0) broadcastScroll(raw)
        }
    }

    private inline fun broadcast(block: (IMouseEventCallback) -> Unit) {
        val n = try { callbacks.beginBroadcast() } catch (_: Exception) { return }
        for (i in 0 until n) {
            try { block(callbacks.getBroadcastItem(i)) } catch (_: Exception) {}
        }
        callbacks.finishBroadcast()
    }

    private fun broadcastButton(code: Int, down: Boolean) = broadcast { it.onButton(code, down) }
    private fun broadcastScroll(delta: Int) = broadcast { it.onScroll(delta) }
    private fun broadcastError(message: String) = broadcast { it.onError(message) }
    private fun broadcastKey(code: Int, down: Boolean) = broadcast { it.onKey(code, down) }

    private fun isOwner(): Boolean {
        val uid = Binder.getCallingUid()
        if (ownerUid == -1) ownerUid = uid
        return ownerUid == uid
    }

    override fun registerCallback(callback: IMouseEventCallback?) {
        if (callback != null && isOwner()) callbacks.register(callback)
    }

    override fun unregisterCallback(callback: IMouseEventCallback?) {
        if (callback != null && isOwner()) callbacks.unregister(callback)
    }

    override fun isReading(): Boolean = reading

    override fun destroy() {
        destroyed = true
        reading = false
        try { process?.destroy() } catch (_: Exception) {}
        try { callbacks.kill() } catch (_: Exception) {}
        System.exit(0)
    }
}
