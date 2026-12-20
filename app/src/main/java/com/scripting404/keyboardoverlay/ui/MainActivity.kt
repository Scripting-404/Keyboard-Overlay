package com.scripting404.keyboardoverlay.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.scripting404.keyboardoverlay.R
import com.scripting404.keyboardoverlay.data.AppPrefs
import com.scripting404.keyboardoverlay.model.*
import com.scripting404.keyboardoverlay.overlay.HardwareInputBus
import com.scripting404.keyboardoverlay.overlay.VirtualizerOverlayService
import com.scripting404.keyboardoverlay.ui.theme.KeyboardOverlayTheme

private const val LINKVERTISE_PROFILE_URL = "https://linkvertise.com/profile/6162729"
private const val LINKVERTISE_SUPPORT_URL = "https://link-hub.net/6162729/T8DMdRUhy3tY"
private const val GITHUB_REPO_URL = "https://github.com/Scripting-404/Keyboard-Overlay"

class MainActivity : AppCompatActivity() {

    private fun applyImmersiveFullscreen() {
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveFullscreen()
        setContent {
            val theme by AppPrefs.theme.collectAsState()
            val useCustom by AppPrefs.useCustomTheme.collectAsState()
            val customTheme by AppPrefs.customThemeColors.collectAsState()
            val activeColors = if (useCustom) customTheme else theme.toColors()
            KeyboardOverlayTheme(colors = activeColors) {
                KeyboardOverlayShell()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        HardwareInputBus.onKeyEvent(event)
        return super.dispatchKeyEvent(event)
    }
}

private enum class MainTab { HOME, SETTING }

@Composable
private fun KeyboardOverlayShell() {
    val theme by AppPrefs.theme.collectAsState()
    val useCustom by AppPrefs.useCustomTheme.collectAsState()
    val customTheme by AppPrefs.customThemeColors.collectAsState()
    val activeTheme = if (useCustom) customTheme else theme.toColors()
    var tab by remember { mutableStateOf(MainTab.HOME) }

    Scaffold(
        containerColor = Color(activeTheme.bgHex),
        bottomBar = {
            NavigationBar(containerColor = Color(activeTheme.surfaceHex)) {
                NavigationBarItem(
                    selected = tab == MainTab.HOME,
                    onClick = { tab = MainTab.HOME },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_home)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(activeTheme.bgHex),
                        selectedTextColor = Color(activeTheme.primaryHex),
                        indicatorColor = Color(activeTheme.primaryHex)
                    )
                )
                NavigationBarItem(
                    selected = tab == MainTab.SETTING,
                    onClick = { tab = MainTab.SETTING },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_setting)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(activeTheme.bgHex),
                        selectedTextColor = Color(activeTheme.primaryHex),
                        indicatorColor = Color(activeTheme.primaryHex)
                    )
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                MainTab.HOME -> HomeScreen(activeTheme)
                MainTab.SETTING -> SettingScreen(activeTheme)
            }
        }
    }
}

