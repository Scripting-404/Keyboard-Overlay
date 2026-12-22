package com.scripting404.keyboardoverlay.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scripting404.keyboardoverlay.BuildConfig
import com.scripting404.keyboardoverlay.data.AppIntegrity
import com.scripting404.keyboardoverlay.data.AppRisk
import com.scripting404.keyboardoverlay.data.IntegrityStatus
import com.scripting404.keyboardoverlay.data.ScanResult
import com.scripting404.keyboardoverlay.data.SecurityScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_ROWS = 40

@Composable
fun SecuritySection(accent: Color, surface: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var integrity by remember { mutableStateOf<IntegrityStatus?>(null) }

    LaunchedEffect(Unit) {
        integrity = withContext(Dispatchers.Default) { AppIntegrity.check(ctx) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Keamanan Aplikasi", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (BuildConfig.FULL_APP_SCANNER) {
                Text(
                    "Pindai semua aplikasi terpasang untuk menemukan aplikasi tersembunyi (tanpa ikon di launcher) dan aplikasi yang memegang akses sensitif: aksesibilitas, pembaca notifikasi, admin perangkat, tampil di atas aplikasi lain, pemasang aplikasi, dan SMS.",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
            Text(
                "Perlindungan aktif: backup data dimatikan · lalu lintas jaringan hanya HTTPS · Shizuku diverifikasi (hanya UID shell/root) · aliran mouse/keyboard hanya untuk aplikasi ini · ketikan hanya ditampilkan di layar, tidak disimpan atau dikirim · kode rilis diacak (R8/ProGuard).",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.6f)
            )
            integrity?.let { IntegrityRow(it) }
            if (BuildConfig.FULL_APP_SCANNER) {
                Button(
                    enabled = !scanning,
                    onClick = {
                        scanning = true
                        scope.launch {
                            result = withContext(Dispatchers.Default) { SecurityScanner.scan(ctx) }
                            scanning = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (scanning) "Memindai..." else "Pindai Sekarang", fontSize = 12.sp) }
            }

            val r = if (BuildConfig.FULL_APP_SCANNER) result else null
            if (r != null) {
                Text(
                    "${r.totalUserApps} aplikasi dipindai · ${r.hiddenApps.size} tersembunyi · ${r.flagged.size} perlu diperiksa",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showHidden,
                        onClick = { showHidden = false },
                        label = { Text("Perlu diperiksa (${r.flagged.size})", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = showHidden,
                        onClick = { showHidden = true },
                        label = { Text("Tersembunyi (${r.hiddenApps.size})", fontSize = 11.sp) }
                    )
                }
                val list = if (showHidden) r.hiddenApps else r.flagged
                if (list.isEmpty()) {
                    Text("Tidak ada aplikasi pada daftar ini.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                } else {
                    list.take(MAX_ROWS).forEach { app -> RiskRow(app, accent) }
                    if (list.size > MAX_ROWS) {
                        Text(
                            "Menampilkan $MAX_ROWS dari ${list.size}, urut dari risiko tertinggi.",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }
                }
                Text(
                    "Ketuk aplikasi untuk membuka pengaturannya dan mencabut izin atau menghapusnya. Hasil ini hanya petunjuk, bukan vonis: banyak aplikasi sah juga memakai akses tersebut.",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun IntegrityRow(status: IntegrityStatus) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val fingerprint = if (status.signatureSha256.isBlank()) {
            "tidak terbaca"
        } else {
            status.signatureSha256.chunked(2).take(6).joinToString(":") + "…"
        }
        Text(
            "Integritas APK: sertifikat $fingerprint" +
                when (status.signatureMatchesExpected) {
                    true -> " · cocok dengan rilis resmi"
                    false -> " · TIDAK COCOK dengan rilis resmi (kemungkinan ditandatangani ulang/dibajak)"
                    null -> " · belum dikonfigurasi untuk dicek"
                },
            fontSize = 11.sp,
            color = if (status.signatureMatchesExpected == false) Color(0xFFFF5370) else Color.White.copy(alpha = 0.6f)
        )
        if (status.debuggerAttached) {
            Text(
                "Peringatan: ada debugger yang terhubung ke proses aplikasi ini.",
                fontSize = 11.sp,
                color = Color(0xFFFF5370)
            )
        }
        if (status.isDebugBuild) {
            Text(
                "Ini build debug (belum diacak/di-minify) — pakai build rilis untuk perlindungan penuh.",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun RiskRow(app: AppRisk, accent: Color) {
    val ctx = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: Exception) {}
            }
            .padding(vertical = 4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(app.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Skor ${app.score}", color = accent, fontSize = 11.sp)
        }
        Text(app.pkg, color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp)
        val flags = app.flagText()
        if (flags.isNotEmpty()) Text(flags, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
    }
}
