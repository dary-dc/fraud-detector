package com.fraud.detector.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.data.db.CallRecordEntry
import com.fraud.detector.data.repo.ReportCategory
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, onReview: (Long) -> Unit) {
    val context = LocalContext.current
    val locator = (context.applicationContext as FraudDetectorApp).locator
    val records by remember { locator.callHistoryRepo.recent(200) }
        .collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var reporting by remember { mutableStateOf<CallRecordEntry?>(null) }
    var forgetting by remember { mutableStateOf<CallRecordEntry?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Call history") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (records.isEmpty()) {
            Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
                Text("No calls screened yet.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(records, key = { it.id }) { record ->
                    CallRow(
                        record,
                        onReport = { reporting = record },
                        onForget = { forgetting = record },
                        onReview = { onReview(record.id) },
                    )
                }
            }
        }
    }

    reporting?.let { record ->
        ReportDialog(
            number = record.e164 ?: record.rawNumber ?: "Unknown",
            onDismiss = { reporting = null },
            onSubmit = { category ->
                reporting = null
                scope.launch {
                    locator.reportRepo.submit(record.e164, category)
                    snackbar.showSnackbar("Reported. Future calls from this number will be flagged.")
                }
            },
        )
    }

    forgetting?.let { record ->
        val key = record.e164 ?: record.rawNumber
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text("Forget $key?") },
            text = {
                Text(
                    "Wipes reports, history entries, and allow/block-list entries " +
                        "for this number. Useful for testing — the next call from " +
                        "$key is evaluated from scratch.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    forgetting = null
                    scope.launch {
                        if (!key.isNullOrBlank()) {
                            val n = locator.numberAdminRepo.forget(key)
                            snackbar.showSnackbar("Forgot $key ($n rows)")
                        }
                    }
                }) { Text("Forget") }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CallRow(
    r: CallRecordEntry,
    onReport: () -> Unit,
    onForget: () -> Unit,
    onReview: () -> Unit,
) {
    val color = when {
        r.wasBlocked -> MaterialTheme.colorScheme.errorContainer
        r.band == "BLOCKED" || r.band == "HIGH" -> MaterialTheme.colorScheme.errorContainer
        r.band == "ELEVATED" -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                r.e164 ?: r.rawNumber ?: "Unknown",
                style = MaterialTheme.typography.titleMedium,
            )
            val statusPrefix = if (r.wasBlocked) "BLOCKED PRE-RING · " else "${r.band} · "
            Text(
                "${statusPrefix}score ${r.score} · ${DateFormat.getDateTimeInstance().format(Date(r.occurredAt))}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(r.explanation, style = MaterialTheme.typography.bodyMedium)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = onForget) { Text("Forget") }
                OutlinedButton(onClick = onReport) { Text("Report") }
                Button(onClick = onReview) { Text("Review") }
            }
        }
    }
}

@Composable
private fun ReportDialog(
    number: String,
    onDismiss: () -> Unit,
    onSubmit: (ReportCategory) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report $number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Pick the reason:", style = MaterialTheme.typography.bodyMedium)
                ReportCategory.values().forEach { cat ->
                    Text(
                        cat.label(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSubmit(cat) }
                            .padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun ReportCategory.label(): String = when (this) {
    ReportCategory.SCAM -> "Scam (impersonation, payment fraud)"
    ReportCategory.SPAM -> "Spam / unwanted marketing"
    ReportCategory.ROBOCALL -> "Robocall / automated"
    ReportCategory.IMPERSONATION -> "Impersonation (bank, IRS, family)"
    ReportCategory.OTHER -> "Other"
}