@Composable
private fun SectionCard(surface: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun HomeScreen(theme: ThemeColors) {
    val ctx = LocalContext.current
    val accent = Color(theme.primaryHex)
    val surface = Color(theme.surfaceHex)
    val cfg by AppPrefs.virtualizer.collectAsState()
    val overlayActive by AppPrefs.virtOverlayActive.collectAsState()
    val kbPresent by HardwareInputBus.keyboardPresent.collectAsState()
    val msPresent by HardwareInputBus.mousePresent.collectAsState()
    val preciseActive by HardwareInputBus.preciseMouseActive.collectAsState()

    var hasOverlayPerm by remember { mutableStateOf(PermissionHelper.hasOverlay(ctx)) }
    var hasNotifPerm by remember { mutableStateOf(PermissionHelper.hasNotifications(ctx)) }
    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityEnabled(ctx)) }

    val overlayPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hasOverlayPerm = PermissionHelper.hasOverlay(ctx)
    }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasNotifPerm = PermissionHelper.hasNotifications(ctx)
    }

    LaunchedEffect(Unit) {
        hasOverlayPerm = PermissionHelper.hasOverlay(ctx)
        hasNotifPerm = PermissionHelper.hasNotifications(ctx)
        hasAccessibility = PermissionHelper.isAccessibilityEnabled(ctx)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            stringResource(R.string.app_name),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        SectionCard(surface) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_status_title), fontWeight = FontWeight.Bold, color = Color.White)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (overlayActive) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (overlayActive) stringResource(R.string.home_overlay_active) else stringResource(R.string.home_overlay_inactive),
                        color = if (overlayActive) accent else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }
            }
            Button(
                onClick = {
                    if (overlayActive) {
                        VirtualizerOverlayService.stop(ctx)
                    } else if (hasOverlayPerm) {
                        VirtualizerOverlayService.start(ctx)
                    } else {
                        overlayPermLauncher.launch(
                            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (overlayActive) stringResource(R.string.home_stop_overlay) else stringResource(R.string.home_start_overlay))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusPill("Keyboard", kbPresent, accent)
                StatusPill("Mouse", msPresent, accent)
                StatusPill("Shizuku", preciseActive, accent)
            }
        }

        if (!hasOverlayPerm || !hasNotifPerm || !hasAccessibility) {
            SectionCard(surface) {
                Text("Izin Diperlukan", fontWeight = FontWeight.Bold, color = Color.White)
                if (!hasOverlayPerm) {
                    PermissionRow(stringResource(R.string.grant_overlay), accent) {
                        overlayPermLauncher.launch(
                            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                        )
                    }
                }
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(stringResource(R.string.grant_notifications), accent) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (!hasAccessibility) {
                    PermissionRow(stringResource(R.string.grant_accessibility), accent) {
                        PermissionHelper.openAccessibilitySettings(ctx)
                    }
                }
            }
        }

        SectionCard(surface) {
            Text("Mode Overlay", fontWeight = FontWeight.Bold, color = Color.White)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = cfg.mode == VirtualizerMode.KEYBOARD_ONLY,
                    onClick = { AppPrefs.updateVirtualizer(cfg.copy(mode = VirtualizerMode.KEYBOARD_ONLY)) },
                    label = { Text(stringResource(R.string.mode_keyboard), fontSize = 11.sp) }
                )
                FilterChip(
                    selected = cfg.mode == VirtualizerMode.MOUSE_ONLY,
                    onClick = { AppPrefs.updateVirtualizer(cfg.copy(mode = VirtualizerMode.MOUSE_ONLY)) },
                    label = { Text(stringResource(R.string.mode_mouse), fontSize = 11.sp) }
                )
                FilterChip(
                    selected = cfg.mode == VirtualizerMode.BOTH,
                    onClick = { AppPrefs.updateVirtualizer(cfg.copy(mode = VirtualizerMode.BOTH)) },
                    label = { Text(stringResource(R.string.mode_both), fontSize = 11.sp) }
                )
            }
            Text(
                "Setelah overlay aktif, gunakan notifikasi: Set untuk geser & ubah ukuran, Save untuk menyimpan & mengunci, Exit untuk menghentikan.",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, active: Boolean, accent: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (active) accent else Color.White.copy(alpha = 0.3f))
        )
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun PermissionRow(label: String, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
        Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
            Text("Buka", fontSize = 12.sp)
        }
    }
}

