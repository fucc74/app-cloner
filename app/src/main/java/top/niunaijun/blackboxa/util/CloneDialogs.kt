package top.niunaijun.blackboxa.util

import android.content.Context
import android.graphics.Color
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import top.niunaijun.blackboxa.R

/** Finestre per personalizzare un clone, in creazione o in seguito. */
object CloneDialogs {

    private val colors = listOf(
        R.string.color_none to 0,
        R.string.color_red to Color.parseColor("#E53935"),
        R.string.color_orange to Color.parseColor("#FB8C00"),
        R.string.color_green to Color.parseColor("#43A047"),
        R.string.color_blue to Color.parseColor("#1E88E5"),
        R.string.color_purple to Color.parseColor("#8E24AA"),
        R.string.color_black to Color.parseColor("#212121")
    )

    fun pickColor(context: Context, userId: Int, pkg: String, onDone: () -> Unit) {
        val current = colors.indexOfFirst { it.second == CloneStore.color(userId, pkg) }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.app_color)
            .setSingleChoiceItems(colors.map { context.getString(it.first) }.toTypedArray(), current) { dialog, index ->
                CloneStore.setColor(userId, pkg, colors[index].second)
                dialog.dismiss()
                onDone()
            }
            .show()
    }

    fun pickMask(context: Context, current: Mask, onPick: (Mask) -> Unit) {
        val masks = Mask.values()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.app_mask)
            .setSingleChoiceItems(masks.map { context.getString(it.label) }.toTypedArray(), current.ordinal) { dialog, index ->
                dialog.dismiss()
                onPick(masks[index])
            }
            .show()
    }

    /** Chiede come creare il clone; annullando non si installa nulla. */
    fun newClone(context: Context, onConfirm: (CloneOptions) -> Unit) {
        val labels = arrayOf(
            context.getString(R.string.option_disposable),
            context.getString(R.string.option_hidden),
            context.getString(R.string.option_masked)
        )
        val checked = booleanArrayOf(false, false, false)
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.new_clone)
            .setMultiChoiceItems(labels, checked) { _, index, value -> checked[index] = value }
            .setPositiveButton(R.string.add_app) { _, _ ->
                if (checked[2]) {
                    pickMask(context, Mask.CALCULATOR) { onConfirm(CloneOptions(checked[0], checked[1], it)) }
                } else {
                    onConfirm(CloneOptions(checked[0], checked[1], Mask.NONE))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
