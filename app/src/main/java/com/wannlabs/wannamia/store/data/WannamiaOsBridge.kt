package com.wannlabs.wannamia.store.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.wannlabs.wannamia.store.protocol.OtaReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class WannamiaOsStatus(
    val isWannamiaOs: Boolean,
    val osVersion: String,
    val codename: String,
    val deviceCodename: String,
    val hasPrivilegedInstaller: Boolean,
    val openStoresEnabled: Boolean
)

/**
 * Detects Wannamia OS privileged runtime properties (`ro.wannamia.*`), registers user-approved
 * third-party store packages in `Settings.Secure.wannamia_trusted_stores`, and checks OTA builds.
 */
object WannamiaOsBridge {

    fun inspectRuntime(context: Context): WannamiaOsStatus {
        val osVersion = getSystemProp("ro.wannamia.version")
        val codename = getSystemProp("ro.wannamia.codename").ifBlank { "Ember" }
        val openStores = getSystemProp("ro.wannamia.open_stores.enabled").equals("true", ignoreCase = true)
        val hasPrivInstall = context.checkSelfPermission("android.permission.INSTALL_PACKAGES") ==
            PackageManager.PERMISSION_GRANTED
        val isWannamia = osVersion.isNotBlank() ||
            context.packageManager.hasSystemFeature("com.wannlabs.wannamia.os")

        return WannamiaOsStatus(
            isWannamiaOs = isWannamia,
            osVersion = osVersion.ifBlank { "Android ${Build.VERSION.RELEASE} (App Mode)" },
            codename = codename,
            deviceCodename = Build.DEVICE.orEmpty(),
            hasPrivilegedInstaller = hasPrivInstall,
            openStoresEnabled = openStores || isWannamia
        )
    }

    /**
     * On Wannamia OS (with WRITE_SECURE_SETTINGS), syncs user-trusted third-party store APKs
     * so AOSP WannamiaOpenStorePolicy grants them equal first-class update privileges.
     */
    fun syncTrustedThirdPartyStorePackages(context: Context, packages: Set<String>): Boolean {
        return runCatching {
            if (context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            Settings.Secure.putString(
                context.contentResolver,
                "wannamia_trusted_stores",
                packages.sorted().joinToString(",")
            )
            true
        }.getOrDefault(false)
    }

    suspend fun checkOtaUpdate(
        httpClient: OkHttpClient,
        otaBaseUrl: String = StoreRegistry.DEFAULT_OTA_BASE_URL,
        device: String = Build.DEVICE.orEmpty()
    ): OtaReleaseInfo? = withContext(Dispatchers.IO) {
        if (device.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("${otaBaseUrl.trimEnd('/')}/$device/latest.json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string().orEmpty())
                OtaReleaseInfo(
                    os = json.optString("os", "Wannamia OS"),
                    codename = json.optString("codename", "Ember"),
                    device = json.optString("device", device),
                    version = json.optString("version", "1.0.0"),
                    androidVersion = json.optString("androidVersion", "15"),
                    filename = json.optString("filename", ""),
                    sizeBytes = json.optLong("sizeBytes", 0L),
                    sha256 = json.optString("sha256", ""),
                    downloadUrl = json.optString("downloadUrl", ""),
                    notes = json.optString("notes", "")
                )
            }
        }.getOrNull()
    }

    private fun getSystemProp(key: String): String = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val method = cls.getMethod("get", String::class.java, String::class.java)
        (method.invoke(null, key, "") as? String).orEmpty().trim()
    }.getOrDefault("")
}