@Composable
private fun SettingScreen(theme: ThemeColors) {
    val ctx = LocalContext.current
    val accent = Color(theme.primaryHex)
    val surface = Color(theme.surfaceHex)
    val cfg by AppPrefs.virtualizer.collectAsState()
    var codeText by remember(cfg.customCodeJson) { mutableStateOf(cfg.customCodeJson) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.tab_setting), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)

        SectionCard(surface) {
            Text("Preset Keyboard", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyboardPreset.entries.forEach { p ->
                    FilterChip(
                        selected = cfg.preset == p,
                        onClick = {
                            val (w, h) = KeyboardLayouts.defaultSize(p)
                            val json = when (p) {
                                KeyboardPreset.GAMING -> VirtualizerConfig.DEFAULT_GAMING_JSON
                                KeyboardPreset.STANDARD -> VirtualizerConfig.DEFAULT_STANDARD_JSON
                                KeyboardPreset.COMPACT -> VirtualizerConfig.DEFAULT_COMPACT_JSON
                                KeyboardPreset.MACRO -> VirtualizerConfig.DEFAULT_MACRO_JSON
                                KeyboardPreset.CUSTOM -> cfg.customCodeJson
                            }
                            AppPrefs.updateVirtualizer(cfg.copy(preset = p, customCodeJson = json, kbWidthDp = w, kbHeightDp = h))
                        },
                        label = { Text(p.label, fontSize = 10.sp) }
                    )
                }
            }

            Text("Jenis Mouse", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MouseProfile.entries.forEach { mp ->
                    FilterChip(
                        selected = cfg.mouseProfile == mp,
                        onClick = { AppPrefs.updateVirtualizer(cfg.copy(mouseProfile = mp)) },
                        label = { Text(mp.label, fontSize = 11.sp) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Gunakan Shizuku (akurasi klik mouse penuh)", fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
                Switch(
                    checked = cfg.useShizukuMouse,
                    onCheckedChange = { AppPrefs.updateVirtualizer(cfg.copy(useShizukuMouse = it)) }
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Kunci & Tembus Sentuh", fontSize = 12.sp, color = Color.White)
                Switch(
                    checked = cfg.locked,
                    onCheckedChange = {
                        AppPrefs.updateVirtualizer(cfg.copy(locked = it))
                        AppPrefs.setOverlayEditState(if (it) OverlayEditState.LOCKED else OverlayEditState.EDITING)
                    }
                )
            }

            Text("Opacity: ${(cfg.opacity * 100).toInt()}%", color = accent, fontSize = 12.sp)
            Slider(value = cfg.opacity, onValueChange = { AppPrefs.updateVirtualizer(cfg.copy(opacity = it)) }, valueRange = 0.3f..1f)

            Text("Skala: ${"%.2f".format(cfg.scale)}x", color = accent, fontSize = 12.sp)
            Slider(
                value = cfg.scale,
                onValueChange = { AppPrefs.updateVirtualizer(cfg.copy(scale = it)) },
                valueRange = VirtualizerConfig.SCALE_MIN..VirtualizerConfig.SCALE_MAX
            )
        }

        SectionCard(surface) {
            Text("Animasi Klik Mouse", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClickAnimation.entries.forEach { ca ->
                    FilterChip(
                        selected = cfg.clickAnimation == ca,
                        onClick = { AppPrefs.updateVirtualizer(cfg.copy(clickAnimation = ca)) },
                        label = { Text(ca.label, fontSize = 10.sp) }
                    )
                }
            }
            Text("Durasi: ${cfg.clickAnimDurationMs} ms", color = accent, fontSize = 12.sp)
            Slider(
                value = cfg.clickAnimDurationMs.toFloat(),
                onValueChange = { AppPrefs.updateVirtualizer(cfg.copy(clickAnimDurationMs = it.toInt())) },
                valueRange = 60f..800f
            )

            Text("Animasi Tombol Keyboard", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyboardAnimation.entries.forEach { ka ->
                    FilterChip(
                        selected = cfg.keyboardAnimation == ka,
                        onClick = { AppPrefs.updateVirtualizer(cfg.copy(keyboardAnimation = ka)) },
                        label = { Text(ka.label, fontSize = 10.sp) }
                    )
                }
            }
            Text("Durasi: ${cfg.keyAnimDurationMs} ms", color = accent, fontSize = 12.sp)
            Slider(
                value = cfg.keyAnimDurationMs.toFloat(),
                onValueChange = { AppPrefs.updateVirtualizer(cfg.copy(keyAnimDurationMs = it.toInt())) },
                valueRange = 30f..600f
            )
        }

        SectionCard(surface) {
            Text(stringResource(R.string.code_editor), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = codeText,
                onValueChange = { codeText = it },
                modifier = Modifier.fillMaxWidth().height(180.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = Color.White)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { AppPrefs.updateVirtualizer(cfg.copy(preset = KeyboardPreset.CUSTOM, customCodeJson = codeText)) }, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                    Text(stringResource(R.string.apply_code), fontSize = 12.sp)
                }
                OutlinedButton(onClick = { codeText = VirtualizerConfig.DEFAULT_STANDARD_JSON }) {
                    Text(stringResource(R.string.reset_code), fontSize = 12.sp)
                }
            }
        }

        ThemeSection(theme, accent, surface)
        LanguageSection(accent, surface)
        InfoSupportSection(accent, surface)
    }
}

@Composable
private fun ThemeSection(theme: ThemeColors, accent: Color, surface: Color) {
    val currentPreset by AppPrefs.theme.collectAsState()
    val useCustom by AppPrefs.useCustomTheme.collectAsState()
    val customTheme by AppPrefs.customThemeColors.collectAsState()
    SectionCard(surface) {
        Text("Tema", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemePreset.entries.forEach { preset ->
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(preset.primaryHex), Color(preset.accentHex))))
                        .border(
                            width = if (!useCustom && currentPreset.id == preset.id) 3.dp else 0.dp,
                            color = Color.White,
                            shape = CircleShape
                        )
                        .clickable { AppPrefs.setTheme(preset) }
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(customTheme.primaryHex), Color(customTheme.accentHex))))
                    .border(width = if (useCustom) 3.dp else 0.dp, color = Color.White, shape = CircleShape)
                    .clickable { AppPrefs.selectCustomTheme() }
            ) {
                Text("+", color = Color.White, modifier = Modifier.align(Alignment.Center), fontWeight = FontWeight.Bold)
            }
        }
        if (useCustom) {
            ColorSliderRow("Primary", customTheme.primaryHex, accent) { v ->
                AppPrefs.setCustomThemeColors(v, customTheme.secondaryHex, customTheme.accentHex, customTheme.bgHex, customTheme.surfaceHex)
            }
            ColorSliderRow("Accent", customTheme.accentHex, accent) { v ->
                AppPrefs.setCustomThemeColors(customTheme.primaryHex, customTheme.secondaryHex, v, customTheme.bgHex, customTheme.surfaceHex)
            }
            ColorSliderRow("Background", customTheme.bgHex, accent) { v ->
                AppPrefs.setCustomThemeColors(customTheme.primaryHex, customTheme.secondaryHex, customTheme.accentHex, v, customTheme.surfaceHex)
            }
            ColorSliderRow("Surface", customTheme.surfaceHex, accent) { v ->
                AppPrefs.setCustomThemeColors(customTheme.primaryHex, customTheme.secondaryHex, customTheme.accentHex, customTheme.bgHex, v)
            }
        }
    }
}

