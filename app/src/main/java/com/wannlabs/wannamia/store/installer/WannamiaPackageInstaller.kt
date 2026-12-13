package com.wannlabs.wannamia.store.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import com.wannlabs.wannamia.store.BuildConfig
import com.wannlabs.wannamia.store.protocol.AppRelease
import com.wannlabs.wannamia.store.protocol.InstalledAppStatus
import com.wannlabs.wannamia.store.protocol.SignatureVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

sealed interface InstallOutcome {
    data object Submitted : InstallOutcome
    data object NeedsInstallPermission : InstallOutcome
    data class Error(val message: String) : InstallOutcome
}

/**
 * Dual-mode APK installer:
 *  - On Wannamia OS (privileged /system_ext/priv-app): installs and updates silently via
 *    INSTALL_PACKAGES + USER_ACTION_NOT_REQUIRED.
 *  - On stock Android: installs cleanly via PackageInstaller.Session with SHA-256 verification
 *    and signing-certificate anti-hijack enforcement.
 */
class WannamiaPackageInstaller(private val httpClient: OkHttpClient) {

    fun inspectInstalledApps(context: Context): Map<String, InstalledAppStatus> {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val list = runCatching { pm.getInstalledPackages(flags) }.getOrDefault(emptyList())
        return list.associate { info ->
            val certSha = extractCertSha256(info)
            info.packageName to InstalledAppStatus(
                packageName = info.packageName,
                installedVersionCode = PackageInfoCompat.getLongVersionCode(info),
                installedVersionName = info.versionName.orEmpty(),
                signingCertSha256 = certSha
            )
        }
    }

    private fun extractCertSha256(info: android.content.pm.PackageInfo): String = runCatching {
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return ""
        SignatureVerifier.sha256Hex(sigBytes)
    }.getOrDefault("")

    fun openApp(context: Context, packageName: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return true
    }

    fun requestUninstall(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Opens Android's App Info screen for [packageName] so GrapheneOS / Android 13-16 users
     * can enable "Allow restricted settings" (for Default SMS, Phone, Accessibility, etc.) in 1 tap.
     */
    fun openAppInfo(context: Context, packageName: String): Boolean = runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    suspend fun downloadAndInstall(
        context: Context,
        packageName: String,
        appLabel: String,
        release: AppRelease,
        expectedSigningCertSha256: String,
        installedStatus: InstalledAppStatus?,
        onProgress: (Float) -> Unit
    ): InstallOutcome = withContext(Dispatchers.IO) {
        if (installedStatus != null &&
            !SignatureVerifier.isSigningCertCompatible(
                installedStatus.signingCertSha256,
                expectedSigningCertSha256
            )
        ) {
            return@withContext InstallOutcome.Error(
                "Blocked: APK signing certificate does not match the installed app"
            )
        }

        val hasPriv = context.checkSelfPermission("android.permission.INSTALL_PACKAGES") ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPriv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            withContext(Dispatchers.Main) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }
            return@withContext InstallOutcome.NeedsInstallPermission
        }

        val isLocalDev = BuildConfig.DEBUG && (
            release.apkUrl.startsWith("http://127.0.0.1") ||
                release.apkUrl.startsWith("http://10.0.2.2")
            )
        if (!release.apkUrl.startsWith("https://") && !isLocalDev) {
            return@withContext InstallOutcome.Error("Refusing non-HTTPS APK download URL")
        }

        val dir = File(context.cacheDir, "apks").apply { mkdirs() }
        val safePkg = packageName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val apkFile = File(dir, "$safePkg-${release.versionCode}.apk")
        val tmpFile = File(dir, "$safePkg-${release.versionCode}.apk.tmp")

        val downloadErr = runCatching {
            val req = Request.Builder().url(release.apkUrl).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty download response")
                val total = body.contentLength()
                val md = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buf = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            md.update(buf, 0, n)
                            downloaded += n
                            if (total > 0L) {
                                val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
                val actualSha = md.digest().joinToString("") { "%02x".format(it) }
                if (release.sha256.isNotBlank() && !actualSha.equals(release.sha256.trim(), ignoreCase = true)) {
                    tmpFile.delete()
                    error("APK SHA-256 integrity check failed")
                }
                if (apkFile.exists()) apkFile.delete()
                tmpFile.renameTo(apkFile)
            }
            null
        }.getOrElse { it.message ?: "Download failed" }

        if (downloadErr != null) {
            runCatching { tmpFile.delete() }
            return@withContext InstallOutcome.Error(downloadErr)
        }

        runCatching {
            val installer = context.packageManager.packageInstaller
            runCatching {
                installer.mySessions.forEach { info ->
                    if (!info.isActive) runCatching { installer.abandonSession(info.sessionId) }
                }
            }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setSize(apkFile.length())
                setAppPackageName(packageName)
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { setRequestUpdateOwnership(true) }
                }
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                apkFile.inputStream().use { input ->
                    session.openWrite("base.apk", 0, apkFile.length()).use { output ->
                        input.copyTo(output, 64 * 1024)
                        session.fsync(output)
                    }
                }
                val cb = Intent(context, InstallResultReceiver::class.java).apply {
                    action = InstallResultReceiver.ACTION_INSTALL_RESULT
                    putExtra(InstallResultReceiver.EXTRA_PACKAGE_NAME, packageName)
                    putExtra(InstallResultReceiver.EXTRA_APP_LABEL, appLabel)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pi = PendingIntent.getBroadcast(context, sessionId, cb, flags)
                session.commit(pi.intentSender)
            }
            withContext(Dispatchers.Main) { onProgress(1f) }
            InstallOutcome.Submitted
        }.getOrElse { InstallOutcome.Error(it.message ?: "PackageInstaller session failed") }
    }

    companion object {
        const val SOURCE_UNSPECIFIED = 0
        const val SOURCE_STORE = 2

        fun resolveSessionPackageSource(apiLevel: Int): Int =
            if (apiLevel >= 33) SOURCE_STORE else SOURCE_UNSPECIFIED

        fun formatInstallFailure(status: Int, rawMessage: String): String = when (status) {
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                "Install blocked — on GrapheneOS / Android 15+, open Wannamia Store App Info → ⋮ → Allow restricted settings"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Signing conflict — uninstall existing copy first"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation cancelled"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Incompatible with this Android version"
            else -> rawMessage.trim().ifBlank { "Install failed (code $status)" }
        }
    }
}
