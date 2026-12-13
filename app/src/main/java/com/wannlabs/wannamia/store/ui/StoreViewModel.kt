package com.wannlabs.wannamia.store.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wannlabs.wannamia.store.BuildConfig
import com.wannlabs.wannamia.store.data.CreatedStoreResult
import com.wannlabs.wannamia.store.data.FederatedCatalogRepository
import com.wannlabs.wannamia.store.data.StoreAuthResult
import com.wannlabs.wannamia.store.data.StoreRegistry
import com.wannlabs.wannamia.store.data.WannamiaOsBridge
import com.wannlabs.wannamia.store.data.WannamiaOsStatus
import com.wannlabs.wannamia.store.data.WannlabsAuthClient
import com.wannlabs.wannamia.store.data.WannlabsSession
import com.wannlabs.wannamia.store.installer.InstallOutcome
import com.wannlabs.wannamia.store.installer.InstallResultReceiver
import com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller
import com.wannlabs.wannamia.store.protocol.DeepLinkAction
import com.wannlabs.wannamia.store.protocol.InstalledAppStatus
import com.wannlabs.wannamia.store.protocol.OtaReleaseInfo
import com.wannlabs.wannamia.store.protocol.StoreApp
import com.wannlabs.wannamia.store.protocol.StoreManifestParser
import com.wannlabs.wannamia.store.protocol.SubscribedStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class StoreUiState(
    val osStatus: WannamiaOsStatus,
    val session: WannlabsSession? = null,
    val authLoading: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val stores: List<SubscribedStore> = emptyList(),
    val apps: List<StoreApp> = emptyList(),
    val installed: Map<String, InstalledAppStatus> = emptyMap(),
    val otaRelease: OtaReleaseInfo? = null,
    val serverBaseUrl: String = StoreRegistry.DEFAULT_SERVER_BASE_URL,
    val searchQuery: String = "",
    val selectedCategory: String = "All",
    val selectedApp: StoreApp? = null,
    val downloadProgress: Map<String, Float> = emptyMap(),
    val isRefreshing: Boolean = false,
    val statusBanner: String? = null,
    val lastCreatedStore: CreatedStoreResult? = null
) {
    val isSignedIn: Boolean get() = session != null
}

