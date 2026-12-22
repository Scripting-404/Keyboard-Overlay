package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.content.SharedPreferences
import com.scripting404.keyboardoverlay.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

object AppPrefs {
    private const val PREF_NAME = "keyboard_overlay_prefs"
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _theme = MutableStateFlow(ThemePreset.AMOLED_RED)
    val theme: StateFlow<ThemePreset> = _theme.asStateFlow()

    private val _useCustomTheme = MutableStateFlow(false)
    val useCustomTheme: StateFlow<Boolean> = _useCustomTheme.asStateFlow()

    private val _customThemeColors = MutableStateFlow(
        ThemeColors(0xFFE8355E, 0xFFFF6B8B, 0xFF00E5FF, 0xFF000000, 0xFF101014)
    )
    val customThemeColors: StateFlow<ThemeColors> = _customThemeColors.asStateFlow()

    private val _virtualizer = MutableStateFlow(VirtualizerConfig())
    val virtualizer: StateFlow<VirtualizerConfig> = _virtualizer.asStateFlow()

    private val _virtOverlayActive = MutableStateFlow(false)
    val virtOverlayActive: StateFlow<Boolean> = _virtOverlayActive.asStateFlow()

    private val _languageTag = MutableStateFlow("")
    val languageTag: StateFlow<String> = _languageTag.asStateFlow()

    private val _linkvertiseProfile = MutableStateFlow(LinkvertiseProfile())
    val linkvertiseProfile: StateFlow<LinkvertiseProfile> = _linkvertiseProfile.asStateFlow()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        val tId = prefs.getString("theme_id", ThemePreset.AMOLED_RED.id)
        _theme.value = ThemePreset.entries.firstOrNull { it.id == tId } ?: ThemePreset.AMOLED_RED
        _useCustomTheme.value = prefs.getBoolean("theme_use_custom", false)
        _customThemeColors.value = ThemeColors(
            primaryHex = prefs.getLong("custom_primary", 0xFFE8355E),
            secondaryHex = prefs.getLong("custom_secondary", 0xFFFF6B8B),
            accentHex = prefs.getLong("custom_accent", 0xFF00E5FF),
            bgHex = prefs.getLong("custom_bg", 0xFF000000),
            surfaceHex = prefs.getLong("custom_surface", 0xFF101014)
        )

        val selectedRaw = prefs.getStringSet("virt_selected_keys", emptySet()) ?: emptySet()
        _virtualizer.value = VirtualizerConfig(
            mode = VirtualizerMode.entries.firstOrNull {
                it.name == prefs.getString("virt_mode", VirtualizerMode.BOTH.name)
            } ?: VirtualizerMode.BOTH,
            preset = KeyboardPreset.entries.firstOrNull {
                it.name == prefs.getString("virt_preset", KeyboardPreset.STANDARD.name)
            } ?: KeyboardPreset.STANDARD,
            mouseProfile = MouseProfile.entries.firstOrNull {
                it.name == prefs.getString("virt_mouse_profile", MouseProfile.STANDARD.name)
            } ?: MouseProfile.STANDARD,
            kbX = prefs.getInt("virt_kb_x", 24),
            kbY = prefs.getInt("virt_kb_y", 300),
            kbWidthDp = prefs.getInt("virt_kb_w", 380),
            kbHeightDp = prefs.getInt("virt_kb_h", 150),
            scale = prefs.getFloat("virt_scale", 1.0f),
            mouseX = prefs.getInt("virt_m_x", 360),
            mouseY = prefs.getInt("virt_m_y", 300),
            mouseSizeDp = prefs.getInt("virt_m_size", 110),
            opacity = prefs.getFloat("virt_opacity", 0.90f),
            locked = prefs.getBoolean("virt_locked", false),
            editState = OverlayEditState.LOCKED,
            clickAnimation = ClickAnimation.entries.firstOrNull {
                it.name == prefs.getString("virt_click_anim", ClickAnimation.FLASH.name)
            } ?: ClickAnimation.FLASH,
            clickAnimDurationMs = prefs.getInt("virt_click_anim_ms", 160).coerceIn(60, 800),
            keyboardAnimation = KeyboardAnimation.entries.firstOrNull {
                it.name == prefs.getString("virt_key_anim", KeyboardAnimation.INSTANT.name)
            } ?: KeyboardAnimation.INSTANT,
            keyAnimDurationMs = prefs.getInt("virt_key_anim_ms", 90).coerceIn(30, 600),
            useShizukuMouse = prefs.getBoolean("virt_use_shizuku", false),
            customCodeJson = prefs.getString("virt_code", VirtualizerConfig.DEFAULT_STANDARD_JSON)
                ?: VirtualizerConfig.DEFAULT_STANDARD_JSON,
            selectedKeyIds = selectedRaw.toSet(),
            idleColorHex = prefs.getLong("virt_idle_col", 0xB80E1238),
            clickColorHex = prefs.getLong("virt_click_col", 0xFFE8355E)
        )

