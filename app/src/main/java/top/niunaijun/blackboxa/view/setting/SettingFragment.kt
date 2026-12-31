package top.niunaijun.blackboxa.view.setting

import androidx.preference.ListPreference
import top.niunaijun.blackboxa.util.AutoClose
import top.niunaijun.blackboxa.backup.CloudBackupAgent
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.app.Activity
import androidx.preference.SwitchPreferenceCompat
import top.niunaijun.blackboxa.view.lock.AppLock
import top.niunaijun.blackboxa.view.lock.LockActivity
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.concurrent.thread
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.gms.GmsManagerActivity

class SettingFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.setting, rootKey)

        initGms()

        initLock()

        findPreference<ListPreference>("auto_close")?.let { preference ->
            fun summary(minutes: String) {
                val label = preference.entries[preference.findIndexOfValue(minutes).coerceAtLeast(0)]
                preference.summary = getString(R.string.auto_close_summary, label)
            }
            val current = AutoClose.minutes(requireContext()).toString()
            preference.value = current
            summary(current)
            preference.setOnPreferenceChangeListener { _, value ->
                AutoClose.setMinutes(requireContext(), (value as String).toInt())
                summary(value)
                true
            }
        }

        findPreference<SwitchPreferenceCompat>("cloud_backup")?.let { preference ->
            preference.isChecked = CloudBackupAgent.isEnabled(requireContext())
            preference.setOnPreferenceChangeListener { _, value ->
                CloudBackupAgent.setEnabled(requireContext(), value as Boolean)
                true
            }
        }

        findPreference<Preference>("battery")?.setOnPreferenceClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)
                )
            )
            true
        }

        findPreference<Preference>("save_log")?.setOnPreferenceClickListener {
            saveLog.launch("appcloner-log.txt")
            true
        }

        invalidHideState {
            val rootHidePreference: Preference = (findPreference("root_hide")!!)
            val hideRoot = AppManager.mBlackBoxLoader.hideRoot()
            rootHidePreference.setDefaultValue(hideRoot)
            rootHidePreference
        }

        invalidHideState {
            val daemonPreference: Preference = (findPreference("daemon_enable")!!)
            val mDaemonEnable = AppManager.mBlackBoxLoader.daemonEnable()
            daemonPreference.setDefaultValue(mDaemonEnable)
            daemonPreference
        }

        invalidHideState {
            val vpnPreference: Preference = (findPreference("use_vpn_network")!!)
            val mUseVpnNetwork = AppManager.mBlackBoxLoader.useVpnNetwork()
            vpnPreference.setDefaultValue(mUseVpnNetwork)
            vpnPreference
        }

        invalidHideState {
            val disableFlagSecurePreference: Preference = (findPreference("disable_flag_secure")!!)
            val mDisableFlagSecure = AppManager.mBlackBoxLoader.disableFlagSecure()
            disableFlagSecurePreference.setDefaultValue(mDisableFlagSecure)
            disableFlagSecurePreference
        }
    }

    /** Salva il logcat in un file scelto dall'utente. Non viene inviato nulla. */
    private val saveLog =
        registerForActivityResult(ActivityResultContracts.CreateDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            val resolver = requireContext().applicationContext.contentResolver
            thread {
                val result = runCatching {
                    val process = ProcessBuilder("logcat", "-d", "-v", "threadtime")
                        .redirectErrorStream(true).start()
                    resolver.openOutputStream(uri)!!.use { process.inputStream.copyTo(it) }
                }
                activity?.runOnUiThread {
                    toast(if (result.isSuccess) R.string.log_saved else R.string.log_failed)
                }
            }
        }

    private val confirmLock =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) {
                AppLock.enabled = !AppLock.enabled
                findPreference<SwitchPreferenceCompat>("app_lock")?.isChecked = AppLock.enabled
            }
        }

    /** Sia per attivarlo sia per toglierlo serve identificarsi. */
    private fun initLock() {
        val preference = findPreference<SwitchPreferenceCompat>("app_lock") ?: return
        preference.isChecked = AppLock.enabled
        preference.setOnPreferenceChangeListener { _, _ ->
            if (AppLock.isAvailable()) confirmLock.launch(LockActivity.intent(requireContext()))
            else toast(R.string.lock_unavailable)
            false
        }
    }

    private fun initGms() {
        val gmsManagerPreference: Preference = (findPreference("gms_manager")!!)

        if (BlackBoxCore.get().isSupportGms) {

            gmsManagerPreference.setOnPreferenceClickListener {
                GmsManagerActivity.start(requireContext())
                true
            }
        } else {
            gmsManagerPreference.summary = getString(R.string.no_gms)
            gmsManagerPreference.isEnabled = false
        }
    }

    private fun invalidHideState(block: () -> Preference) {
        val pref = block()
        pref.setOnPreferenceChangeListener { preference, newValue ->
            val tmpHide = (newValue == true)
            when (preference.key) {
                "root_hide" -> {

                    AppManager.mBlackBoxLoader.invalidHideRoot(tmpHide)
                }
                "daemon_enable" -> {
                    AppManager.mBlackBoxLoader.invalidDaemonEnable(tmpHide)
                }
                "use_vpn_network" -> {
                    AppManager.mBlackBoxLoader.invalidUseVpnNetwork(tmpHide)
                }
                "disable_flag_secure" -> {
                    AppManager.mBlackBoxLoader.invalidDisableFlagSecure(tmpHide)
                }
            }

            toast(R.string.restart_module)
            return@setOnPreferenceChangeListener true
        }
    }
}
