package top.niunaijun.blackboxa.view.backup

import top.niunaijun.blackboxa.util.CloneLauncher
import top.niunaijun.blackboxa.view.lock.LockActivity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.text.InputType
import android.util.Log
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.backup.BackupInfo
import top.niunaijun.blackboxa.backup.BackupManager
import top.niunaijun.blackboxa.databinding.ActivityBackupBinding
import top.niunaijun.blackboxa.util.SpaceNames
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.base.LoadingActivity
import top.niunaijun.blackboxa.view.main.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.AEADBadTagException
import kotlin.concurrent.thread

class BackupActivity : LoadingActivity() {

    private val viewBinding: ActivityBackupBinding by inflate()

    /** Spazi scelti per il backup; salvati perché il selettore file può far ricreare la schermata. */
    private var selected = intArrayOf()

    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument()) { uri ->
        if (uri != null) askPassword(confirm = true) { save(uri, it) }
    }

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) askPassword(confirm = false) { check(uri, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected = savedInstanceState?.getIntArray(KEY_SELECTED) ?: intArrayOf()
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.backup_title, true)
        viewBinding.create.setOnClickListener { chooseSpaces() }
        viewBinding.restore.setOnClickListener { openFile.launch(arrayOf("*/*")) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(KEY_SELECTED, selected)
    }

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) pickTarget()
    }

    private fun pickTarget() {
        val date = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        createFile.launch("appcloner-$date.acbackup")
    }

    private fun chooseSpaces() {
        work({ BackupManager.spaces() }) { spaces ->
            if (spaces.isEmpty()) {
                toast(R.string.no_clones)
                return@work
            }
            val ids = spaces.keys.toList()
            val labels = listOf(getString(R.string.backup_all)) + ids.map { "${SpaceNames.get(it)} (${spaces[it]?.size})" }
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.backup_what)
                .setItems(labels.toTypedArray()) { _, index ->
                    selected = if (index == 0) ids.toIntArray() else intArrayOf(ids[index - 1])
                    // Il file contiene i dati dei cloni: se ce n'è uno bloccato serve l'impronta.
                    val needsAuth = selected.any { id ->
                        spaces[id].orEmpty().any { CloneLauncher.needsAuth(id, it) }
                    }
                    if (needsAuth) unlock.launch(LockActivity.intent(this)) else pickTarget()
                }
                .show()
        }
    }

    private fun askPassword(confirm: Boolean, onPassword: (CharArray) -> Unit) {
        fun field(hint: Int) = EditText(this).apply {
            setHint(hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val first = field(R.string.password)
        val second = field(R.string.password_repeat)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(first)
            if (confirm) addView(second)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.password)
            .apply { if (confirm) setMessage(R.string.password_hint) }
            .setView(layout)
            .setCancelable(false)
            .setPositiveButton(R.string.done, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        // Il listener si imposta dopo show() per tenere aperta la finestra se la password non va bene.
        dialog.getButton(-1).setOnClickListener {
            val password = first.text.toString()
            when {
                confirm && password.length < MIN_PASSWORD -> first.error = getString(R.string.password_short)
                confirm && password != second.text.toString() -> second.error = getString(R.string.password_mismatch)
                password.isNotEmpty() -> {
                    dialog.dismiss()
                    onPassword(password.toCharArray())
                }
            }
        }
    }

    private fun save(uri: Uri, password: CharArray) {
        val resolver = applicationContext.contentResolver
        val ids = selected.toList()
        work({
            try {
                BackupManager.backup(resolver.openOutputStream(uri)!!, password, ids)
            } catch (e: Throwable) {
                // Meglio nessun file che un backup a metà.
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                throw e
            }
        }) { message(R.string.backup_done) }
    }

    private fun check(uri: Uri, password: CharArray) {
        val resolver = applicationContext.contentResolver
        work({ BackupManager.inspect(resolver.openInputStream(uri)!!, password) }) { confirmRestore(uri, password, it) }
    }

    private fun confirmRestore(uri: Uri, password: CharArray, info: BackupInfo) {
        val content = info.spaces.joinToString("\n") { (name, apps) -> "• $name: ${apps.joinToString()}" }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.restore_title)
            .setMessage("$content\n\n${getString(R.string.restore_warning)}")
            .setPositiveButton(R.string.restore_new) { _, _ -> restore(uri, password, true) }
            .setNeutralButton(R.string.restore_overwrite) { _, _ -> restore(uri, password, false) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun restore(uri: Uri, password: CharArray, newSpaces: Boolean) {
        val context = applicationContext
        work({ BackupManager.restore(context, context.contentResolver.openInputStream(uri)!!, password, newSpaces) }) {
            var text = getString(R.string.restore_done, it.restored)
            if (it.failed.isNotEmpty()) text += "\n\n" + getString(R.string.restore_failed_apps, it.failed.joinToString())
            MaterialAlertDialogBuilder(this)
                .setMessage(text)
                .setCancelable(false)
                .setPositiveButton(R.string.done) { _, _ ->
                    // La schermata principale va ricostruita per mostrare i nuovi spazi.
                    startActivity(
                        Intent(this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                }
                .show()
        }
    }

    private fun message(text: Int) {
        MaterialAlertDialogBuilder(this).setMessage(text).setPositiveButton(R.string.done, null).show()
    }

    /** Esegue [task] in background con la finestra di attesa. */
    private fun <T> work(task: () -> T, onSuccess: (T) -> Unit) {
        showLoading()
        thread {
            val result = runCatching(task)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                hideLoading()
                result.onSuccess(onSuccess).onFailure {
                    Log.e(TAG, "backup operation failed", it)
                    val wrongPassword = generateSequence(it) { e -> e.cause }.any { e -> e is AEADBadTagException }
                    message(if (wrongPassword) R.string.backup_bad_password else R.string.backup_error)
                }
            }
        }
    }

    private companion object {
        const val TAG = "BackupActivity"
        const val KEY_SELECTED = "selected"
        const val MIN_PASSWORD = 8
    }
}
