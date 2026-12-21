package com.scripting404.keyboardoverlay.model

import org.json.JSONArray
import org.json.JSONObject

object KeyboardLayouts {
    private const val IDLE = "#CC121647"
    private const val ACTIVE = "#FFE8355E"
    private const val MOD_IDLE = "#CC16302B"
    private const val MOD_ACTIVE = "#FF00FFA3"
    private const val MOVE_ACTIVE = "#FF00E5FF"
    private const val BORDER = "#FFFFFFFF"

    private class K(
        val id: String,
        val label: String,
        val x: Float,
        val y: Float,
        val w: Float = 0.95f,
        val h: Float = 0.95f,
        val idle: String = IDLE,
        val active: String = ACTIVE
    )

    private fun mod(id: String, label: String, x: Float, y: Float, w: Float) =
        K(id, label, x, y, w, 0.95f, MOD_IDLE, MOD_ACTIVE)

    private fun move(id: String, label: String, x: Float, y: Float) =
        K(id, label, x, y, 0.95f, 0.95f, IDLE, MOVE_ACTIVE)

    private fun toJson(name: String, slant: Double, keys: List<K>): String {
        val arr = JSONArray()
        for (k in keys) {
            arr.put(
                JSONObject()
                    .put("id", k.id)
                    .put("label", k.label)
                    .put("x", round2(k.x))
                    .put("y", round2(k.y))
                    .put("w", round2(k.w))
                    .put("h", round2(k.h))
                    .put("idle", k.idle)
                    .put("active", k.active)
                    .put("border", BORDER)
            )
        }
        return JSONObject()
            .put("name", name)
            .put("slant", slant)
            .put("keys", arr)
            .toString(2)
    }

    private fun round2(v: Float): Double = Math.round(v * 100.0) / 100.0

    
    private fun row(out: MutableList<K>, y: Float, startX: Float, chars: String, active: String = ACTIVE) {
        var x = startX
        for (c in chars) {
            val id = c.toString()
            out.add(K(id, id.uppercase(), x, y, active = active))
            x += 1.02f
        }
    }

