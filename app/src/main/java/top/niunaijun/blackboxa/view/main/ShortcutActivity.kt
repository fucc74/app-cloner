package top.niunaijun.blackboxa.view.main

import top.niunaijun.blackboxa.util.Shutdown
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackboxa.util.CloneLauncher
import top.niunaijun.blackboxa.view.lock.AppLock
import top.niunaijun.blackboxa.view.lock.LockActivity


class ShortcutActivity : AppCompatActivity() {

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) start() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shutdown.clear(this)
        if (savedInstanceState != null) return
        val pkg = intent.getStringExtra("pkg") ?: return finish()
        val userId = intent.getIntExtra("userId", 0)
        // Un clone bloccato chiede l'impronta ogni volta, anche se l'app è già sbloccata.
        if (CloneLauncher.needsAuth(userId, pkg) || AppLock.needsUnlock()) {
            unlock.launch(LockActivity.intent(this))
        } else {
            start()
        }
    }

    private fun start() {
        val pkg = intent.getStringExtra("pkg") ?: return finish()
        val userId = intent.getIntExtra("userId", 0)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { CloneLauncher.start(userId, pkg) }
            finish()
        }
    }

    companion object {
        fun intent(context: Context, userId: Int, pkg: String): Intent =
            Intent(context, ShortcutActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .putExtra("pkg", pkg)
                .putExtra("userId", userId)
    }
}
