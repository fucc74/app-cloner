package top.niunaijun.blackboxa.util

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager

/** Nomi personalizzati dei cloni, uno per coppia utente + app. */
object CloneNames {

    private fun key(userId: Int, packageName: String) = "Name${userId}_$packageName"

    fun get(userId: Int, packageName: String): String? =
        AppManager.mRemarkSharedPreferences.getString(key(userId, packageName), null)

    fun set(userId: Int, packageName: String, name: String) {
        AppManager.mRemarkSharedPreferences.edit().putString(key(userId, packageName), name).apply()
    }

    fun remove(userId: Int, packageName: String) {
        AppManager.mRemarkSharedPreferences.edit().remove(key(userId, packageName)).apply()
    }

    /** Un nome vuoto ripristina quello originale dell'app. */
    fun showRenameDialog(context: Context, userId: Int, packageName: String, current: String, onDone: () -> Unit) {
        MaterialDialog(context).show {
            title(R.string.app_rename)
            input(prefill = current, allowEmpty = true) { _, text ->
                val name = text.toString().trim()
                if (name.isEmpty()) {
                    remove(userId, packageName)
                } else {
                    AppManager.mRemarkSharedPreferences.edit().putString(key(userId, packageName), name).apply()
                }
                onDone()
            }
            positiveButton(R.string.done)
            negativeButton(R.string.cancel)
        }
    }
}
