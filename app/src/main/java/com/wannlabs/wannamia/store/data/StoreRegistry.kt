package com.wannlabs.wannamia.store.data

import android.content.Context
import com.wannlabs.wannamia.store.protocol.StoreProtocol
import com.wannlabs.wannamia.store.protocol.SubscribedStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists the user's subscribed Open App Stores (Official Wannamia Store + any community,
 * F-Droid, enterprise, or creator-run stores added by URL or QR code).
 */
class StoreRegistry(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun getServerBaseUrl(): String =
        prefs.getString(KEY_SERVER_BASE_URL, DEFAULT_SERVER_BASE_URL)?.trim().orEmpty()
            .ifBlank { DEFAULT_SERVER_BASE_URL }

    fun setServerBaseUrl(url: String) {
        prefs.edit().putString(KEY_SERVER_BASE_URL, url.trim().trimEnd('/')).apply()
    }

    fun listStores(): List<SubscribedStore> {
        val raw = prefs.getString(KEY_STORES_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultStores()
            saveStores(defaults)
            return defaults
        }
        return runCatching { json.decodeFromString<List<SubscribedStore>>(raw) }
            .getOrElse { defaultStores() }
    }

    fun addOrUpdateStore(store: SubscribedStore): List<SubscribedStore> {
        val existing = listStores()
        val updated = existing.filterNot {
            it.id == store.id || it.indexUrl.equals(store.indexUrl, ignoreCase = true)
        } + store
        saveStores(updated)
        return updated
    }

    fun toggleStoreEnabled(storeId: String, enabled: Boolean): List<SubscribedStore> {
        val updated = listStores().map {
            if (it.id == storeId) it.copy(enabled = enabled) else it
        }
        saveStores(updated)
        return updated
    }

    fun toggleSilentUpdates(storeId: String, allow: Boolean): List<SubscribedStore> {
        val updated = listStores().map {
            if (it.id == storeId) it.copy(allowSilentUpdates = allow) else it
        }
        saveStores(updated)
        return updated
    }

    fun removeStore(storeId: String): List<SubscribedStore> {
        val updated = listStores().filterNot { it.id == storeId && !it.isBuiltIn }
        saveStores(updated)
        return updated
    }

    private fun saveStores(stores: List<SubscribedStore>) {
        prefs.edit().putString(KEY_STORES_JSON, json.encodeToString(stores)).apply()
    }

    private fun defaultStores(): List<SubscribedStore> = listOf(
        SubscribedStore(
            id = "official",
            name = "Wannamia Official Store",
            description = "Official Wannlabs apps (Olvie OS Shell, Mail, Calendar) & verified releases",
            publisher = "Wannlabs",
            indexUrl = "${getServerBaseUrl()}/stores/official/index.json",
            protocol = StoreProtocol.WANNAMIA_V1,
            verified = true,
            enabled = true,
            allowSilentUpdates = true,
            isBuiltIn = true
        ),
        SubscribedStore(
            id = "fdroid-official",
            name = "F-Droid Open Source",
            description = "Thousands of free & open-source Android apps built reproducibly from source",
            publisher = "F-Droid",
            indexUrl = "https://f-droid.org/repo/index-v2.json",
            protocol = StoreProtocol.FDROID_V2,
            pinnedFingerprintSha256 = "43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab",
            verified = true,
            enabled = false,
            allowSilentUpdates = false,
            isBuiltIn = false
        ),
        SubscribedStore(
            id = "izzyondroid",
            name = "IzzyOnDroid",
            description = "Curated third-party F-Droid repo tracking open-source GitHub releases",
            publisher = "IzzySoft",
            indexUrl = "https://apt.izzysoft.de/fdroid/repo/index-v2.json",
            protocol = StoreProtocol.FDROID_V2,
            pinnedFingerprintSha256 = "3bf0d6abfeae2f401707b6d966be743bf0eee49c2561b9ba39073711f628937a",
            verified = true,
            enabled = false,
            allowSilentUpdates = false,
            isBuiltIn = false
        )
    )

    companion object {
        private const val PREFS_NAME = "wannamia_store_registry"
        private const val KEY_STORES_JSON = "subscribed_stores_v1"
        private const val KEY_SERVER_BASE_URL = "server_base_url"
        const val DEFAULT_SERVER_BASE_URL = "https://store.wannlabs.com"
        const val DEFAULT_OTA_BASE_URL = "https://store.wannlabs.com/api/v1/ota"
    }
}