    fun standard(): String {
        val keys = mutableListOf<K>()

        // --- Baris fungsi: ESC, F1-F12, PRTSC/SCRLK/PAUSE ---
        keys.add(K("esc", "ESC", 0f, 0f, 0.95f, 0.8f))
        var fx = 2.05f
        for (i in 1..4) { keys.add(K("f$i", "F$i", fx, 0f, 0.95f, 0.8f)); fx += 1.02f }
        fx += 0.5f
        for (i in 5..8) { keys.add(K("f$i", "F$i", fx, 0f, 0.95f, 0.8f)); fx += 1.02f }
        fx += 0.5f
        for (i in 9..12) { keys.add(K("f$i", "F$i", fx, 0f, 0.95f, 0.8f)); fx += 1.02f }
        fx += 0.5f
        keys.add(K("prtsc", "PRT", fx, 0f, 0.95f, 0.8f)); fx += 1.02f
        keys.add(K("scrlk", "SCR", fx, 0f, 0.95f, 0.8f)); fx += 1.02f
        keys.add(K("pause", "PAU", fx, 0f, 0.95f, 0.8f))

        // --- Blok alfanumerik utama (digeser ke bawah untuk beri ruang baris fungsi) ---
        val yOff = 1.3f

        keys.add(K("tilde", "~", 0f, yOff))
        var x = 1.02f
        for (c in "1234567890") {
            keys.add(K(c.toString(), c.toString(), x, yOff)); x += 1.02f
        }
        keys.add(K("minus", "-", x, yOff)); x += 1.02f
        keys.add(K("equals", "=", x, yOff)); x += 1.02f
        keys.add(mod("bksp", "BKSP", x, yOff, 1.6f))

        keys.add(mod("tab", "TAB", 0f, 1.04f + yOff, 1.4f))
        row(keys, 1.04f + yOff, 1.47f, "qwertyuiop")
        x = 1.47f + 10 * 1.02f
        keys.add(K("lbracket", "[", x, 1.04f + yOff)); x += 1.02f
        keys.add(K("rbracket", "]", x, 1.04f + yOff)); x += 1.02f
        keys.add(K("backslash", "\\", x, 1.04f + yOff, 1.2f))

        keys.add(mod("caps", "CAPS", 0f, 2.08f + yOff, 1.7f))
        row(keys, 2.08f + yOff, 1.77f, "asdfghjkl")
        x = 1.77f + 9 * 1.02f
        keys.add(K("semicolon", ";", x, 2.08f + yOff)); x += 1.02f
        keys.add(K("quote", "'", x, 2.08f + yOff)); x += 1.02f
        keys.add(mod("enter", "ENTER", x, 2.08f + yOff, 1.9f))

        keys.add(mod("shift_l", "SHIFT", 0f, 3.12f + yOff, 2.2f))
        row(keys, 3.12f + yOff, 2.27f, "zxcvbnm")
        x = 2.27f + 7 * 1.02f
        keys.add(K("comma", ",", x, 3.12f + yOff)); x += 1.02f
        keys.add(K("dot", ".", x, 3.12f + yOff)); x += 1.02f
        keys.add(K("slash", "/", x, 3.12f + yOff)); x += 1.02f
        keys.add(mod("shift_r", "SHIFT", x, 3.12f + yOff, 1.6f))

        keys.add(mod("ctrl_l", "CTRL", 0f, 4.16f + yOff, 1.4f))
        keys.add(mod("win", "WIN", 1.47f, 4.16f + yOff, 1.2f))
        keys.add(mod("alt_l", "ALT", 2.74f, 4.16f + yOff, 1.2f))
        keys.add(mod("space", "", 4.01f, 4.16f + yOff, 6.0f))
        keys.add(mod("alt_r", "ALT", 10.08f, 4.16f + yOff, 1.2f))
        keys.add(mod("ctrl_r", "CTRL", 11.35f, 4.16f + yOff, 1.4f))

        // --- Klaster navigasi: Insert/Home/PageUp di atas, Delete/End/PageDown di bawah ---
        val navX = 16.2f
        keys.add(move("ins", "INS", navX, yOff))
        keys.add(move("home", "HOME", navX + 1.02f, yOff))
        keys.add(move("pgup", "PGUP", navX + 2.04f, yOff))
        keys.add(move("del", "DEL", navX, 1.04f + yOff))
        keys.add(move("end", "END", navX + 1.02f, 1.04f + yOff))
        keys.add(move("pgdn", "PGDN", navX + 2.04f, 1.04f + yOff))

        // --- Klaster panah ---
        val arrowX = navX + 3.6f
        keys.add(move("up", "▲", arrowX + 1.02f, 3.12f + yOff))
        keys.add(move("left", "◀", arrowX, 4.16f + yOff))
        keys.add(move("down", "▼", arrowX + 1.02f, 4.16f + yOff))
        keys.add(move("right", "▶", arrowX + 2.04f, 4.16f + yOff))

        // --- Numpad lengkap ---
        val numX = arrowX + 3.6f
        keys.add(mod("numlock", "NUM", numX, yOff, 0.95f))
        keys.add(K("num_div", "/", numX + 1.02f, yOff))
        keys.add(K("num_mul", "*", numX + 2.04f, yOff))
        keys.add(K("num_sub", "-", numX + 3.06f, yOff))

        keys.add(K("num7", "7", numX, 1.04f + yOff))
        keys.add(K("num8", "8", numX + 1.02f, 1.04f + yOff))
        keys.add(K("num9", "9", numX + 2.04f, 1.04f + yOff))
        keys.add(K("num_add", "+", numX + 3.06f, 1.04f + yOff))

        keys.add(K("num4", "4", numX, 2.08f + yOff))
        keys.add(K("num5", "5", numX + 1.02f, 2.08f + yOff))
        keys.add(K("num6", "6", numX + 2.04f, 2.08f + yOff))

        keys.add(K("num1", "1", numX, 3.12f + yOff))
        keys.add(K("num2", "2", numX + 1.02f, 3.12f + yOff))
        keys.add(K("num3", "3", numX + 2.04f, 3.12f + yOff))
        // tombol enter numpad: tinggi 2 baris, meniru keyboard fisik
        keys.add(K("enter", "ENTER", numX + 3.06f, 2.08f + yOff, 0.95f, 1.99f, MOD_IDLE, MOD_ACTIVE))

        keys.add(mod("num0", "0", numX, 4.16f + yOff, 2.0f))
        keys.add(K("num_dot", ".", numX + 2.04f, 4.16f + yOff))

        return toJson("Standar Lengkap", 0.20, keys)
    }

