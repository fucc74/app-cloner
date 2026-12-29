package top.niunaijun.blackboxa.view.base

import android.widget.ProgressBar
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import top.niunaijun.blackboxa.R


abstract class LoadingActivity : BaseActivity() {

    private var loadingDialog: AlertDialog? = null

    fun showLoading() {
        if (loadingDialog?.isShowing == true || isFinishing) return
        val padding = (24 * resources.displayMetrics.density).toInt()
        val progress = ProgressBar(this).apply { setPadding(0, 0, 0, padding) }
        loadingDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.please_wait)
            .setView(progress)
            .setCancelable(false)
            .show()
    }

    fun hideLoading() {
        loadingDialog?.dismiss()
        loadingDialog = null
    }

    override fun onDestroy() {
        hideLoading()
        super.onDestroy()
    }
}
