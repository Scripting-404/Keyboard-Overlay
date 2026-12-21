package com.scripting404.keyboardoverlay.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

object ShizukuMouseBridge {

    private const val REQUEST_CODE = 9100
    private var service: IMouseInputService? = null
    private var bound = false

    var onButton: ((Int, Boolean) -> Unit)? = null
    var onScroll: (() -> Unit)? = null
    var onStatus: ((String) -> Unit)? = null

    private val callback = object : IMouseEventCallback.Stub() {
        override fun onButton(code: Int, down: Boolean) {
            onButton?.invoke(code, down)
        }
        override fun onScroll(deltaSteps: Int) {
            onScroll?.invoke()
        }
        override fun onError(message: String) {
            onStatus?.invoke("error:$message")
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = IMouseInputService.Stub.asInterface(binder)
            service = svc
            bound = true
            try { svc.registerCallback(callback) } catch (_: Exception) {}
            onStatus?.invoke("connected")
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
            onStatus?.invoke("disconnected")
        }
    }

    fun isAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(listener: Shizuku.OnRequestPermissionResultListener) {
        try {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (_: Throwable) {
            onStatus?.invoke("shizuku_not_available")
        }
    }

    fun bind(context: Context) {
        if (bound) return
        try {
            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, MouseInputServiceImpl::class.java.name)
            ).daemon(false).processNameSuffix("mouseinput").debuggable(false).version(1)
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            onStatus?.invoke("bind_failed:${e.message}")
        }
    }

    fun unbind(context: Context) {
        if (!bound) return
        try {
            service?.unregisterCallback(callback)
            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, MouseInputServiceImpl::class.java.name)
            ).daemon(false).processNameSuffix("mouseinput")
            Shizuku.unbindUserService(args, connection, true)
        } catch (_: Exception) {}
        bound = false
        service = null
    }

    fun isBound(): Boolean = bound
}
