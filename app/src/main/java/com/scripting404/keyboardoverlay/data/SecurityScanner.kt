package com.scripting404.keyboardoverlay.data

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class AppRisk(
    val label: String,
    val pkg: String,
    val hidden: Boolean,
    val sideloaded: Boolean,
    val overlay: Boolean,
    val accessibility: Boolean,
    val notificationListener: Boolean,
    val deviceAdmin: Boolean,
    val installsPackages: Boolean,
    val sms: Boolean,
    val score: Int
) {
    fun flagText(): String {
        val f = ArrayList<String>()
        if (hidden) f.add("Tersembunyi")
        if (accessibility) f.add("Aksesibilitas aktif")
        if (notificationListener) f.add("Baca notifikasi")
        if (deviceAdmin) f.add("Admin perangkat")
        if (overlay) f.add("Tampil di atas app lain")
        if (installsPackages) f.add("Bisa memasang app")
        if (sms) f.add("Akses SMS")
        if (sideloaded) f.add("Di luar toko resmi")
        return f.joinToString(" · ")
    }
}

data class ScanResult(
    val totalUserApps: Int,
    val hiddenApps: List<AppRisk>,
    val flagged: List<AppRisk>
)

object SecurityScanner {

    private const val FLAG_THRESHOLD = 4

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

    private val smsPermissions = setOf(
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.SEND_SMS"
    )

    fun scan(context: Context): ScanResult {
        val pm = context.packageManager
        val self = context.packageName

        val packages: List<PackageInfo> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchable: Set<String> = try {
            val list = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
            list.map { it.activityInfo.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }

        val accessibilityPkgs = enabledAccessibilityPackages(context)
        val listenerPkgs: Set<String> = try {
            NotificationManagerCompat.getEnabledListenerPackages(context)
        } catch (_: Exception) {
            emptySet()
        }
        val adminPkgs: Set<String> = try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.activeAdmins?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Throwable) {
            emptySet()
        }
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager

        val hidden = ArrayList<AppRisk>()
        val flagged = ArrayList<AppRisk>()
        var userApps = 0

        for (info in packages) {
            val ai = info.applicationInfo ?: continue
            if (info.packageName == self) continue
            if (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) continue
            userApps++

            val pkg = info.packageName
            val isHidden = pkg !in launchable
            val requested = info.requestedPermissions?.toSet() ?: emptySet()

            val overlay = try {
                ops?.let {
                    val mode = if (Build.VERSION.SDK_INT >= 29) {
                        it.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, ai.uid, pkg)
                    } else {
                        @Suppress("DEPRECATION")
                        it.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, ai.uid, pkg)
                    }
                    mode == AppOpsManager.MODE_ALLOWED
                } ?: false
            } catch (_: Throwable) {
                false
            }

            val accessibility = pkg in accessibilityPkgs
            val listener = pkg in listenerPkgs
            val admin = pkg in adminPkgs
            val installs = "android.permission.REQUEST_INSTALL_PACKAGES" in requested
            val sms = requested.any { it in smsPermissions }
            val sideloaded = isSideloaded(pm, pkg)

            var score = 0
            if (isHidden) score += 3
            if (accessibility) score += 4
            if (listener) score += 3
            if (admin) score += 4
            if (overlay) score += 2
            if (installs) score += 2
            if (sms) score += 2
            if (sideloaded) score += 1

            val label = try { pm.getApplicationLabel(ai).toString() } catch (_: Exception) { pkg }
            val risk = AppRisk(label, pkg, isHidden, sideloaded, overlay, accessibility, listener, admin, installs, sms, score)
            if (isHidden) hidden.add(risk)
            if (score >= FLAG_THRESHOLD) flagged.add(risk)
        }

        return ScanResult(
            totalUserApps = userApps,
            hiddenApps = hidden.sortedWith(compareByDescending<AppRisk> { it.score }.thenBy { it.label.lowercase() }),
            flagged = flagged.sortedWith(compareByDescending<AppRisk> { it.score }.thenBy { it.label.lowercase() })
        )
    }

    private fun enabledAccessibilityPackages(context: Context): Set<String> {
        return try {
            val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return emptySet()
            raw.split(':')
                .mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun isSideloaded(pm: PackageManager, pkg: String): Boolean {
        return try {
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
            installer == null || installer !in trustedInstallers
        } catch (_: Exception) {
            false
        }
    }
}
