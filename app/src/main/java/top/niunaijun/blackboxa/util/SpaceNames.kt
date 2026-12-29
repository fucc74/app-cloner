package top.niunaijun.blackboxa.util

import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.app.AppManager

/** Nome dello spazio scelto dall'utente, altrimenti "Spazio 1", "Spazio 2"... */
object SpaceNames {
    fun get(userId: Int): String =
        AppManager.mRemarkSharedPreferences.getString("Remark$userId", null)
            .takeUnless { it.isNullOrEmpty() }
            ?: App.getContext().getString(R.string.space_default, userId + 1)
}
