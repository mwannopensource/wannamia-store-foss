package com.wannlabs.wannamia.store.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.protocol.InstalledAppStatus
import com.wannlabs.wannamia.store.protocol.StoreApp
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailSheet(
    app: StoreApp,
    installed: InstalledAppStatus?,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
    onOpenAppInfo: () -> Unit = {},
    onUninstall: () -> Unit
) {
    val latest = app.latestRelease
    val needsUpdate = installed != null && latest != null && latest.versionCode > installed.installedVersionCode

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WannamiaColors.Surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(app.name, color = WannamiaColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "${app.developer.ifBlank { "Community" }} · Source: ${app.storeName}",
                color = WannamiaColors.Amber,
                fontSize = 12.sp
            )
            Text(
                text = app.packageName,
                color = WannamiaColors.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            Text(
                text = app.description.ifBlank { app.summary },
                color = WannamiaColors.TextPrimary,
                fontSize = 14.sp
            )
            if (latest != null) {
                Text(
                    text = "Latest: v${latest.versionName} (code ${latest.versionCode}) · License: ${app.license}",
                    color = WannamiaColors.TextSecondary,
                    fontSize = 12.sp
                )
                if (latest.releaseNotes.isNotBlank()) {
                    Text(
                        text = "What's new: ${latest.releaseNotes}",
                        color = WannamiaColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (latest.sha256.isNotBlank()) {
                    Text(
                        text = "SHA-256: ${latest.sha256.take(24)}…",
                        color = WannamiaColors.Emerald,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }

            if (installed != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WannamiaColors.SurfaceWarm,
                    border = BorderStroke(1.dp, WannamiaColors.Amber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "GrapheneOS / Android 15+ Restricted Settings",
                            color = WannamiaColors.Amber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "If Android blocks Default SMS, Phone, or Accessibility, open App Info → ⋮ (or bottom toggle) → Allow restricted settings.",
                            color = WannamiaColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                        OutlinedButton(
                            onClick = onOpenAppInfo,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open App Info (Allow Restricted Settings)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (installed != null) {
                    OutlinedButton(
                        onClick = onUninstall,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Uninstall")
                    }
                }
                Button(
                    onClick = { if (installed != null && !needsUpdate) onOpen() else onInstall() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WannamiaColors.Orange)
                ) {
                    Text(
                        when {
                            needsUpdate -> "Update Now"
                            installed != null -> "Open App"
                            else -> "Install APK"
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
