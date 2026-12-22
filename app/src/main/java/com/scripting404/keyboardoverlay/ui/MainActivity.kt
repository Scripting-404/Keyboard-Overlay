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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.scripting404.keyboardoverlay.BuildConfig
import com.scripting404.keyboardoverlay.R
import com.scripting404.keyboardoverlay.data.AppPrefs
import com.scripting404.keyboardoverlay.data.AppTranslator
import com.scripting404.keyboardoverlay.data.DeveloperMessenger
import com.scripting404.keyboardoverlay.data.LinkvertiseLogoFetcher
import com.scripting404.keyboardoverlay.data.SendResult
import com.scripting404.keyboardoverlay.model.*
import com.scripting404.keyboardoverlay.overlay.HardwareInputBus
import com.scripting404.keyboardoverlay.overlay.VirtualizerOverlayService
import com.scripting404.keyboardoverlay.ui.theme.KeyboardOverlayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LINKVERTISE_SUPPORT_URL = "https://link-hub.net/6162729/T8DMdRUhy3tY"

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

private enum class MainTab { HOME, SETUP, SETTING }

@Composable
private fun trs(id: Int): String {
    val base = stringResource(id)
    val tag by AppPrefs.languageTag.collectAsState()
    if (AppTranslator.staticSupportedTags.contains(tag)) return base
    var translated by remember(base, tag) { mutableStateOf(base) }
    LaunchedEffect(base, tag) {
        translated = AppTranslator.translate(base, tag)
    }
    return translated
}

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
                    label = { Text(trs(R.string.tab_home)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(activeTheme.bgHex),
                        selectedTextColor = Color(activeTheme.primaryHex),
                        indicatorColor = Color(activeTheme.primaryHex)
                    )
                )
                NavigationBarItem(
                    selected = tab == MainTab.SETUP,
                    onClick = { tab = MainTab.SETUP },
                    icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    label = { Text(trs(R.string.tab_setup)) },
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
                    label = { Text(trs(R.string.tab_setting)) },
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
                MainTab.SETUP -> SetupScreen(activeTheme)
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
            trs(R.string.app_name),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        SectionCard(surface) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(trs(R.string.home_status_title), fontWeight = FontWeight.Bold, color = Color.White)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (overlayActive) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (overlayActive) trs(R.string.home_overlay_active) else trs(R.string.home_overlay_inactive),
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
                Text(if (overlayActive) trs(R.string.home_stop_overlay) else trs(R.string.home_start_overlay))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusPill("Keyboard", kbPresent, accent)
                StatusPill("Mouse", msPresent, accent)
                StatusPill("Shizuku", preciseActive, accent)
            }
        }

        val needKeyInput = !preciseActive && !(BuildConfig.ACCESSIBILITY_FALLBACK && hasAccessibility)
        if (!hasOverlayPerm || !hasNotifPerm || needKeyInput) {
            SectionCard(surface) {
                Text("Izin Diperlukan", fontWeight = FontWeight.Bold, color = Color.White)
                if (!hasOverlayPerm) {
                    PermissionRow(trs(R.string.grant_overlay), accent) {
                        overlayPermLauncher.launch(
                            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                        )
                    }
                }
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(trs(R.string.grant_notifications), accent) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (needKeyInput) {
                    Text(
                        "Keyboard & mouse terbaca di semua aplikasi lewat Shizuku. Nyalakan Shizuku lalu aktifkan opsinya di tab Setting.",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                    if (BuildConfig.ACCESSIBILITY_FALLBACK) {
                        PermissionRow(trs(R.string.grant_accessibility), accent) {
                            PermissionHelper.openAccessibilitySettings(ctx)
                        }
                        PermissionRow("Sakelar aksesibilitas abu-abu? Buka Info Aplikasi, menu ⋮, pilih Izinkan pengaturan terbatas", accent) {
                            PermissionHelper.openAppDetails(ctx)
                        }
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
                    label = { Text(trs(R.string.mode_keyboard), fontSize = 11.sp) }
                )
                FilterChip(
                    selected = cfg.mode == VirtualizerMode.MOUSE_ONLY,
                    onClick = { AppPrefs.updateVirtualizer(cfg.copy(mode = VirtualizerMode.MOUSE_ONLY)) },
                    label = { Text(trs(R.string.mode_mouse), fontSize = 11.sp) }
                )
                FilterChip(
                    selected = cfg.mode == VirtualizerMode.BOTH,
                    onClick = { AppPrefs.updateVirtualizer(cfg.copy(mode = VirtualizerMode.BOTH)) },
                    label = { Text(trs(R.string.mode_both), fontSize = 11.sp) }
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
private fun SetupScreen(theme: ThemeColors) {
    val ctx = LocalContext.current
    val accent = Color(theme.primaryHex)
    val surface = Color(theme.surfaceHex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(trs(R.string.tab_setup), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)

        SectionCard(surface) {
            Text(trs(R.string.setup_install_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(trs(R.string.setup_install_1), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(trs(R.string.setup_install_2), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(trs(R.string.setup_install_3), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
        }

        SectionCard(surface) {
            Text(trs(R.string.setup_usage_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(trs(R.string.setup_usage_1), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(trs(R.string.setup_usage_2), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(trs(R.string.setup_usage_3), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(trs(R.string.setup_usage_4), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
        }

        SectionCard(surface) {
            Text(trs(R.string.setup_shizuku_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(trs(R.string.setup_shizuku_desc), fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"))) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(trs(R.string.setup_shizuku_playstore), fontSize = 12.sp) }
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rushiranpise/Shizuku-Next"))) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(trs(R.string.setup_shizuku_github), fontSize = 12.sp) }
        }

        SecuritySection(accent, surface)

        DeveloperFeedbackCard(accent, surface)
    }
}

@Composable
private fun DeveloperFeedbackCard(accent: Color, surface: Color) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    val sentMsg = trs(R.string.feedback_sent)
    val emptyMsg = trs(R.string.feedback_empty)
    val tooLongMsg = trs(R.string.feedback_too_long)
    val cooldownMsg = trs(R.string.feedback_cooldown)
    val dailyLimitMsg = trs(R.string.feedback_daily_limit)
    val duplicateMsg = trs(R.string.feedback_duplicate)
    val networkErrorMsg = trs(R.string.feedback_network_error)

    SectionCard(surface) {
        Text(trs(R.string.feedback_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= 500) text = it },
            placeholder = { Text(trs(R.string.feedback_hint), fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth().height(110.dp)
        )
        Text("${text.length}/500", fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f))
        Button(
            onClick = {
                sending = true
                statusMsg = null
                scope.launch {
                    val result = DeveloperMessenger.sendFeedback(text)
                    isError = result != SendResult.SENT
                    statusMsg = when (result) {
                        SendResult.SENT -> { text = ""; sentMsg }
                        SendResult.EMPTY -> emptyMsg
                        SendResult.TOO_LONG -> tooLongMsg
                        SendResult.COOLDOWN -> cooldownMsg
                        SendResult.DAILY_LIMIT -> dailyLimitMsg
                        SendResult.DUPLICATE -> duplicateMsg
                        SendResult.NETWORK_ERROR -> networkErrorMsg
                    }
                    sending = false
                }
            },
            enabled = !sending,
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(trs(R.string.feedback_send), fontSize = 13.sp)
        }
        statusMsg?.let {
            Text(it, fontSize = 11.sp, color = if (isError) Color(0xFFFF8A80) else accent)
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
        Text(trs(R.string.tab_setting), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)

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
            Text(trs(R.string.code_editor), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = codeText,
                onValueChange = { codeText = it },
                modifier = Modifier.fillMaxWidth().height(180.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = Color.White)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { AppPrefs.updateVirtualizer(cfg.copy(preset = KeyboardPreset.CUSTOM, customCodeJson = codeText)) }, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                    Text(trs(R.string.apply_code), fontSize = 12.sp)
                }
                OutlinedButton(onClick = { codeText = VirtualizerConfig.DEFAULT_STANDARD_JSON }) {
                    Text(trs(R.string.reset_code), fontSize = 12.sp)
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
        Text(trs(R.string.language_label), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

private fun avatarColorFor(name: String): Color = when (name.uppercase()) {
    "AMBER" -> Color(0xFFFFA726)
    "RED" -> Color(0xFFEF5350)
    "PINK" -> Color(0xFFEC407A)
    "PURPLE" -> Color(0xFFAB47BC)
    "BLUE" -> Color(0xFF42A5F5)
    "CYAN" -> Color(0xFF26C6DA)
    "TEAL" -> Color(0xFF26A69A)
    "GREEN" -> Color(0xFF66BB6A)
    "LIME" -> Color(0xFFD4E157)
    "ORANGE" -> Color(0xFFFFA726)
    "GRAY", "GREY" -> Color(0xFF9E9E9E)
    "INDIGO" -> Color(0xFF5C6BC0)
    "BROWN" -> Color(0xFF8D6E63)
    else -> Color(0xFFFF8A3D)
}

@Composable
private fun ParticleNetworkBackground(modifier: Modifier, dotColor: Color, lineColor: Color) {
    val dots = remember {
        val rnd = kotlin.random.Random(7)
        List(22) {
            Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextInt(3))
        }
    }
    val infinite = rememberInfiniteTransition(label = "particles")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "phase"
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val positions = dots.mapIndexed { i, (bx, by, kind) ->
            val ox = kotlin.math.sin(phase + i) * w * 0.02f
            val oy = kotlin.math.cos(phase + i * 1.3f) * h * 0.02f
            Triple(bx * w + ox, by * h + oy, kind)
        }
        for (i in positions.indices) {
            for (j in i + 1 until positions.size) {
                val (x1, y1, _) = positions[i]
                val (x2, y2, _) = positions[j]
                val dx = x1 - x2; val dy = y1 - y2
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (dist < w * 0.22f) {
                    drawLine(
                        color = lineColor.copy(alpha = (0.25f * (1f - dist / (w * 0.22f))).coerceIn(0f, 0.25f)),
                        start = androidx.compose.ui.geometry.Offset(x1, y1),
                        end = androidx.compose.ui.geometry.Offset(x2, y2),
                        strokeWidth = 1.2f
                    )
                }
            }
        }
        positions.forEach { (x, y, kind) ->
            when (kind) {
                0 -> drawCircle(color = dotColor.copy(alpha = 0.9f), radius = 2.2f, center = androidx.compose.ui.geometry.Offset(x, y))
                1 -> drawCircle(color = dotColor.copy(alpha = 0.7f), radius = 5f, center = androidx.compose.ui.geometry.Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
                else -> drawCircle(color = dotColor.copy(alpha = 0.5f), radius = 1.4f, center = androidx.compose.ui.geometry.Offset(x, y))
            }
        }
    }
}

private val WaveColors = listOf(
    Color(0xFF3B3BE8),
    Color(0xFF8E2DE2),
    Color(0xFFE83E8C),
    Color(0xFFFF8A3D),
    Color(0xFF14B8A6),
    Color(0xFF2563EB)
)

private fun waveColorAt(p: Float): Color {
    val n = WaveColors.size
    val pos = (((p % 1f) + 1f) % 1f) * n
    val i = pos.toInt() % n
    val f = pos - pos.toInt()
    val eased = f * f * (3f - 2f * f)
    return androidx.compose.ui.graphics.lerp(WaveColors[i], WaveColors[(i + 1) % n], eased)
}

@Composable
private fun WaveColorBackground(modifier: Modifier) {
    val infinite = rememberInfiniteTransition(label = "waveColor")
    val cycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "cycle"
    )
    val wave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "wave"
    )
    val path = remember { androidx.compose.ui.graphics.Path() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    waveColorAt(cycle),
                    waveColorAt(cycle + 0.1f),
                    waveColorAt(cycle + 0.2f),
                    waveColorAt(cycle + 0.3f)
                ),
                startX = 0f,
                endX = w
            ),
            alpha = 0.55f
        )
        for (l in 0 until 3) {
            val baseY = h * (0.50f + 0.17f * l)
            val amp = h * (0.075f - 0.01f * l)
            val k = (2f * Math.PI.toFloat() / w) * (1.1f + 0.5f * l)
            val dir = if (l % 2 == 0) 1f else -1f
            path.rewind()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w + 8f) {
                val y = baseY +
                    amp * kotlin.math.sin(x * k + wave * dir + l * 1.7f) +
                    amp * 0.4f * kotlin.math.sin(x * k * 1.9f - wave * dir * 0.7f)
                path.lineTo(x, y)
                x += 8f
            }
            path.lineTo(w, h)
            path.close()
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        waveColorAt(cycle + 0.45f + l * 0.14f).copy(alpha = 0.45f),
                        waveColorAt(cycle + 0.55f + l * 0.14f).copy(alpha = 0.12f)
                    ),
                    startY = baseY - amp,
                    endY = h
                )
            )
        }
    }
}

@Composable
private fun InfoSupportSection(accent: Color, surface: Color) {
    val ctx = LocalContext.current
    val profile by AppPrefs.linkvertiseProfile.collectAsState()

    var logo by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(Unit) {
        LinkvertiseLogoFetcher.cached(ctx)?.let { logo = it.asImageBitmap() }
        while (true) {
            AppPrefs.refreshLinkvertiseProfile()
            LinkvertiseLogoFetcher.refresh(ctx)?.let { logo = it.asImageBitmap() }
            delay(60_000)
        }
    }

    SectionCard(surface) {
        Text(trs(R.string.info_title), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(trs(R.string.info_app_desc), fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
        Text("Keyboard Overlay v1.4.0 · Scripting 404", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LINKVERTISE_SUPPORT_URL))) },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0E2A))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            WaveColorBackground(modifier = Modifier.matchParentSize())
            ParticleNetworkBackground(
                modifier = Modifier.matchParentSize(),
                dotColor = Color.White,
                lineColor = Color.White
            )
            val logoBitmap = logo
            if (logoBitmap != null) {
                Image(
                    bitmap = logoBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 28.dp)
                        .size(150.dp)
                        .alpha(0.18f)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = Color(0xFFFFA64D),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 28.dp)
                        .size(150.dp)
                        .alpha(0.12f)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(trs(R.string.support_title), color = Color(0xFFFFA64D), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (!profile.isLive) {
                        Text("cache", color = Color.White.copy(alpha = 0.35f), fontSize = 9.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(avatarColorFor(profile.avatarColorName)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            profile.name.take(2).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Column {
                        Text(profile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${profile.followers} Follower",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                    }
                }
                Text(trs(R.string.support_card_desc), fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}
