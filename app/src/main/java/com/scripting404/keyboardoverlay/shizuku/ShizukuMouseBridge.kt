package com.scripting404.keyboardoverlay.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.scripting404.keyboardoverlay.BuildConfig
import rikka.shizuku.Shizuku

object ShizukuMouseBridge {

    private const val REQUEST_CODE = 9100
    private var service: IMouseInputService? = null
    private var bound = false
    private var binding = false
    private var wantBind = false
    private var listenersAdded = false
    private var appContext: Context? = null

    var onButton: ((Int, Boolean) -> Unit)? = null
    var onScroll: ((Int) -> Unit)? = null
    var onStatus: ((String) -> Unit)? = null
    var onNeedPermission: (() -> Unit)? = null

    private val callback = object : IMouseEventCallback.Stub() {
        override fun onButton(code: Int, down: Boolean) {
            onButton?.invoke(code, down)
        }
        override fun onScroll(deltaSteps: Int) {
            this@ShizukuMouseBridge.onScroll?.invoke(deltaSteps)
        }
        override fun onError(message: String) {
            onStatus?.invoke("error:$message")
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            binding = false
            if (binder == null || !binder.pingBinder()) {
                onStatus?.invoke("bind_failed:binder_dead")
                return
            }
            val svc = IMouseInputService.Stub.asInterface(binder)
            service = svc
            bound = true
            try { svc.registerCallback(callback) } catch (_: Exception) {}
            onStatus?.invoke("connected")
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
            binding = false
            onStatus?.invoke("disconnected")
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        if (wantBind) {
            if (hasPermission()) tryBind() else onNeedPermission?.invoke()
        }
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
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
        try {
            if (!listenersAdded) {
                Shizuku.addBinderReceivedListenerSticky(binderReceived)
                Shizuku.addBinderDeadListener(binderDead)
                listenersAdded = true
            }
        } catch (_: Throwable) {}
        tryBind()
    }

    private fun tryBind() {
        val ctx = appContext ?: return
        if (bound || binding) return
        if (!isAvailable() || !hasPermission()) return
        val serverUid = try { Shizuku.getUid() } catch (_: Throwable) { -1 }
        if (serverUid != 0 && serverUid != 2000) {
            onStatus?.invoke("untrusted_shizuku")
            return
        }
        try {
            binding = true
            Shizuku.bindUserService(userServiceArgs(ctx), connection)
        } catch (e: Throwable) {
            binding = false
            onStatus?.invoke("bind_failed:${e.message}")
        }
    }

    fun unbind(context: Context) {
        wantBind = false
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
