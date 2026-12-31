package top.niunaijun.blackboxa.util

import java.io.File
import android.graphics.Color
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager

/** Travestimento: nome e icona innocui mostrati al posto di quelli veri. */
enum class Mask(val label: Int, val icon: Int, val background: Int) {
    NONE(R.string.mask_none, 0, 0),
    CALCULATOR(R.string.mask_calculator, R.drawable.ic_mask_calculator, Color.parseColor("#455A64")),
    NOTES(R.string.mask_notes, R.drawable.ic_mask_notes, Color.parseColor("#F9A825")),
    WEATHER(R.string.mask_weather, R.drawable.ic_mask_weather, Color.parseColor("#0288D1"))
}

/** Scelte fatte quando si aggiunge un clone. */
data class CloneOptions(val disposable: Boolean, val hidden: Boolean, val mask: Mask)

/** Impostazioni di ogni clone (spazio + app). Il nome personalizzato sta in [CloneNames]. */
object CloneStore {

    /** Vale solo finché App Cloner resta aperto. */
    @Volatile
    var showHidden = false

    /** Opzioni in attesa che l'installazione finisca e restituisca il nome del pacchetto. */
    @Volatile
    var pending: CloneOptions? = null

    private val prefs get() = AppManager.mRemarkSharedPreferences

    private fun key(kind: String, userId: Int, pkg: String) = "$kind${userId}_$pkg"

    fun isDisposable(userId: Int, pkg: String) = prefs.getBoolean(key("Disposable", userId, pkg), false)

    fun isHidden(userId: Int, pkg: String) = prefs.getBoolean(key("Hidden", userId, pkg), false)

    fun isVisible(userId: Int, pkg: String) = showHidden || !isHidden(userId, pkg)

    fun setHidden(userId: Int, pkg: String, value: Boolean) =
        prefs.edit().putBoolean(key("Hidden", userId, pkg), value).apply()

    fun isLocked(userId: Int, pkg: String) = prefs.getBoolean(key("Locked", userId, pkg), false)

    fun setLocked(userId: Int, pkg: String, value: Boolean) =
        prefs.edit().putBoolean(key("Locked", userId, pkg), value).apply()

    /** Icona scelta dalla galleria; il file esiste solo se ne è stata scelta una. */
    fun iconFile(userId: Int, pkg: String) =
        File(top.niunaijun.blackboxa.app.App.getContext().filesDir, "icons/${userId}_$pkg.png")

    fun note(userId: Int, pkg: String) = prefs.getString(key("Note", userId, pkg), "").orEmpty()

    fun setNote(userId: Int, pkg: String, note: String) =
        prefs.edit().putString(key("Note", userId, pkg), note.trim()).apply()

    /** Ultima apertura da App Cloner o da un collegamento; 0 se mai. */
    fun lastLaunch(userId: Int, pkg: String) = prefs.getLong(key("LastLaunch", userId, pkg), 0)

    fun setLastLaunch(userId: Int, pkg: String) =
        prefs.edit().putLong(key("LastLaunch", userId, pkg), System.currentTimeMillis()).apply()

    fun color(userId: Int, pkg: String) = prefs.getInt(key("Color", userId, pkg), 0)

    fun setColor(userId: Int, pkg: String, color: Int) =
        prefs.edit().putInt(key("Color", userId, pkg), color).apply()

    fun mask(userId: Int, pkg: String): Mask =
        Mask.values().firstOrNull { it.name == prefs.getString(key("Mask", userId, pkg), null) } ?: Mask.NONE

    fun setMask(userId: Int, pkg: String, mask: Mask) {
        val context = top.niunaijun.blackboxa.app.App.getContext()
        val previous = mask(userId, pkg)
        // Il nome del travestimento non deve sovrascrivere uno scelto a mano.
        val name = CloneNames.get(userId, pkg)
        val replaceable = name == null || (previous != Mask.NONE && name == context.getString(previous.label))
        if (replaceable) {
            if (mask == Mask.NONE) CloneNames.remove(userId, pkg)
            else CloneNames.set(userId, pkg, context.getString(mask.label))
        }
        prefs.edit().putString(key("Mask", userId, pkg), mask.name).apply()
    }

    fun applyPending(userId: Int, pkg: String) {
        val options = pending ?: return
        pending = null
        prefs.edit()
            .putBoolean(key("Disposable", userId, pkg), options.disposable)
            .putBoolean(key("Hidden", userId, pkg), options.hidden)
            .apply()
        setMask(userId, pkg, options.mask)
    }

    fun remove(userId: Int, pkg: String) {
        val editor = prefs.edit()
        listOf("Disposable", "Hidden", "Color", "Mask", "Locked", "Note", "LastLaunch").forEach { editor.remove(key(it, userId, pkg)) }
        editor.apply()
        iconFile(userId, pkg).delete()
        CloneNames.remove(userId, pkg)
    }
}
