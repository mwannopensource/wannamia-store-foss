package com.wannlabs.wannamia.store.protocol

import kotlinx.serialization.Serializable

@Serializable
enum class StoreProtocol {
    WANNAMIA_V1,
    FDROID_V2
}

@Serializable
data class SubscribedStore(
    val id: String,
    val name: String,
    val description: String,
    val publisher: String,
    val indexUrl: String,
    val protocol: StoreProtocol = StoreProtocol.WANNAMIA_V1,
    val pinnedFingerprintSha256: String = "",
    val verified: Boolean = false,
    val enabled: Boolean = true,
    val allowSilentUpdates: Boolean = false,
    val isBuiltIn: Boolean = false
)

@Serializable
data class AppRelease(
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int = 26,
    val targetSdk: Int = 35,
    val apkUrl: String,
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val releaseNotes: String = "",
    val permissions: List<String> = emptyList()
)

@Serializable
data class StoreApp(
    val packageName: String,
    val name: String,
    val summary: String,
    val description: String = "",
    val category: String = "Utilities",
    val developer: String = "",
    val license: String = "MIT",
    val iconUrl: String = "",
    val website: String = "",
    val sourceUrl: String = "",
    val apkSigningCertSha256: String = "",
    val storeId: String,
    val storeName: String,
    val storeVerified: Boolean = false,
    val releases: List<AppRelease> = emptyList()
) {
    val latestRelease: AppRelease?
        get() = releases.maxByOrNull { it.versionCode }
}

data class ParsedStoreManifest(
    val id: String,
    val name: String,
    val description: String,
    val publisher: String,
    val protocol: StoreProtocol,
    val publicKeyEd25519: String = "",
    val fingerprintSha256: String = "",
    val signatureValid: Boolean = true,
    val verified: Boolean = false,
    val apps: List<StoreApp>
)

data class InstalledAppStatus(
    val packageName: String,
    val installedVersionCode: Long,
    val installedVersionName: String,
    val signingCertSha256: String
)

data class OtaReleaseInfo(
    val os: String,
    val codename: String,
    val device: String,
    val version: String,
    val androidVersion: String,
    val filename: String,
    val sizeBytes: Long,
    val sha256: String,
    val downloadUrl: String,
    val notes: String
)

sealed interface DeepLinkAction {
    data class AddStore(val indexUrl: String, val fingerprintSha256: String = "") : DeepLinkAction
    data class OpenApp(val packageName: String) : DeepLinkAction
}
