package top.niunaijun.blackboxa.view.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import top.niunaijun.blackboxa.R

/** Schermata vuota con la richiesta dell'impronta. RESULT_OK se l'utente si è identificato. */
class LockActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { cancel() }

        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    AppLock.onUnlocked()
                    setResult(RESULT_OK)
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = cancel()
            })
        // Dopo una rotazione la richiesta è ancora aperta: basta riagganciare il callback.
        if (savedInstanceState == null) {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(getString(R.string.unlock_title))
                    .setAllowedAuthenticators(AppLock.AUTHENTICATORS)
                    .build()
            )
        }
    }

    /** All'avvio bloccato si esce dall'app; per una conferma dalle impostazioni si torna indietro. */
    private fun cancel() {
        setResult(RESULT_CANCELED)
        if (intent.getBooleanExtra(EXTRA_GATE, false)) moveTaskToBack(true)
        finish()
    }

    companion object {
        private const val EXTRA_GATE = "gate"

        fun intent(context: Context, gate: Boolean = false): Intent =
            Intent(context, LockActivity::class.java).putExtra(EXTRA_GATE, gate)
    }
}
