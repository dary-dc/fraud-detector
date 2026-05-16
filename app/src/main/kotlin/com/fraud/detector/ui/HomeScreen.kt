package com.fraud.detector.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenHistory: () -> Unit,
    onOpenLists: () -> Unit,
    onOpenSimulator: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var perms by rememberPermissionState()

    val refresh = { perms = read(context) }

    val runtimeLauncher = rememberRuntimePermissionLauncher(refresh)
    val overlayLauncher = rememberOverlayLauncher(refresh)
    val roleLauncher = rememberRoleLauncher(refresh)

    Scaffold(topBar = { TopAppBar(title = { Text("Fraud Detector") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(
                ready = perms.allReady,
                summary = if (perms.allReady) "Active. Calls are being screened on-device." else "Setup required.",
            )

            if (!perms.allReady) {
                Card(colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Required permissions", style = MaterialTheme.typography.titleMedium)
                        PermRow("Phone, call log, contacts, mic", perms.phoneState && perms.callLog && perms.contacts && perms.recordAudio) {
                            runtimeLauncher.launch(runtimePermissions)
                        }
                        PermRow("Notifications", perms.notifications) {
                            runtimeLauncher.launch(runtimePermissions)
                        }
                        PermRow("Overlay (warning during ringing)", perms.overlay) {
                            overlayLauncher.launch(overlayIntent(context))
                        }
                        PermRow("Default call screening app", perms.isDefaultScreener) {
                            roleIntent(context)?.let { roleLauncher.launch(it) }
                        }
                    }
                }
            }

            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("On-device models", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Speech-to-text and synthetic-voice models are loaded from the app's " +
                            "internal storage at first run. See the README for installing them. " +
                            "Without models the app still scores calls using metadata + scam-keyword rules.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) { Text("Call history") }
            OutlinedButton(onClick = onOpenLists, modifier = Modifier.fillMaxWidth()) { Text("Block / allow lists") }
            // Only present in debug builds — exposes the fixture replay
            // harness for fast smoke-testing without a real call.
            if (onOpenSimulator != null) {
                OutlinedButton(onClick = onOpenSimulator, modifier = Modifier.fillMaxWidth()) {
                    Text("Simulator (debug)")
                }
            }
        }
    }
}

@Composable
private fun StatusCard(ready: Boolean, summary: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (ready) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (ready) "Protected" else "Not protected",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(summary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean, onGrant: () -> Unit) {
    Row(
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label, modifier = Modifier.padding(end = 8.dp))
        if (granted) Text("OK", color = MaterialTheme.colorScheme.primary)
        else Button(onClick = onGrant) { Text("Grant") }
    }
}