        _languageTag.value = prefs.getString("lang_tag", "") ?: ""

        _linkvertiseProfile.value = LinkvertiseProfile(
            name = prefs.getString("lv_name", "Scripting404") ?: "Scripting404",
            followers = prefs.getInt("lv_followers", 0),
            avatarColorName = prefs.getString("lv_avatar_color", "AMBER") ?: "AMBER",
            fetchedAtEpochMs = prefs.getLong("lv_fetched_at", 0L),
            isLive = false
        )
        refreshLinkvertiseProfile()
    }

    fun isOnboarded(): Boolean = prefs.getBoolean("onboarded", false)

    fun setOnboarded() {
        prefs.edit().putBoolean("onboarded", true).apply()
    }

    fun setTheme(preset: ThemePreset) {
        _theme.value = preset
        _useCustomTheme.value = false
        prefs.edit().putString("theme_id", preset.id).putBoolean("theme_use_custom", false).apply()
    }

    fun selectCustomTheme() {
        _useCustomTheme.value = true
        prefs.edit().putBoolean("theme_use_custom", true).apply()
    }

    fun setCustomThemeColors(primary: Long, secondary: Long, accent: Long, bg: Long, surface: Long) {
        _customThemeColors.value = ThemeColors(primary, secondary, accent, bg, surface)
        _useCustomTheme.value = true
        prefs.edit()
            .putLong("custom_primary", primary)
            .putLong("custom_secondary", secondary)
            .putLong("custom_accent", accent)
            .putLong("custom_bg", bg)
            .putLong("custom_surface", surface)
            .putBoolean("theme_use_custom", true)
            .apply()
    }

    fun updateVirtualizer(config: VirtualizerConfig) {
        _virtualizer.value = config
        prefs.edit()
            .putString("virt_mode", config.mode.name)
            .putString("virt_preset", config.preset.name)
            .putString("virt_mouse_profile", config.mouseProfile.name)
            .putInt("virt_kb_x", config.kbX)
            .putInt("virt_kb_y", config.kbY)
            .putInt("virt_kb_w", config.kbWidthDp)
            .putInt("virt_kb_h", config.kbHeightDp)
            .putFloat("virt_scale", config.scale)
            .putInt("virt_m_x", config.mouseX)
            .putInt("virt_m_y", config.mouseY)
            .putInt("virt_m_size", config.mouseSizeDp)
            .putFloat("virt_opacity", config.opacity)
            .putBoolean("virt_locked", config.locked)
            .putString("virt_click_anim", config.clickAnimation.name)
            .putInt("virt_click_anim_ms", config.clickAnimDurationMs)
            .putString("virt_key_anim", config.keyboardAnimation.name)
            .putInt("virt_key_anim_ms", config.keyAnimDurationMs)
            .putBoolean("virt_use_shizuku", config.useShizukuMouse)
            .putString("virt_code", config.customCodeJson)
            .putStringSet("virt_selected_keys", config.selectedKeyIds)
            .putLong("virt_idle_col", config.idleColorHex)
            .putLong("virt_click_col", config.clickColorHex)
            .apply()
    }

    fun setOverlayEditState(state: OverlayEditState) {
        _virtualizer.value = _virtualizer.value.copy(editState = state)
    }

    fun saveAndLockVirtualizer(kbX: Int, kbY: Int, scale: Float, mouseX: Int, mouseY: Int, mouseSizeDp: Int) {
        val cur = _virtualizer.value.copy(
            kbX = kbX, kbY = kbY, scale = scale.coerceIn(VirtualizerConfig.SCALE_MIN, VirtualizerConfig.SCALE_MAX),
            mouseX = mouseX, mouseY = mouseY, mouseSizeDp = mouseSizeDp,
            locked = true, editState = OverlayEditState.LOCKED
        )
        updateVirtualizer(cur)
    }

    fun setLanguageTag(tag: String) {
        _languageTag.value = tag
        prefs.edit().putString("lang_tag", tag).apply()
    }

    fun setVirtOverlayActive(active: Boolean) { _virtOverlayActive.value = active }

    fun refreshLinkvertiseProfile() {
        scope.launch {
            val fresh = LinkvertiseFetcher.fetch()
            if (fresh != null) {
                _linkvertiseProfile.value = fresh
                prefs.edit()
                    .putString("lv_name", fresh.name)
                    .putInt("lv_followers", fresh.followers)
                    .putString("lv_avatar_color", fresh.avatarColorName)
                    .putLong("lv_fetched_at", fresh.fetchedAtEpochMs)
                    .apply()
            }
        }
    }

    fun parseKeysFromJson(jsonStr: String, selectedIds: Set<String> = emptySet()): List<CustomKeySpec> {
        return try {
            val root = JSONObject(jsonStr)
            val arr: JSONArray = root.optJSONArray("keys") ?: return emptyList()
            val out = mutableListOf<CustomKeySpec>()
            val sideOverride = HashMap<Int, String>()
            for (base in listOf("shift", "ctrl", "alt", "win")) {
                val idx = (0 until arr.length()).filter { arr.getJSONObject(it).optString("id", "") == base }
                if (idx.size >= 2) {
                    val sorted = idx.sortedBy { arr.getJSONObject(it).optDouble("x", it.toDouble()) }
                    sideOverride[sorted.first()] = base + "_l"
                    sideOverride[sorted.last()] = base + "_r"
                }
            }
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val originalId = o.optString("id", "k$i")
                val id = sideOverride[i] ?: originalId
                out.add(
                    CustomKeySpec(
                        id = id,
                        label = o.optString("label", id.uppercase()),
                        x = o.optDouble("x", i.toDouble()).toFloat(),
                        y = o.optDouble("y", 0.0).toFloat(),
                        w = o.optDouble("w", 1.0).toFloat(),
                        h = o.optDouble("h", 1.0).toFloat(),
                        idleColorHex = parseHexColor(o.optString("idle", "#CC121647"), 0xCC121647),
                        activeColorHex = parseHexColor(o.optString("active", "#FFE8355E"), 0xFFE8355E),
                        borderColorHex = parseHexColor(o.optString("border", "#FFFFFFFF"), 0xFFFFFFFF),
                        textColorHex = parseHexColor(o.optString("text", "#FFFFFFFF"), 0xFFFFFFFF),
                        selected = selectedIds.contains(id) || selectedIds.contains(originalId)
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseHexColor(hex: String, fallback: Long): Long {
        return try {
            val clean = hex.trim().removePrefix("#")
            when (clean.length) {
                6 -> ("FF$clean").toLong(16)
                8 -> clean.toLong(16)
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }
}
