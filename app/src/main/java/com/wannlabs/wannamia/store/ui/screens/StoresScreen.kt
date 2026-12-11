package com.wannlabs.wannamia.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.protocol.SubscribedStore
import com.wannlabs.wannamia.store.ui.StoreUiState
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@Composable
fun StoresScreen(
    state: StoreUiState,
    onAddStore: (url: String, fingerprint: String) -> Unit,
    onToggleEnabled: (storeId: String, enabled: Boolean) -> Unit,
    onToggleSilent: (storeId: String, allow: Boolean) -> Unit,
    onRemoveStore: (storeId: String) -> Unit
) {
    var storeUrl by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }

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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add Any Third-Party App Store",
                    color = WannamiaColors.Amber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "Paste any signed Wannamia store URL (wannamia-store-v1) or F-Droid index-v2.json URL.",
                    color = WannamiaColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = storeUrl,
                    onValueChange = { storeUrl = it },
                    placeholder = { Text("https://store.example.com/index.json") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fingerprint,
                    onValueChange = { fingerprint = it },
                    placeholder = { Text("Optional Ed25519 SHA-256 fingerprint") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (storeUrl.isNotBlank()) {
                            onAddStore(storeUrl.trim(), fingerprint.trim())
                            storeUrl = ""
                            fingerprint = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text(" Verify & Subscribe Store", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        items(state.stores, key = { it.id }) { store ->
            StoreCard(
                store = store,
                isWannamiaOs = state.osStatus.isWannamiaOs,
                onToggleEnabled = { onToggleEnabled(store.id, it) },
                onToggleSilent = { onToggleSilent(store.id, it) },
                onRemove = { onRemoveStore(store.id) }
            )
        }
    }
}

@Composable
private fun StoreCard(
    store: SubscribedStore,
    isWannamiaOs: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSilent: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WannamiaColors.Surface)
            .border(1.dp, WannamiaColors.Border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(store.name, color = WannamiaColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("${store.publisher} · ${store.protocol.name}", color = WannamiaColors.Amber, fontSize = 11.sp)
            }
            Switch(checked = store.enabled, onCheckedChange = onToggleEnabled)
        }
        Text(store.description, color = WannamiaColors.TextSecondary, fontSize = 12.sp)
        Text(
            text = store.indexUrl,
            color = WannamiaColors.TextSecondary.copy(alpha = 0.7f),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
        if (store.pinnedFingerprintSha256.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = WannamiaColors.Emerald)
                Text(
                    text = " Key: ${store.pinnedFingerprintSha256.take(18)}…",
                    color = WannamiaColors.Emerald,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isWannamiaOs) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Silent OS Updates", color = WannamiaColors.TextSecondary, fontSize = 12.sp)
                    Switch(checked = store.allowSilentUpdates, onCheckedChange = onToggleSilent)
                }
            } else {
                Text("Standard APK verification", color = WannamiaColors.TextSecondary, fontSize = 11.sp)
            }
            if (!store.isBuiltIn) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove store", tint = WannamiaColors.Coral)
                }
            }
        }
    }
}
