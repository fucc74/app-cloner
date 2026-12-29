package top.niunaijun.blackboxa.util

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.CloneNotificationStyle
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.view.main.ShortcutActivity

/** Aspetto delle notifiche di un clone: nome, icona, colore e riservatezza. */
object CloneStyle {

    @Suppress("DEPRECATION")
    fun of(context: Context, userId: Int, pkg: String): CloneNotificationStyle {
        // Le notifiche partono da un altro processo: così rilegge le preferenze appena modificate.
        context.getSharedPreferences("UserRemark", Context.MODE_MULTI_PROCESS)

        val mask = CloneStore.mask(userId, pkg)
        val locked = CloneStore.isLocked(userId, pkg)
        val hidden = locked || mask != Mask.NONE || CloneStore.isHidden(userId, pkg)
        val original = runCatching { BlackBoxCore.getPackageManager().getApplicationIcon(pkg) }.getOrNull()

        return CloneNotificationStyle().also { style ->
            style.label = CloneNames.get(userId, pkg)
                ?: runCatching {
                    val pm = BlackBoxCore.getPackageManager()
                    "${pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))} · ${SpaceNames.get(userId)}"
                }.getOrNull()
            style.hideContent = hidden
            // Un clone nascosto non deve rivelare quale app sia.
            val secret = mask == Mask.NONE && CloneStore.isHidden(userId, pkg)
            if (secret) style.label = context.getString(R.string.app_name)
            style.hiddenText = context.getString(R.string.notification_hidden)
            style.color = CloneStore.color(userId, pkg)
            style.icon = if (secret) null else (CloneIcon.build(userId, pkg, original) as? BitmapDrawable)?.bitmap
            if (locked) style.openIntent = ShortcutActivity.intent(context, userId, pkg)
        }
    }
}
