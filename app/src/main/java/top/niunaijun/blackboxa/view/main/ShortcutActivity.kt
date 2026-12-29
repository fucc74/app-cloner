package top.niunaijun.blackboxa.view.main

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
        if (savedInstanceState != null) return
        if (AppLock.needsUnlock()) unlock.launch(LockActivity.intent(this)) else start()
    }

    private fun start() {
        val pkg = intent.getStringExtra("pkg") ?: return finish()
        val userId = intent.getIntExtra("userId", 0)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { CloneLauncher.launch(userId, pkg) }
            finish()
        }
    }
}
