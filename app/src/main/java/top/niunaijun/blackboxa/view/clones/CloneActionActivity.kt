package top.niunaijun.blackboxa.view.clones

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.util.CloneStore
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.lock.AppLock
import top.niunaijun.blackboxa.view.lock.LockActivity
import java.io.File

/** Azioni su un clone che aprono un'altra schermata: blocco con impronta e scelta dell'icona. */
class CloneActionActivity : AppCompatActivity() {

    private val userId get() = intent.getIntExtra(EXTRA_USER, 0)
    private val pkg get() = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            val locked = !CloneStore.isLocked(userId, pkg)
            CloneStore.setLocked(userId, pkg, locked)
            toast(getString(if (locked) R.string.clone_locked else R.string.clone_unlocked))
        }
        finish()
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult finish()
        val target = CloneStore.iconFile(userId, pkg)
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { saveIcon(uri, target) }.getOrDefault(false) }
            if (!saved) toast(R.string.icon_error)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (intent.getStringExtra(EXTRA_ACTION) == ACTION_LOCK) {
            if (AppLock.isAvailable()) {
                unlock.launch(LockActivity.intent(this))
            } else {
                toast(R.string.lock_unavailable)
                finish()
            }
        } else if (CloneStore.iconFile(userId, pkg).isFile) {
            MaterialAlertDialogBuilder(this)
                .setItems(arrayOf(getString(R.string.icon_choose), getString(R.string.icon_reset))) { _, which ->
                    if (which == 0) {
                        pickImage.launch("image/*")
                    } else {
                        CloneStore.iconFile(userId, pkg).delete()
                        finish()
                    }
                }
                .setOnCancelListener { finish() }
                .show()
        } else {
            pickImage.launch("image/*")
        }
    }

    /** Ritaglia il quadrato centrale e lo riduce, senza caricare in memoria la foto intera. */
    private fun saveIcon(uri: Uri, target: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
        val source = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return false

        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(icon).drawBitmap(source, Rect(left, top, left + side, top + side), Rect(0, 0, SIZE, SIZE), null)
        target.parentFile?.mkdirs()
        return target.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        private const val SIZE = 192
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_USER = "userId"
        private const val EXTRA_PACKAGE = "pkg"
        const val ACTION_LOCK = "lock"
        const val ACTION_ICON = "icon"

        fun start(context: Context, action: String, userId: Int, pkg: String) {
            context.startActivity(
                Intent(context, CloneActionActivity::class.java)
                    .putExtra(EXTRA_ACTION, action)
                    .putExtra(EXTRA_USER, userId)
                    .putExtra(EXTRA_PACKAGE, pkg)
            )
        }
    }
}
