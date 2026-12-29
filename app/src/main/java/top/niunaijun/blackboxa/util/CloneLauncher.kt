package top.niunaijun.blackboxa.util

import top.niunaijun.blackbox.BlackBoxCore

/** Avvio e arresto dei cloni. Chiamare fuori dal thread principale. */
object CloneLauncher {

    /** Un clone usa e getta riparte da zero a ogni apertura. */
    fun launch(userId: Int, pkg: String): Boolean {
        val core = BlackBoxCore.get()
        if (CloneStore.isDisposable(userId, pkg)) core.clearPackage(pkg, userId)
        return core.launchApk(pkg, userId)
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
