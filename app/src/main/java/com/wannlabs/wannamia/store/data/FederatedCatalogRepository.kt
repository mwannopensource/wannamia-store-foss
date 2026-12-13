package com.wannlabs.wannamia.store.data

import com.wannlabs.wannamia.store.protocol.AppRelease
import com.wannlabs.wannamia.store.protocol.ParsedStoreManifest
import com.wannlabs.wannamia.store.protocol.StoreApp
import com.wannlabs.wannamia.store.protocol.StoreManifestParser
import com.wannlabs.wannamia.store.protocol.SubscribedStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class CreatedStoreResult(
    val slug: String,
    val name: String,
    val indexUrl: String,
    val deepLink: String,
    val fingerprintSha256: String,
    val ownerApiKey: String
)

/**
 * Fetches & verifies remote federated store manifests (wannamia-store-v1 & F-Droid index-v2),
 * provides offline Wannlabs first-party fallback catalog, and talks to the Wannamia Store Server
 * so developers can launch their own store or publish apps straight from their phone.
 */
class FederatedCatalogRepository(private val httpClient: OkHttpClient) {

    suspend fun fetchStoreManifest(
        store: SubscribedStore
    ): Result<ParsedStoreManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(store.indexUrl)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching ${store.name}")
                val raw = resp.body?.string().orEmpty()
                StoreManifestParser.parseManifest(
                    rawJson = raw,
                    sourceUrl = store.indexUrl,
                    expectedFingerprint = store.pinnedFingerprintSha256,
                    requireValidSignature = true
                )
            }
        }
    }

    suspend fun probeAndSubscribeStore(
        indexUrl: String,
        expectedFingerprint: String = ""
    ): Result<SubscribedStore> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(indexUrl.trim())
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Store returned HTTP ${resp.code}")
                val parsed = StoreManifestParser.parseManifest(
                    rawJson = resp.body?.string().orEmpty(),
                    sourceUrl = indexUrl.trim(),
                    expectedFingerprint = expectedFingerprint,
                    requireValidSignature = true
                )
                SubscribedStore(
                    id = parsed.id,
                    name = parsed.name,
                    description = parsed.description,
                    publisher = parsed.publisher,
                    indexUrl = indexUrl.trim(),
                    protocol = parsed.protocol,
                    pinnedFingerprintSha256 = parsed.fingerprintSha256.ifBlank { expectedFingerprint },
                    verified = parsed.verified,
                    enabled = true,
                    allowSilentUpdates = false,
                    isBuiltIn = false
                )
            }
        }
    }

    suspend fun createHostedStore(
        serverBaseUrl: String,
        slug: String,
        name: String,
        publisher: String,
        description: String
    ): Result<CreatedStoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("slug", slug.trim().lowercase())
                put("name", name.trim())
                put("publisher", publisher.trim())
                put("description", description.trim())
            }
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/v1/stores")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!resp.isSuccessful) error(json.optString("error", "HTTP ${resp.code}"))
                val s = json.getJSONObject("store")
                CreatedStoreResult(
                    slug = s.getString("slug"),
                    name = s.getString("name"),
                    indexUrl = s.getString("indexUrl"),
                    deepLink = s.optString("deepLink", ""),
                    fingerprintSha256 = s.optString("fingerprintSha256", ""),
                    ownerApiKey = json.getString("ownerApiKey")
                )
            }
        }
    }

    suspend fun publishApp(
        serverBaseUrl: String,
        storeSlug: String,
        ownerApiKey: String,
        packageName: String,
        name: String,
        developer: String,
        summary: String,
        category: String,
        versionCode: Long,
        versionName: String,
        apkUrl: String,
        sha256: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("packageName", packageName.trim())
                put("name", name.trim())
                put("developer", developer.trim())
                put("summary", summary.trim())
                put("category", category.trim().ifBlank { "Utilities" })
                put(
                    "release",
                    JSONObject().apply {
                        put("versionCode", versionCode)
                        put("versionName", versionName.trim())
                        put("apkUrl", apkUrl.trim())
                        put("sha256", sha256.trim())
                    }
                )
            }
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/v1/stores/${storeSlug.trim()}/apps")
                .header("X-Store-Api-Key", ownerApiKey.trim())
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    error(err?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}")
                }
            }
        }
    }

    /** Built-in Wannlabs core apps so Wannamia Store is immediately useful even offline. */
    fun builtinFallbackApps(): List<StoreApp> = listOf(
        StoreApp(
            packageName = "com.wannlabs.emma",
            name = "Olvie AI & OS Shell",
            summary = "AI-native launcher, Control Center, voice assistant, dialer, SMS, camera, files & passkeys.",
            description = "Core Wannamia OS shell powered by Wannlabs Olvie. Runs with native system controls on Wannamia OS and full assistant mode on any Android phone.",
            category = "System",
            developer = "Wannlabs",
            license = "MIT",
            storeId = "official",
            storeName = "Wannamia Official Store",
            storeVerified = true,
            releases = listOf(
                AppRelease(
                    versionCode = 32,
                    versionName = "1.21.0",
                    apkUrl = "https://wannlabs.com/downloads/Wannlabs-Olvie.apk",
                    sha256 = "",
                    releaseNotes = "GrapheneOS & Android 15/16 Enhanced Confirmation Mode recovery UX, 1-tap Allow Restricted Settings helper, Setup Wizard RoleManager fix & PACKAGE_SOURCE_STORE sessions."
                )
            )
        ),
        StoreApp(
            packageName = "com.wannlabs.mail",
            name = "Wannlabs Mail",
            summary = "Private email integrated with Wannlabs Mail & Olvie AI.",
            category = "Communication",
            developer = "Wannlabs",
            license = "MIT",
            storeId = "official",
            storeName = "Wannamia Official Store",
            storeVerified = true,
            releases = listOf(
                AppRelease(
                    versionCode = 1,
                    versionName = "1.0.0",
                    apkUrl = "https://wannlabs.com/downloads/Wannlabs-Mail-latest.apk"
                )
            )
        ),
        StoreApp(
            packageName = "com.wannlabs.calendar",
            name = "Wannlabs Calendar",
            summary = "Smart scheduling synced with Olvie voice & Wannamia Lock Screen.",
            category = "Productivity",
            developer = "Wannlabs",
            license = "MIT",
            storeId = "official",
            storeName = "Wannamia Official Store",
            storeVerified = true,
            releases = listOf(
                AppRelease(
                    versionCode = 1,
                    versionName = "1.0.0",
                    apkUrl = "https://wannlabs.com/downloads/Wannlabs-Calendar-latest.apk"
                )
            )
        )
    )
}
