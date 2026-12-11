package com.wannlabs.wannamia.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.ui.StoreUiState
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@Composable
fun PublishScreen(
    state: StoreUiState,
    onUpdateServerUrl: (String) -> Unit,
    onCreateStore: (slug: String, name: String, publisher: String, description: String) -> Unit,
    onPublishApp: (
        slug: String,
        apiKey: String,
        pkg: String,
        name: String,
        dev: String,
        summary: String,
        category: String,
        versionCode: Long,
        versionName: String,
        apkUrl: String,
        sha256: String
    ) -> Unit
) {
    var serverUrl by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var slug by remember { mutableStateOf("") }
    var storeName by remember { mutableStateOf("") }
    var publisher by remember { mutableStateOf("") }
    var storeDesc by remember { mutableStateOf("") }

    var pubSlug by remember(state.lastCreatedStore) { mutableStateOf(state.lastCreatedStore?.slug.orEmpty()) }
    var pubKey by remember(state.lastCreatedStore) { mutableStateOf(state.lastCreatedStore?.ownerApiKey.orEmpty()) }
    var pkgName by remember { mutableStateOf("") }
    var appName by remember { mutableStateOf("") }
    var appDev by remember { mutableStateOf("") }
    var appSummary by remember { mutableStateOf("") }
    var versionCode by remember { mutableStateOf("1") }
    var versionName by remember { mutableStateOf("1.0.0") }
    var apkUrl by remember { mutableStateOf("") }
    var sha256 by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(WannamiaColors.Surface)
                    .border(1.dp, WannamiaColors.Border, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Wannamia Store Cloud Endpoint", color = WannamiaColors.Amber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onUpdateServerUrl(serverUrl) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange)
                ) { Text("Save Server URL") }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(WannamiaColors.SurfaceWarm)
                    .border(1.dp, WannamiaColors.Amber.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Launch Your Own App Store", color = WannamiaColors.Amber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                OutlinedTextField(value = slug, onValueChange = { slug = it }, placeholder = { Text("Store slug (e.g. my-arcade)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = storeName, onValueChange = { storeName = it }, placeholder = { Text("Store display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = publisher, onValueChange = { publisher = it }, placeholder = { Text("Publisher / studio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = storeDesc, onValueChange = { storeDesc = it }, placeholder = { Text("What apps does your store curate?") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onCreateStore(slug, storeName, publisher, storeDesc) },
                    enabled = slug.isNotBlank() && storeName.isNotBlank() && publisher.isNotBlank() && storeDesc.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Generate Ed25519 Keys & Launch Store") }

                state.lastCreatedStore?.let { created ->
                    Text(
                        text = "Created: ${created.indexUrl}\nAPI Key: ${created.ownerApiKey}",
                        color = WannamiaColors.Emerald,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(WannamiaColors.Surface)
                    .border(1.dp, WannamiaColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("2. Publish an App Release", color = WannamiaColors.Amber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                OutlinedTextField(value = pubSlug, onValueChange = { pubSlug = it }, placeholder = { Text("Store slug") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pubKey, onValueChange = { pubKey = it }, placeholder = { Text("Owner API Key (wms_...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pkgName, onValueChange = { pkgName = it }, placeholder = { Text("Package (com.studio.app)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = appName, onValueChange = { appName = it }, placeholder = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = appDev, onValueChange = { appDev = it }, placeholder = { Text("Developer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = appSummary, onValueChange = { appSummary = it }, placeholder = { Text("Short summary") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = versionCode, onValueChange = { versionCode = it }, placeholder = { Text("Version code (1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = versionName, onValueChange = { versionName = it }, placeholder = { Text("Version name (1.0.0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = apkUrl, onValueChange = { apkUrl = it }, placeholder = { Text("HTTPS APK URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sha256, onValueChange = { sha256 = it }, placeholder = { Text("APK SHA-256 (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        onPublishApp(
                            pubSlug, pubKey, pkgName, appName, appDev, appSummary,
                            "Utilities", versionCode.toLongOrNull() ?: 1L, versionName, apkUrl, sha256
                        )
                    },
                    enabled = pubSlug.isNotBlank() && pubKey.isNotBlank() && pkgName.isNotBlank() && apkUrl.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign & Publish to Store") }
            }
        }
    }
}
