package top.niunaijun.blackboxa.view.lock

import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.util.CloneStore

/** Blocco facoltativo con impronta (o PIN del telefono). */
object AppLock {

    const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** Uscite brevi (scelta file, finestre di sistema) non richiedono di nuovo l'impronta. */
    private const val GRACE_MS = 30_000L

    private var unlocked = false
    private var started = 0
    private var leftAt = 0L

    var enabled: Boolean
        get() = AppManager.mRemarkSharedPreferences.getBoolean("LockEnabled", false)
        set(value) = AppManager.mRemarkSharedPreferences.edit().putBoolean("LockEnabled", value).apply()

    fun isAvailable() =
        BiometricManager.from(App.getContext()).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun onScreenStarted() {
        if (started++ == 0) expireIfStale()
    }

    private fun expireIfStale() {
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) {
            unlocked = false
            CloneStore.showHidden = false
        }
    }

    fun onScreenStopped() {
        if (--started == 0) leftAt = SystemClock.elapsedRealtime()
    }

    fun onUnlocked() {
        unlocked = true
        // Il tempo passato nella richiesta dell'impronta non conta come assenza.
        leftAt = SystemClock.elapsedRealtime()
    }

    // Se il telefono non ha più un blocco schermo non si può chiedere nulla: meglio non chiudere fuori.
    fun needsUnlock(): Boolean {
        if (started == 0) expireIfStale()
        return enabled && !unlocked && isAvailable()
    }
}
