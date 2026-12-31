package top.niunaijun.blackboxa.util

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.fake.frameworks.BActivityManager
import top.niunaijun.blackboxa.app.App
import java.io.File

/**
 * Chiude i cloni che non sono a schermo da un certo tempo.
 *
 * Ogni clone segna in un file quando una sua schermata appare o sparisce (sono processi diversi,
 * un file è più affidabile delle preferenze). Il controllo gira nel processo server del motore.
 */
object AutoClose {

    private const val TAG = "AutoClose"
    private const val PREFS = "UserRemark"
    private const val KEY = "AutoCloseMinutes"
    private const val FOREGROUND = "1"
    private const val CHECK_MS = 60_000L

    private var handler: Handler? = null

    @Suppress("DEPRECATION")
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_MULTI_PROCESS)

    /** 0 = spenta. */
    fun minutes(context: Context) = prefs(context).getInt(KEY, 0)

    fun setMinutes(context: Context, minutes: Int) = prefs(context).edit().putInt(KEY, minutes).apply()

    private fun marker(userId: Int, pkg: String) = File(App.getContext().filesDir, "activity/${userId}_$pkg")

    fun onScreen(userId: Int, pkg: String, visible: Boolean) {
        runCatching {
            val file = marker(userId, pkg)
            file.parentFile?.mkdirs()
            file.writeText(if (visible) FOREGROUND else "")
        }.onFailure { Log.w(TAG, "Cannot record activity of $pkg: $it") }
    }

    fun start(context: Context) {
        if (handler != null) return
        val thread = HandlerThread("auto-close").apply { start() }
        handler = Handler(thread.looper).also {
            it.postDelayed(object : Runnable {
                override fun run() {
                    runCatching { closeIdle(context) }.onFailure { e -> Log.w(TAG, "Check failed: $e") }
                    it.postDelayed(this, CHECK_MS)
                }
            }, CHECK_MS)
        }
    }

    /** Da chiamare fuori dal thread principale. */
    fun closeIdle(context: Context) {
        // Rilegge anche le altre preferenze dei cloni, modificate dall'interfaccia in un altro processo.
        val limit = minutes(context) * 60_000L
        if (limit <= 0) return
        val core = BlackBoxCore.get()
        core.users.forEach { user ->
            core.getInstalledApplications(0, user.id).orEmpty().forEach { app ->
                val file = marker(user.id, app.packageName)
                val idle = file.isFile && file.length() == 0L &&
                        System.currentTimeMillis() - file.lastModified() >= limit
                if (idle && isRunning(user.id, app.packageName)) CloneLauncher.stop(user.id, app.packageName)
            }
        }
    }

    fun isRunning(userId: Int, pkg: String) = runCatching {
        BActivityManager.get().getRunningAppProcesses(pkg, userId).mAppProcessInfoList.isNotEmpty()
    }.getOrDefault(false)
}
