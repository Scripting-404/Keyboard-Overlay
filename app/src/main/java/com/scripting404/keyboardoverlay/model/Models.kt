package com.scripting404.keyboardoverlay.model

data class ThemeColors(
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val bgHex: Long,
    val surfaceHex: Long
)

enum class ThemePreset(
    val id: String,
    val displayName: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val bgHex: Long,
    val surfaceHex: Long,
    val isRainbow: Boolean = false
) {
    AMOLED_RED("amoled_red", "AMOLED Crimson", 0xFFE8355E, 0xFFFF6B8B, 0xFF00E5FF, 0xFF000000, 0xFF101014),
    DARK("dark", "Dark Obsidian", 0xFF00E5FF, 0xFFB388FF, 0xFF00FFA3, 0xFF06080F, 0xFF111522),
    RAINBOW("rainbow", "Rainbow Neon", 0xFFFF3D81, 0xFF00E5FF, 0xFFFFEA00, 0xFF05050A, 0xFF141422, true),
    CYBERPUNK("cyberpunk", "Cyberpunk", 0xFFFF2A85, 0xFF00F0FF, 0xFFFCEE0A, 0xFF06040C, 0xFF150E24),
    AURORA("aurora", "Aurora Mint", 0xFF00FFA3, 0xFF00C2FF, 0xFF7B61FF, 0xFF040B0D, 0xFF0D1E22),
    SUNSET("sunset", "Sunset Gold", 0xFFFF7A18, 0xFFFF2E63, 0xFFFFD166, 0xFF0D070A, 0xFF1E1117),
    MONO("mono", "Monochrome", 0xFFFFFFFF, 0xFFB0BEC5, 0xFF78909C, 0xFF000000, 0xFF14161A);

    fun toColors(): ThemeColors = ThemeColors(primaryHex, secondaryHex, accentHex, bgHex, surfaceHex)
}

enum class VirtualizerMode(val label: String) {
    KEYBOARD_ONLY("Keyboard Only"),
    MOUSE_ONLY("Mouse Only"),
    BOTH("Both")
}

enum class KeyboardPreset(val label: String) {
    GAMING("Gaming (WASD)"),
    STANDARD("Standar Lengkap"),
    COMPACT("Ringkas"),
    MACRO("Macro Pad"),
    CUSTOM("Kode Kustom")
}

enum class MouseProfile(val label: String) {
    STANDARD("Mouse Standar"),
    GAMING("Mouse Gaming (Tombol Samping)")
}

enum class ClickAnimation(val label: String) {
    FLASH("Kilat Cepat"),
    RIPPLE("Riak Lingkaran"),
    PULSE("Denyut Membesar"),
    BOUNCE("Pantulan Skala"),
    CUSTOM("Kustom")
}

enum class KeyboardAnimation(val label: String) {
    INSTANT("Langsung"),
    FADE("Pudar Halus"),
    SCALE("Perbesar Tombol"),
    GLOW("Cahaya Neon"),
    CUSTOM("Kustom")
}

enum class OverlayEditState { LOCKED, EDITING }

enum class AppLanguage(val tag: String, val label: String) {
    SYSTEM("", "Ikuti Sistem"),
    ID("in", "Bahasa Indonesia"),
    EN("en", "English"),
    ES("es", "Español"),
    JA("ja", "日本語"),
    ZH("zh-CN", "中文"),
    PT("pt", "Português"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    RU("ru", "Русский"),
    KO("ko", "한국어"),
    VI("vi", "Tiếng Việt"),
    HI("hi", "हिन्दी"),
    AR("ar", "العربية"),
    TR("tr", "Türkçe"),
    IT("it", "Italiano")
}

data class CustomKeySpec(
    val id: String,
    val label: String,
    val x: Float,
    val y: Float,
    val w: Float = 1f,
    val h: Float = 1f,
    val idleColorHex: Long = 0xAA0C1026,
    val activeColorHex: Long = 0xFFE8355E,
    val borderColorHex: Long = 0xFFFFFFFF,
    val textColorHex: Long = 0xFFFFFFFF,
    val selected: Boolean = false
)

data class VirtualizerConfig(
    val mode: VirtualizerMode = VirtualizerMode.BOTH,
    val preset: KeyboardPreset = KeyboardPreset.STANDARD,
    val mouseProfile: MouseProfile = MouseProfile.STANDARD,
    val kbX: Int = 24,
    val kbY: Int = 300,
    val kbWidthDp: Int = 380,
    val kbHeightDp: Int = 150,
    val scale: Float = 1.0f,
    val mouseX: Int = 360,
    val mouseY: Int = 300,
    val mouseSizeDp: Int = 110,
    val slant: Float = 0.22f,
    val opacity: Float = 0.90f,
    val locked: Boolean = false,
    val editState: OverlayEditState = OverlayEditState.LOCKED,
    val clickAnimation: ClickAnimation = ClickAnimation.FLASH,
    val clickAnimDurationMs: Int = 160,
    val keyboardAnimation: KeyboardAnimation = KeyboardAnimation.INSTANT,
    val keyAnimDurationMs: Int = 90,
    val useShizukuMouse: Boolean = false,
    val customCodeJson: String = DEFAULT_STANDARD_JSON,
    val selectedKeyIds: Set<String> = emptySet(),
    val idleColorHex: Long = 0xB80E1238,
    val clickColorHex: Long = 0xFFE8355E
) {
    companion object {
        val DEFAULT_GAMING_JSON: String = KeyboardLayouts.gaming()
        val DEFAULT_STANDARD_JSON: String = KeyboardLayouts.standard()
        val DEFAULT_COMPACT_JSON: String = KeyboardLayouts.compact()
        val DEFAULT_MACRO_JSON: String = KeyboardLayouts.macro()

        const val SCALE_MIN = 0.45f
        const val SCALE_MAX = 3.0f
    }
}

data class LinkvertiseProfile(
    val name: String = "Scripting404",
    val followers: Int = 0,
    val avatarColorName: String = "AMBER",
    val fetchedAtEpochMs: Long = 0L,
    val isLive: Boolean = false
)
