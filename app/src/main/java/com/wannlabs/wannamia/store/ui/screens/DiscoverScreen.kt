package com.wannlabs.wannamia.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.protocol.InstalledAppStatus
import com.wannlabs.wannamia.store.protocol.StoreApp
import com.wannlabs.wannamia.store.ui.StoreUiState
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@Composable
fun DiscoverScreen(
    state: StoreUiState,
    onQueryChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectApp: (StoreApp) -> Unit,
    onInstall: (StoreApp) -> Unit,
    onOpen: (String) -> Unit
) {
    val categories = listOf("All") + state.apps.map { it.category }.distinct().sorted()
    val filtered = state.apps.filter { app ->
        val matchesCat = state.selectedCategory == "All" || app.category.equals(state.selectedCategory, true)
        val q = state.searchQuery.trim().lowercase()
        val matchesQuery = q.isBlank() ||
            app.name.lowercase().contains(q) ||
            app.summary.lowercase().contains(q) ||
            app.packageName.lowercase().contains(q) ||
            app.storeName.lowercase().contains(q)
        matchesCat && matchesQuery
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(listOf(WannamiaColors.SurfaceWarm, WannamiaColors.Surface))
                    )
                    .border(1.dp, WannamiaColors.Amber.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.osStatus.isWannamiaOs) "Wannamia OS · Open Store" else "Wannamia Open App Store",
                            color = WannamiaColors.Amber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${state.stores.count { it.enabled }} Active Stores · ${state.apps.size} Apps",
                            color = WannamiaColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.osStatus.hasPrivilegedInstaller)
                                "Privileged silent installs active"
                            else
                                "Verified SHA-256 & Ed25519 federated installs",
                            color = WannamiaColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh stores", tint = WannamiaColors.Amber)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Search apps across all subscribed stores…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { onCategorySelect(cat) },
                        label = { Text(cat, fontSize = 12.sp) }
                    )
                }
            }
        }

        if (state.isRefreshing) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = WannamiaColors.Orange) }
        }

        items(filtered, key = { "${it.storeId}:${it.packageName}" }) { app ->
            AppCardRow(
                app = app,
                installed = state.installed[app.packageName],
                progress = state.downloadProgress[app.packageName],
                onClick = { onSelectApp(app) },
                onInstall = { onInstall(app) },
                onOpen = { onOpen(app.packageName) }
            )
        }
    }
}

@Composable
private fun AppCardRow(
    app: StoreApp,
    installed: InstalledAppStatus?,
    progress: Float?,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onOpen: () -> Unit
) {
    val latest = app.latestRelease
    val needsUpdate = installed != null && latest != null && latest.versionCode > installed.installedVersionCode

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WannamiaColors.Surface)
            .border(1.dp, WannamiaColors.Border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(WannamiaColors.Orange.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Apps, contentDescription = null, tint = WannamiaColors.Amber)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.name,
                        color = WannamiaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (app.storeVerified) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.Verified,
                            contentDescription = "Verified store",
                            tint = WannamiaColors.Emerald,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = app.summary.ifBlank { app.packageName },
                    color = WannamiaColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${app.storeName} · ${latest?.versionName?.let { "v$it" } ?: "—"} · ${app.license}",
                    color = WannamiaColors.Amber.copy(alpha = 0.85f),
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    if (installed != null && !needsUpdate) onOpen() else onInstall()
                },
                enabled = progress == null && latest != null,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (installed != null && !needsUpdate) Color(0xFF27272A) else WannamiaColors.Orange
                )
            ) {
                Text(
                    text = when {
                        progress != null -> "${(progress * 100).toInt()}%"
                        needsUpdate -> "Update"
                        installed != null -> "Open"
                        else -> "Get"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = WannamiaColors.Amber
            )
        }
    }
}
