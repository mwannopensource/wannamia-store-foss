package com.wannlabs.wannamia.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.protocol.StoreApp
import com.wannlabs.wannamia.store.ui.StoreUiState
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@Composable
fun UpdatesScreen(
    state: StoreUiState,
    onInstall: (StoreApp) -> Unit,
    onRefresh: () -> Unit
) {
    val updatesAvailable = state.apps.filter { app ->
        val inst = state.installed[app.packageName]
        val latest = app.latestRelease
        inst != null && latest != null && latest.versionCode > inst.installedVersionCode
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(WannamiaColors.SurfaceWarm)
                    .border(1.dp, WannamiaColors.Amber.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Wannamia OS System", color = WannamiaColors.Amber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = state.osStatus.osVersion,
                    color = WannamiaColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                Text(
                    text = "Device: ${state.osStatus.deviceCodename.ifBlank { "Android" }} · Privileged Installer: ${if (state.osStatus.hasPrivilegedInstaller) "Active" else "User Mode"}",
                    color = WannamiaColors.TextSecondary,
                    fontSize = 12.sp
                )
                val ota = state.otaRelease
                if (ota != null) {
                    Text(
                        text = "Latest OTA: Wannamia OS ${ota.version} (${ota.codename}) — ${ota.notes}",
                        color = WannamiaColors.Emerald,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange)
                ) {
                    Text("Check All Stores & OS OTA")
                }
            }
        }

        if (updatesAvailable.isEmpty()) {
            item {
                Text(
                    text = "All installed apps from your subscribed stores are up to date.",
                    color = WannamiaColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(updatesAvailable, key = { "${it.storeId}:${it.packageName}" }) { app ->
                val inst = state.installed[app.packageName]
                val latest = app.latestRelease
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(WannamiaColors.Surface)
                        .border(1.dp, WannamiaColors.Border, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.name, color = WannamiaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "v${inst?.installedVersionName} → v${latest?.versionName} (${app.storeName})",
                            color = WannamiaColors.Amber,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = { onInstall(app) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange)
                    ) {
                        Text("Update")
                    }
                }
            }
        }
    }
}
