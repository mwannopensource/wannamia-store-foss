package com.wannlabs.wannamia.store.installer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wannlabs.wannamia.store.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class InstallEvent(
    val packageName: String,
    val appLabel: String,
    val success: Boolean,
    val message: String
)

data class PendingInstallConfirmation(
    val sessionId: Int,
    val packageName: String,
    val appLabel: String,
    val confirmIntent: Intent
)

/**
 * Receives Android PackageInstaller.Session commit callbacks, forwards user-confirmation prompts
 * to the foreground Store Activity (avoiding Android 14-16 / GrapheneOS Background Activity Launch
 * blocks, with a tap-to-install notification fallback), and emits live completion events to the UI.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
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
                    _pendingConfirmations.tryEmit(
                        PendingInstallConfirmation(sessionId, pkg, label, confirmIntent)
                    )
                    if (!foregroundActivityConsuming) {
                        val launched = runCatching { context.startActivity(confirmIntent); true }.getOrDefault(false)
                        if (!launched) {
                            postConfirmNotification(context, sessionId, label, confirmIntent)
                        }
                    }
                } else {
                    _events.tryEmit(InstallEvent(pkg, label, false, "Installer prompt missing confirmation intent"))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                clearConfirmNotification(context, sessionId)
                _events.tryEmit(InstallEvent(pkg, label, true, "$label installed"))
            }
            else -> {
                clearConfirmNotification(context, sessionId)
                val msg = WannamiaPackageInstaller.formatInstallFailure(status, rawMsg)
                _events.tryEmit(InstallEvent(pkg, label, false, msg))
            }
        }
    }

    private fun postConfirmNotification(
        context: Context,
        sessionId: Int,
        appLabel: String,
        confirmIntent: Intent
    ) {
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID_INSTALL,
                    "App Installations",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Tap to confirm verified app installations on Android 14-16 & GrapheneOS."
                }
                nm.createNotificationChannel(channel)
            }
            val notifId = NOTIF_ID_BASE + (sessionId and 0x3FF)
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                confirmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID_INSTALL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Finish installing $appLabel")
                .setContentText("Tap to confirm installing $appLabel from Wannamia Store.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(notifId, notif)
        }
    }

    private fun clearConfirmNotification(context: Context, sessionId: Int) {
        if (sessionId < 0) return
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.cancel(NOTIF_ID_BASE + (sessionId and 0x3FF))
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.wannlabs.wannamia.store.INSTALL_RESULT"
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_APP_LABEL = "extra_label"
        private const val CHANNEL_ID_INSTALL = "wannamia_store_installs"
        private const val NOTIF_ID_BASE = 7200

        @Volatile
        var foregroundActivityConsuming: Boolean = false

        private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16)
        val events: SharedFlow<InstallEvent> = _events.asSharedFlow()

        private val _pendingConfirmations = MutableSharedFlow<PendingInstallConfirmation>(extraBufferCapacity = 8)
        val pendingConfirmations: SharedFlow<PendingInstallConfirmation> = _pendingConfirmations.asSharedFlow()
    }
}
