package com.wannlabs.wannamia.store

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.wannlabs.wannamia.store.installer.InstallResultReceiver
import com.wannlabs.wannamia.store.ui.StoreViewModel
import com.wannlabs.wannamia.store.ui.screens.AppDetailSheet
import com.wannlabs.wannamia.store.ui.screens.DiscoverScreen
import com.wannlabs.wannamia.store.ui.screens.PublishScreen
import com.wannlabs.wannamia.store.ui.screens.StoreLoginScreen
import com.wannlabs.wannamia.store.ui.screens.StoresScreen
import com.wannlabs.wannamia.store.ui.screens.UpdatesScreen
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors
import com.wannlabs.wannamia.store.ui.theme.WannamiaStoreTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: StoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.dataString?.let { viewModel.handleDeepLink(it) }
        lifecycleScope.launch {
            InstallResultReceiver.pendingConfirmations.collect { pending ->
                runCatching { startActivity(pending.confirmIntent) }
            }
        }
        setContent {
            WannamiaStoreTheme {
                WannamiaStoreRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        InstallResultReceiver.foregroundActivityConsuming = true
        viewModel.refreshInstalledApps()
    }

    override fun onPause() {
        InstallResultReceiver.foregroundActivityConsuming = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { viewModel.handleDeepLink(it) }
    }
}

@Composable
private fun WannamiaStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var showOptionalLogin by remember { mutableStateOf(false) }

    val mustLogin = BuildConfig.REQUIRE_ACCOUNT_LOGIN && !state.isSignedIn
    if (mustLogin || (showOptionalLogin && !state.isSignedIn)) {
        StoreLoginScreen(
            authLoading = state.authLoading,
            authError = state.authError,
            authNotice = state.authNotice,
            allowSkip = !BuildConfig.REQUIRE_ACCOUNT_LOGIN,
            onSkip = { showOptionalLogin = false },
            onSignIn = viewModel::signIn,
            onSignUp = viewModel::signUpFree,
            onRequestOtp = viewModel::requestEmailOtp,
            onVerifyOtp = viewModel::verifyEmailOtp
        )
        return
    }

    Scaffold(
        containerColor = WannamiaColors.Bg,
        bottomBar = {
            NavigationBar(containerColor = WannamiaColors.Surface) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Rounded.Explore, contentDescription = null) },
                    label = { Text("Discover") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                    label = { Text("Stores") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
                    label = { Text("Updates") }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Rounded.Publish, contentDescription = null) },
                    label = { Text("Publish") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(WannamiaColors.Bg)
                .padding(padding)
        ) {
            // Signed-in Wannlabs Account Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WannamiaColors.Surface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_wannlabs_logo),
                    contentDescription = "Wannlabs",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.isSignedIn) state.session?.email.orEmpty() else "Wannamia Open Store · F-Droid Edition",
                    color = WannamiaColors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state.isSignedIn) {
                    IconButton(onClick = viewModel::signOut, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Logout, "Sign Out", tint = WannamiaColors.Amber, modifier = Modifier.size(18.dp))
                    }
                } else {
                    TextButton(onClick = { showOptionalLogin = true }) {
                        Icon(Icons.Rounded.Login, null, tint = WannamiaColors.Amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sign In", color = WannamiaColors.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Clean non-overlapping Dark Ember status banner
            state.statusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = WannamiaColors.SurfaceWarm,
                    border = BorderStroke(1.dp, WannamiaColors.Orange.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = banner,
                            color = WannamiaColors.TextPrimary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearBanner() }) {
                            Text("OK", color = WannamiaColors.Amber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (tab) {
                    0 -> DiscoverScreen(
                        state = state,
                        onQueryChange = viewModel::setSearchQuery,
                        onCategorySelect = viewModel::setCategory,
                        onRefresh = viewModel::refreshAll,
                        onSelectApp = viewModel::selectApp,
                        onInstall = viewModel::installApp,
                        onOpen = viewModel::openInstalledApp
                    )
                    1 -> StoresScreen(
                        state = state,
                        onAddStore = viewModel::addExternalStore,
                        onToggleEnabled = viewModel::toggleStore,
                        onToggleSilent = viewModel::toggleSilentUpdates,
                        onRemoveStore = viewModel::removeStore
                    )
                    2 -> UpdatesScreen(
                        state = state,
                        onInstall = viewModel::installApp,
                        onRefresh = viewModel::refreshAll
                    )
                    3 -> PublishScreen(
                        state = state,
                        onUpdateServerUrl = viewModel::updateServerBaseUrl,
                        onCreateStore = viewModel::createHostedStore,
                        onPublishApp = viewModel::publishApp
                    )
                }
            }
        }

        state.selectedApp?.let { app ->
            AppDetailSheet(
                app = app,
                installed = state.installed[app.packageName],
                onDismiss = { viewModel.selectApp(null) },
                onInstall = { viewModel.installApp(app) },
                onOpen = { viewModel.openInstalledApp(app.packageName) },
                onOpenAppInfo = { viewModel.openAppInfo(app.packageName) },
                onUninstall = { viewModel.uninstallApp(app.packageName) }
            )
        }
    }
}