class StoreViewModel(application: Application) : AndroidViewModel(application) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val authClient = WannlabsAuthClient(application, httpClient)
    private val registry = StoreRegistry(application)
    private val catalogRepo = FederatedCatalogRepository(httpClient)
    private val installer = WannamiaPackageInstaller(httpClient)

    private val _state = MutableStateFlow(
        StoreUiState(
            osStatus = WannamiaOsBridge.inspectRuntime(application),
            session = authClient.getSavedSession(),
            stores = registry.listStores(),
            apps = catalogRepo.builtinFallbackApps(),
            installed = installer.inspectInstalledApps(application),
            serverBaseUrl = registry.getServerBaseUrl()
        )
    )
    val state: StateFlow<StoreUiState> = _state.asStateFlow()

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(authLoading = true, authError = null, authNotice = null) }
            handleAuthResult(authClient.signInWithPassword(email, password))
        }
    }

    fun signUpFree(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(authLoading = true, authError = null, authNotice = null) }
            handleAuthResult(authClient.signUpFree(email, password))
        }
    }

    fun requestEmailOtp(email: String) {
        viewModelScope.launch {
            _state.update { it.copy(authLoading = true, authError = null, authNotice = null) }
            handleAuthResult(authClient.requestEmailOtp(email))
        }
    }

    fun verifyEmailOtp(email: String, code: String) {
        viewModelScope.launch {
            _state.update { it.copy(authLoading = true, authError = null, authNotice = null) }
            handleAuthResult(authClient.verifyEmailOtp(email, code))
        }
    }

    fun signOut() {
        authClient.signOut()
        _state.update { it.copy(session = null, authError = null, authNotice = null, selectedApp = null) }
    }

    private fun handleAuthResult(result: StoreAuthResult) {
        when (result) {
            is StoreAuthResult.Authenticated -> {
                _state.update {
                    it.copy(
                        session = result.session,
                        authLoading = false,
                        authError = null,
                        authNotice = null,
                        statusBanner = "Signed in as ${result.session.email}"
                    )
                }
                refreshAll()
            }
            is StoreAuthResult.ConfirmationNeeded -> {
                _state.update { it.copy(authLoading = false, authError = null, authNotice = result.message) }
            }
            is StoreAuthResult.Error -> {
                _state.update { it.copy(authLoading = false, authError = result.message, authNotice = null) }
            }
        }
    }

    init {
        viewModelScope.launch {
            InstallResultReceiver.events.collect { ev ->
                val installed = installer.inspectInstalledApps(getApplication())
                _state.update {
                    it.copy(
                        installed = installed,
                        downloadProgress = it.downloadProgress - ev.packageName,
                        statusBanner = ev.message
                    )
                }
            }
        }
        refreshAll()
    }

    fun setSearchQuery(q: String) {
        _state.update { it.copy(searchQuery = q) }
    }

    fun setCategory(category: String) {
        _state.update { it.copy(selectedCategory = category) }
    }

    fun selectApp(app: StoreApp?) {
        _state.update { it.copy(selectedApp = app) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    fun updateServerBaseUrl(url: String) {
        registry.setServerBaseUrl(url)
        _state.update { it.copy(serverBaseUrl = registry.getServerBaseUrl(), statusBanner = "Store server updated") }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            val currentStores = registry.listStores()
            val merged = mutableListOf<StoreApp>()
            var fetchedAnyOfficial = false

            for (store in currentStores.filter { it.enabled }) {
                val res = catalogRepo.fetchStoreManifest(store)
                res.onSuccess { manifest ->
                    if (store.id == "official") fetchedAnyOfficial = true
                    merged.addAll(manifest.apps)
                }
            }

            if (!fetchedAnyOfficial) {
                val existingPkgs = merged.map { it.packageName }.toSet()
                merged.addAll(0, catalogRepo.builtinFallbackApps().filterNot { it.packageName in existingPkgs })
            }

            val installed = installer.inspectInstalledApps(getApplication())
            val ota = WannamiaOsBridge.checkOtaUpdate(
                httpClient = httpClient,
                otaBaseUrl = "${registry.getServerBaseUrl()}/api/v1/ota"
            )

            _state.update {
                it.copy(
                    stores = currentStores,
                    apps = merged,
                    installed = installed,
                    otaRelease = ota,
                    isRefreshing = false
                )
            }
        }
    }

    fun handleDeepLink(rawUri: String) {
        when (val action = StoreManifestParser.parseDeepLink(rawUri, allowLocalHttp = BuildConfig.DEBUG)) {
            is DeepLinkAction.AddStore -> addExternalStore(action.indexUrl, action.fingerprintSha256)
            is DeepLinkAction.OpenApp -> {
                val match = _state.value.apps.firstOrNull { it.packageName == action.packageName }
                if (match != null) selectApp(match)
                else _state.update { it.copy(statusBanner = "App ${action.packageName} not in subscribed stores yet") }
            }
            null -> Unit
        }
    }

    fun addExternalStore(indexUrl: String, expectedFingerprint: String = "") {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, statusBanner = "Verifying app store manifest…") }
            catalogRepo.probeAndSubscribeStore(indexUrl, expectedFingerprint)
                .onSuccess { store ->
                    val next = registry.addOrUpdateStore(store)
                    _state.update {
                        it.copy(stores = next, statusBanner = "Added store: ${store.name}")
                    }
                    refreshAll()
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isRefreshing = false, statusBanner = err.message ?: "Failed to add store")
                    }
                }
        }
    }

    fun toggleStore(storeId: String, enabled: Boolean) {
        val next = registry.toggleStoreEnabled(storeId, enabled)
        _state.update { it.copy(stores = next) }
        refreshAll()
    }

    fun toggleSilentUpdates(storeId: String, allow: Boolean) {
        val next = registry.toggleSilentUpdates(storeId, allow)
        _state.update { it.copy(stores = next) }
    }

    fun removeStore(storeId: String) {
        val next = registry.removeStore(storeId)
        _state.update { it.copy(stores = next, statusBanner = "Removed store") }
        refreshAll()
    }

    fun installApp(app: StoreApp) {
        if (BuildConfig.REQUIRE_ACCOUNT_LOGIN && !_state.value.isSignedIn) {
            _state.update { it.copy(statusBanner = "Sign in to your Wannlabs account to install apps.") }
            return
        }
        val release = app.latestRelease ?: return
        val pkg = app.packageName
        viewModelScope.launch {
            _state.update { it.copy(downloadProgress = it.downloadProgress + (pkg to 0.02f)) }
            val outcome = installer.downloadAndInstall(
                context = getApplication(),
                packageName = pkg,
                appLabel = app.name,
                release = release,
                expectedSigningCertSha256 = app.apkSigningCertSha256,
                installedStatus = _state.value.installed[pkg],
                onProgress = { pct ->
                    _state.update { it.copy(downloadProgress = it.downloadProgress + (pkg to pct)) }
                }
            )
            when (outcome) {
                InstallOutcome.Submitted -> _state.update {
                    it.copy(statusBanner = "Installing ${app.name}…")
                }
                InstallOutcome.NeedsInstallPermission -> _state.update {
                    it.copy(
                        downloadProgress = it.downloadProgress - pkg,
                        statusBanner = "Allow Wannamia Store to install apps in Settings, then tap Install again"
                    )
                }
                is InstallOutcome.Error -> _state.update {
                    it.copy(
                        downloadProgress = it.downloadProgress - pkg,
                        statusBanner = outcome.message
                    )
                }
            }
        }
    }

    fun openInstalledApp(packageName: String) {
        if (!installer.openApp(getApplication(), packageName)) {
            _state.update { it.copy(statusBanner = "App has no launchable home activity") }
        }
    }

    fun openAppInfo(packageName: String) {
        installer.openAppInfo(getApplication(), packageName)
    }

    fun refreshInstalledApps() {
        val installed = installer.inspectInstalledApps(getApplication())
        _state.update { it.copy(installed = installed) }
    }

    fun uninstallApp(packageName: String) {
        installer.requestUninstall(getApplication(), packageName)
    }

    fun createHostedStore(slug: String, name: String, publisher: String, description: String) {
        viewModelScope.launch {
            catalogRepo.createHostedStore(_state.value.serverBaseUrl, slug, name, publisher, description)
                .onSuccess { created ->
                    _state.update {
                        it.copy(
                            lastCreatedStore = created,
                            statusBanner = "Created store '${created.name}'! Save your API key."
                        )
                    }
                    addExternalStore(created.indexUrl, created.fingerprintSha256)
                }
                .onFailure { err ->
                    _state.update { it.copy(statusBanner = err.message ?: "Store creation failed") }
                }
        }
    }

    fun publishApp(
        storeSlug: String,
        apiKey: String,
        packageName: String,
        name: String,
        developer: String,
        summary: String,
        category: String,
        versionCode: Long,
        versionName: String,
        apkUrl: String,
        sha256: String
    ) {
        viewModelScope.launch {
            catalogRepo.publishApp(
                serverBaseUrl = _state.value.serverBaseUrl,
                storeSlug = storeSlug,
                ownerApiKey = apiKey,
                packageName = packageName,
                name = name,
                developer = developer,
                summary = summary,
                category = category,
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                sha256 = sha256
            ).onSuccess {
                _state.update { it.copy(statusBanner = "Published $name ($versionName) to $storeSlug!") }
                refreshAll()
            }.onFailure { err ->
                _state.update { it.copy(statusBanner = err.message ?: "Publish failed") }
            }
        }
    }
}
