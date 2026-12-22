package com.scripting404.keyboardoverlay.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.scripting404.keyboardoverlay.BuildConfig
import rikka.shizuku.Shizuku

/**
 * Jembatan ke user-service Shizuku (pembaca getevent).
 *
 * Keamanan yang dipertahankan: server Shizuku hanya dipercaya bila UID-nya
 * shell (2000) atau root (0), dan MouseInputServiceImpl hanya melayani
 * pemilik pertamanya (lihat isOwner()).
 *
 * Ketahanan jalur (supaya keamanan tidak "memutus" koneksi):
 *  - kegagalan SEMENTARA membaca UID tidak dianggap "tidak dipercaya"
 *    (dicoba lagi), hanya UID yang benar-benar salah yang ditolak;
 *  - bind yang menggantung dibatalkan oleh watchdog lalu dicoba ulang,
 *    jadi status "sedang menyambung" tidak bisa macet selamanya;
 *  - bila service mati sendiri tetapi Shizuku masih hidup, sambungan
 *    dipulihkan otomatis dengan jeda bertahap (1s, 2s, 4s ... maks 10s).
 *
 * Semua dipanggil dari main thread (listener Shizuku & ServiceConnection
 * dikirim ke main thread), jadi state di bawah tidak perlu lock.
 */
object ShizukuMouseBridge {

    private const val REQUEST_CODE = 9100
    private const val BIND_TIMEOUT_MS = 8_000L
    private const val RETRY_BASE_MS = 1_000L
    private const val RETRY_MAX_MS = 10_000L
    private const val MAX_QUICK_RETRIES = 6

    private enum class UidCheck { TRUSTED, UNTRUSTED, UNKNOWN }

    private val main = Handler(Looper.getMainLooper())
    private var service: IMouseInputService? = null
    private var bound = false
    private var binding = false
    private var wantBind = false
    private var listenersAdded = false
    private var retryCount = 0
    private var appContext: Context? = null

    var onButton: ((Int, Boolean) -> Unit)? = null
    var onScroll: ((Int) -> Unit)? = null
    var onKey: ((Int, Boolean) -> Unit)? = null
    var onStatus: ((String) -> Unit)? = null
    var onNeedPermission: (() -> Unit)? = null

    private val callback = object : IMouseEventCallback.Stub() {
        override fun onButton(code: Int, down: Boolean) {
            onButton?.invoke(code, down)
        }
        override fun onScroll(deltaSteps: Int) {
            this@ShizukuMouseBridge.onScroll?.invoke(deltaSteps)
        }
        override fun onKey(linuxCode: Int, down: Boolean) {
            this@ShizukuMouseBridge.onKey?.invoke(linuxCode, down)
        }
        override fun onError(message: String) {
            onStatus?.invoke("error:$message")
        }
    }

    private val retryRunnable = Runnable { tryBind() }