    fun gaming(): String {
        val keys = mutableListOf<K>()
        keys.add(K("esc", "ESC", 0f, 0f))
        row(keys, 0f, 1.02f, "12345")
        keys.add(mod("tab", "TAB", 0f, 1.04f, 1.05f))
        keys.add(K("q", "Q", 1.12f, 1.04f))
        keys.add(move("w", "W", 2.14f, 1.04f))
        keys.add(K("e", "E", 3.16f, 1.04f))
        keys.add(K("r", "R", 4.18f, 1.04f))
        keys.add(K("t", "T", 5.20f, 1.04f))
        keys.add(mod("caps", "CAPS", 0f, 2.08f, 1.2f))
        keys.add(move("a", "A", 1.27f, 2.08f))
        keys.add(move("s", "S", 2.29f, 2.08f))
        keys.add(move("d", "D", 3.31f, 2.08f))
        keys.add(K("f", "F", 4.33f, 2.08f))
        keys.add(K("g", "G", 5.35f, 2.08f))
        keys.add(mod("shift", "SHIFT", 0f, 3.12f, 1.5f))
        keys.add(K("z", "Z", 1.57f, 3.12f))
        keys.add(K("x", "X", 2.59f, 3.12f))
        keys.add(K("c", "C", 3.61f, 3.12f))
        keys.add(K("v", "V", 4.63f, 3.12f))
        keys.add(K("b", "B", 5.65f, 3.12f))
        keys.add(mod("ctrl", "CTRL", 0f, 4.16f, 1.2f))
        keys.add(mod("alt", "ALT", 1.27f, 4.16f, 1.1f))
        keys.add(mod("space", "", 2.44f, 4.16f, 3.7f))
        keys.add(move("up", "▲", 7.3f, 3.12f))
        keys.add(move("left", "◀", 6.28f, 4.16f))
        keys.add(move("down", "▼", 7.3f, 4.16f))
        keys.add(move("right", "▶", 8.32f, 4.16f))
        return toJson("Gaming WASD", 0.24, keys)
    }

    fun compact(): String {
        val keys = mutableListOf<K>()
        keys.add(K("q", "Q", 0.5f, 0f))
        keys.add(move("w", "W", 1.52f, 0f))
        keys.add(K("e", "E", 2.54f, 0f))
        keys.add(K("r", "R", 3.56f, 0f))
        keys.add(move("a", "A", 0.0f, 1.04f))
        keys.add(move("s", "S", 1.02f, 1.04f))
        keys.add(move("d", "D", 2.04f, 1.04f))
        keys.add(K("f", "F", 3.06f, 1.04f))
        keys.add(mod("shift", "SHIFT", 0f, 2.08f, 1.5f))
        keys.add(mod("ctrl", "CTRL", 1.57f, 2.08f, 1.2f))
        keys.add(mod("space", "", 2.84f, 2.08f, 1.8f))
        return toJson("Ringkas", 0.20, keys)
    }

    fun macro(): String {
        val keys = mutableListOf<K>()

        val ids = listOf("f1", "f2", "f3", "f4", "f5", "f6")
        for ((i, id) in ids.withIndex()) {
            val col = i % 3
            val rowIdx = i / 3
            keys.add(K(id, id.uppercase(), col * 1.5f, rowIdx * 1.3f, 1.4f, 1.2f))
        }
        return toJson("Macro 2x3", 0.14, keys)
    }

    
    fun defaultSize(preset: KeyboardPreset): Pair<Int, Int> = when (preset) {
        // Layout "Standar Lengkap" sekarang 7 baris & ada numpad, jadi kotak
        // awalnya dibuat lebih lebar & tinggi (tetap bisa digeser/diubah
        // ukurannya lewat mode edit seperti biasa).
        KeyboardPreset.STANDARD -> 560 to 210
        KeyboardPreset.GAMING -> 270 to 150
        KeyboardPreset.COMPACT -> 190 to 100
        KeyboardPreset.MACRO -> 200 to 110
        KeyboardPreset.CUSTOM -> 330 to 170
    }
}
