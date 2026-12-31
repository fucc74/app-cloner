package top.niunaijun.blackboxa.view.main

import top.niunaijun.blackboxa.util.Shutdown
import android.os.Bundle
import android.os.SystemClock
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.util.InjectionUtil
import top.niunaijun.blackboxa.view.list.ListViewModel

/** Schermata iniziale col logo, che sfuma nell'app. */
class WelcomeActivity : AppCompatActivity() {

    private var startedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shutdown.clear(this)
        setContentView(R.layout.activity_welcome)
        startedAt = savedInstanceState?.getLong(KEY_STARTED) ?: SystemClock.elapsedRealtime()
        if (savedInstanceState == null) {
            findViewById<android.view.View>(R.id.content).apply {
                alpha = 0f
                animate().alpha(1f).setDuration(FADE_MS)
            }
            previewInstalledAppList()
        }
        // Solo a schermata visibile: se l'utente esce, l'app non si riapre da sola.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                delay(startedAt + DURATION_MS - SystemClock.elapsedRealtime())
                jump()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_STARTED, startedAt)
    }

    @Suppress("DEPRECATION")
    private fun jump() {
        if (isFinishing) return
        MainActivity.start(this)
        finish()
        overridePendingTransition(R.anim.splash_fade_in, R.anim.splash_hold)
    }

    private fun previewInstalledAppList() {
        ViewModelProvider(this, InjectionUtil.getListFactory()).get(ListViewModel::class.java)
            .previewInstalledList()
    }

    private companion object {
        const val DURATION_MS = 3000L
        const val FADE_MS = 500L
        const val KEY_STARTED = "startedAt"
    }
}