@Composable
private fun ColorSliderRow(label: String, hex: Long, accent: Color, onChange: (Long) -> Unit) {
    val r = ((hex shr 16) and 0xFF).toInt()
    val g = ((hex shr 8) and 0xFF).toInt()
    val b = (hex and 0xFF).toInt()
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = Color.White)
            Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(hex)))
        }
        Slider(value = r.toFloat(), onValueChange = { onChange(0xFF000000 or ((it.toInt().toLong() shl 16)) or (g.toLong() shl 8) or b.toLong()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color.Red))
        Slider(value = g.toFloat(), onValueChange = { onChange(0xFF000000 or (r.toLong() shl 16) or ((it.toInt().toLong() shl 8)) or b.toLong()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color.Green))
        Slider(value = b.toFloat(), onValueChange = { onChange(0xFF000000 or (r.toLong() shl 16) or (g.toLong() shl 8) or it.toInt().toLong()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color(0xFF4499FF)))
    }
}

@Composable
private fun LanguageSection(accent: Color, surface: Color) {
    val ctx = LocalContext.current
    val currentTag by AppPrefs.languageTag.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val current = AppLanguage.entries.firstOrNull { it.tag == currentTag } ?: AppLanguage.SYSTEM

    SectionCard(surface) {
        Text(stringResource(R.string.language_label), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(current.label)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                AppLanguage.entries.forEach { lang ->
                    DropdownMenuItem(
                        text = { Text(lang.label) },
                        onClick = {
                            expanded = false
                            AppPrefs.setLanguageTag(lang.tag)
                            val locales = if (lang.tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                else LocaleListCompat.forLanguageTags(lang.tag)
                            AppCompatDelegate.setApplicationLocales(locales)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoSupportSection(accent: Color, surface: Color) {
    val ctx = LocalContext.current
    val profile by AppPrefs.linkvertiseProfile.collectAsState()

    SectionCard(surface) {
        Text(stringResource(R.string.info_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.info_app_desc), fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
        Text("Keyboard Overlay v1.0.0 · Scripting 404", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
        OutlinedButton(onClick = {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
        }) {
            Text("Repo GitHub", fontSize = 12.sp)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0E2A))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF6C4CF2), Color(0xFF2E9CF2), Color(0xFF14C8A0)),
                    )
                )
                .padding(1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0E2A), RoundedCornerShape(19.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.support_title), color = Color(0xFF8FD1FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (profile.avatarUrl.isNotEmpty()) {
                        AsyncImage(
                            model = profile.avatarUrl,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp).clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFF6C4CF2), Color(0xFF2E9CF2)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                profile.name.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                        }
                    }
                    Column {
                        Text(profile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${profile.followers} Followers",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                    }
                }
                Text(stringResource(R.string.support_card_desc), fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LINKVERTISE_SUPPORT_URL))) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6C4CF2))
                    ) {
                        Text("Support Link", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LINKVERTISE_PROFILE_URL))) }) {
                        Text("Profil", fontSize = 12.sp)
                    }
                    IconButton(onClick = { AppPrefs.refreshLinkvertiseProfile() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}
