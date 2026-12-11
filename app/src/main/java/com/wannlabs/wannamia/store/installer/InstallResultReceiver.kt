package com.wannlabs.wannamia.store.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

data class InstallEvent(
    val packageName: String,
    val appLabel: String,
    val success: Boolean,
    val message: String
)

/**
 * Receives Android PackageInstaller.Session commit callbacks, handles confirmation prompts
 * on stock Android, and emits live install completion events to the UI.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val label = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { pkg }
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                _events.tryEmit(InstallEvent(pkg, label, true, "$label installed"))
            }
            else -> {
                val msg = when (status) {
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Signing conflict — uninstall existing copy first"
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation cancelled"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space"
                    else -> rawMsg.ifBlank { "Install failed (code $status)" }
                }
                _events.tryEmit(InstallEvent(pkg, label, false, msg))
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.wannlabs.wannamia.store.INSTALL_RESULT"
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_APP_LABEL = "extra_label"

        private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16)
        val events: SharedFlow<InstallEvent> = _events
    }
}
