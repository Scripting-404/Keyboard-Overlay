package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Debug
import com.scripting404.keyboardoverlay.BuildConfig
import java.security.MessageDigest

/**
 * Pengecekan integritas APK, sekadar INFORMASI (tidak mematikan/mengunci
 * fitur apa pun). Sengaja tidak dibuat sebagai "kill switch" root/debugger
 * karena pengguna Shizuku lazim memakai ADB wireless debugging / perangkat
 * yang di-root, jadi memblokir itu justru merusak fungsi inti aplikasi
 * untuk pengguna yang sah.
 *
 * Untuk mengaktifkan deteksi "APK sudah ditempel ulang dengan sertifikat
 * lain" (ciri umum APK bajakan/di-crack), isi properti gradle
 * `RELEASE_SHA256` (hash SHA-256 sertifikat penandatanganan rilis asli,
 * huruf besar tanpa titik dua) di gradle.properties lokal/CI, lalu build
 * ulang. Selama belum diisi, signatureMatchesExpected = null (tidak diklaim).
 */
data class IntegrityStatus(
    val signatureSha256: String,
    val signatureMatchesExpected: Boolean?,
    val installer: String?,
    val installedFromTrustedStore: Boolean,
    val debuggerAttached: Boolean,
    val isDebugBuild: Boolean
)

object AppIntegrity {

    private val trustedInstallers = setOf(
        "com.android.vending",
        "com.sec.android.app.samsungapps",
        "com.vivo.appstore",
        "com.heytap.market",
        "com.xiaomi.mipicks",
        "com.huawei.appmarket",
        "com.amazon.venezia",
        "org.fdroid.fdroid"
    )

    fun check(context: Context): IntegrityStatus {
        val pkg = context.packageName
        val pm = context.packageManager

        val sha = try { signingCertSha256(pm, pkg) } catch (_: Exception) { "" }
        val expected = BuildConfig.EXPECTED_SIGNATURE_SHA256
        val matches: Boolean? = if (expected.isBlank() || sha.isBlank()) null else sha.equals(expected, ignoreCase = true)

        val installer: String? = try {
            if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
        } catch (_: Exception) {
            null
        }

        val debuggerAttached = try {
            Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        } catch (_: Throwable) {
            false
        }

        return IntegrityStatus(
            signatureSha256 = sha,
            signatureMatchesExpected = matches,
            installer = installer,
            installedFromTrustedStore = installer != null && installer in trustedInstallers,
            debuggerAttached = debuggerAttached,
            isDebugBuild = BuildConfig.DEBUG
        )
    }

    private fun signingCertSha256(pm: PackageManager, pkg: String): String {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory ?: emptyArray()
            }
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        }
        val first = signatures.firstOrNull() ?: return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
        return digest.joinToString("") { b -> "%02X".format(b) }
    }
}
