package top.niunaijun.blackboxa.util

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.core.system.DaemonService
import top.niunaijun.blackbox.proxy.ProxyVpnService

/** Spegne tutto: cloni, servizi in background e ogni processo dell'app. */
object Shutdown {

    private const val KEY = "Shutdown"

    @Suppress("DEPRECATION")
    private fun prefs(context: Context) = context.getSharedPreferences("UserRemark", Context.MODE_MULTI_PROCESS)

    /** Vero finché l'utente non riapre l'app: impedisce al servizio di ripartire da solo. */
    fun isActive(context: Context) = prefs(context).getBoolean(KEY, false)

    /** Da chiamare quando l'utente riapre l'app. */
    fun clear(context: Context) {
        if (isActive(context)) prefs(context).edit().putBoolean(KEY, false).commit()
    }

    suspend fun run(context: Context) {
        // commit: il valore deve essere su disco prima di terminare i processi.
        withContext(Dispatchers.IO) {
            prefs(context).edit().putBoolean(KEY, true).commit()
            runCatching { CloneLauncher.stopAll() }.onFailure { Log.w("Shutdown", "Cannot stop clones: $it") }
        }
        listOf(DaemonService::class.java, DaemonService.DaemonInnerService::class.java, ProxyVpnService::class.java)
            .forEach { runCatching { context.stopService(Intent(context, it)) } }

        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager.appTasks.forEach { it.finishAndRemoveTask() }
        // Il tempo perché i servizi si fermino davvero, altrimenti Android li riavvia.
        delay(700)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        manager.runningAppProcesses.orEmpty()
            .filter { it.uid == Process.myUid() && it.pid != Process.myPid() }
            .forEach { Process.killProcess(it.pid) }
        Process.killProcess(Process.myPid())
    }
}
