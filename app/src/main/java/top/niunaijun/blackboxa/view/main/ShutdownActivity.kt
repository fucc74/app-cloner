package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.util.Shutdown
import top.niunaijun.blackboxa.util.toast

/** Spegne l'app; si apre dal menu o dal pulsante nella notifica. */
class ShutdownActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        toast(R.string.shutting_down)
        lifecycleScope.launch { Shutdown.run(applicationContext) }
    }

    companion object {
        fun start(context: Context) = context.startActivity(Intent(context, ShutdownActivity::class.java))
    }
}