    private val bindTimeout = Runnable {
        if (binding && !bound) {
            binding = false
            dropPendingBind()
            onStatus?.invoke("bind_failed:timeout")
            scheduleRetry()
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            main.removeCallbacks(bindTimeout)
            binding = false
            if (!wantBind) {
                // Pemakai sudah mematikan fitur ini selagi bind berjalan.
                releaseService()
                return
            }
            if (binder == null || !binder.pingBinder()) {
                onStatus?.invoke("bind_failed:binder_dead")
                scheduleRetry()
                return
            }
            val svc = IMouseInputService.Stub.asInterface(binder)
            service = svc
            bound = true
            retryCount = 0
            try { svc.registerCallback(callback) } catch (_: Exception) {}
            onStatus?.invoke("connected")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
            binding = false
            onStatus?.invoke("disconnected")
            scheduleRetry()
        }

        override fun onBindingDied(name: ComponentName?) {
            main.removeCallbacks(bindTimeout)
            service = null
            bound = false
            binding = false
            onStatus?.invoke("disconnected")
            scheduleRetry()
        }

        override fun onNullBinding(name: ComponentName?) {
            main.removeCallbacks(bindTimeout)
            binding = false
            onStatus?.invoke("bind_failed:null_binding")
            scheduleRetry()
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        retryCount = 0
        if (wantBind) {
            if (hasPermission()) tryBind() else onNeedPermission?.invoke()
        }
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
        main.removeCallbacks(retryRunnable)
        main.removeCallbacks(bindTimeout)
        service = null
        bound = false
        binding = false
        onStatus?.invoke("disconnected")
    }

    private fun userServiceArgs(context: Context) = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, MouseInputServiceImpl::class.java.name)
    ).daemon(false)
        .tag("mouseinput")
        .processNameSuffix("mouseinput")
        .debuggable(false)
        .version(BuildConfig.VERSION_CODE)

    fun isAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(listener: Shizuku.OnRequestPermissionResultListener) {
        try {
            if (Shizuku.isPreV11()) {
                onStatus?.invoke("shizuku_too_old")
                return
            }
            Shizuku.addRequestPermissionResultListener(object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    Shizuku.removeRequestPermissionResultListener(this)
                    listener.onRequestPermissionResult(requestCode, grantResult)
                }
            })
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (_: Throwable) {
            onStatus?.invoke("shizuku_not_available")
        }
    }

    fun bind(context: Context) {
        appContext = context.applicationContext
        wantBind = true
        retryCount = 0
        try {
            if (!listenersAdded) {
                Shizuku.addBinderReceivedListenerSticky(binderReceived)
                Shizuku.addBinderDeadListener(binderDead)
                listenersAdded = true
            }
        } catch (_: Throwable) {}
        tryBind()
    }

    /**
     * Verifikasi keamanan: server Shizuku harus berjalan sebagai shell (2000)
     * atau root (0). Gagal membaca UID (binder sedang goyah) BUKAN berarti
     * tidak dipercaya; hasilnya UNKNOWN dan dicoba lagi.
     */
    private fun verifyServerUid(): UidCheck {
        val uid = try { Shizuku.getUid() } catch (_: Throwable) { return UidCheck.UNKNOWN }
        return if (uid == 0 || uid == 2000) UidCheck.TRUSTED else UidCheck.UNTRUSTED
    }

    private fun tryBind() {
        val ctx = appContext ?: return
        if (!wantBind || bound || binding) return
        if (!isAvailable() || !hasPermission()) return
        when (verifyServerUid()) {
            UidCheck.TRUSTED -> Unit
            UidCheck.UNTRUSTED -> {
                onStatus?.invoke("untrusted_shizuku")
                return
            }
            UidCheck.UNKNOWN -> {
                scheduleRetry()
                return
            }
        }
        try {
            binding = true
            main.removeCallbacks(bindTimeout)
            main.postDelayed(bindTimeout, BIND_TIMEOUT_MS)
            Shizuku.bindUserService(userServiceArgs(ctx), connection)
        } catch (e: Throwable) {
            binding = false
            main.removeCallbacks(bindTimeout)
            onStatus?.invoke("bind_failed:${e.message}")
            scheduleRetry()
        }
    }

    private fun scheduleRetry() {
        if (!wantBind || bound || binding) return
        if (retryCount >= MAX_QUICK_RETRIES) return
        val delay = minOf(RETRY_BASE_MS shl retryCount, RETRY_MAX_MS)
        retryCount++
        main.removeCallbacks(retryRunnable)
        main.postDelayed(retryRunnable, delay)
    }

    /** Bersihkan bind yang menggantung tanpa mematikan service di sisi Shizuku. */
    private fun dropPendingBind() {
        val ctx = appContext ?: return
        try {
            Shizuku.unbindUserService(userServiceArgs(ctx), connection, false)
        } catch (_: Throwable) {}
    }

    /** Lepas dan matikan service (dipakai saat fitur dimatikan di tengah bind). */
    private fun releaseService() {
        val ctx = appContext ?: return
        try {
            Shizuku.unbindUserService(userServiceArgs(ctx), connection, true)
        } catch (_: Throwable) {}
    }

    fun unbind(context: Context) {
        wantBind = false
        retryCount = 0
        main.removeCallbacks(retryRunnable)
        main.removeCallbacks(bindTimeout)
        try {
            if (listenersAdded) {
                Shizuku.removeBinderReceivedListener(binderReceived)
                Shizuku.removeBinderDeadListener(binderDead)
                listenersAdded = false
            }
        } catch (_: Throwable) {}
        if (bound || binding) {
            try {
                service?.unregisterCallback(callback)
            } catch (_: Exception) {}
            try {
                Shizuku.unbindUserService(userServiceArgs(context.applicationContext), connection, true)
            } catch (_: Throwable) {}
        }
        bound = false
        binding = false
        service = null
    }

    fun isBound(): Boolean = bound
}
