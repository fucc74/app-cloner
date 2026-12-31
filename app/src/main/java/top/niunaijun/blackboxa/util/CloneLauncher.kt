package top.niunaijun.blackboxa.util

import android.content.Intent
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.view.lock.AppLock
import top.niunaijun.blackboxa.view.main.ShortcutActivity
import top.niunaijun.blackbox.BlackBoxCore

/** Avvio e arresto dei cloni. Chiamare fuori dal thread principale. */
object CloneLauncher {

    /** Apre il clone, chiedendo prima l'impronta se è bloccato. */
    fun launch(userId: Int, pkg: String): Boolean {
        if (needsAuth(userId, pkg)) {
            val context = App.getContext()
            context.startActivity(
                ShortcutActivity.intent(context, userId, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }
        return start(userId, pkg)
    }

    fun needsAuth(userId: Int, pkg: String) = CloneStore.isLocked(userId, pkg) && AppLock.isAvailable()

    /** Un clone usa e getta riparte da zero a ogni apertura. */
    fun start(userId: Int, pkg: String): Boolean {
        val core = BlackBoxCore.get()
        if (CloneStore.isDisposable(userId, pkg)) core.clearPackage(pkg, userId)
        val started = core.launchApk(pkg, userId)
        if (started) CloneStore.setLastLaunch(userId, pkg)
        return started
    }

    fun stop(userId: Int, pkg: String) {
        val core = BlackBoxCore.get()
        core.stopPackage(pkg, userId)
        if (CloneStore.isDisposable(userId, pkg)) core.clearPackage(pkg, userId)
    }

    fun stopAll() {
        val core = BlackBoxCore.get()
        core.users.forEach { user ->
            core.getInstalledApplications(0, user.id).orEmpty().forEach { stop(user.id, it.packageName) }
        }
    }
}
