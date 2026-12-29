package top.niunaijun.blackboxa.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.Context
import android.os.ParcelFileDescriptor

/** Lascia passare il backup di Android (cloud e passaggio a un altro telefono) solo se richiesto. */
class CloudBackupAgent : BackupAgent() {

    override fun onFullBackup(data: FullBackupDataOutput) {
        if (isEnabled(this)) super.onFullBackup(data)
    }

    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    companion object {
        private const val KEY = "CloudBackup"

        private fun prefs(context: Context) = context.getSharedPreferences("UserRemark", Context.MODE_PRIVATE)

        fun isEnabled(context: Context) = prefs(context).getBoolean(KEY, false)

        fun setEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY, enabled).apply()
    }
}
