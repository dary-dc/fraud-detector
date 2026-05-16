package com.fraud.detector.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.data.db.CallRecordEntry
import com.fraud.detector.data.db.NumberListKind
import com.fraud.detector.data.repo.ReportCategory
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(recordId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val locator = (context.applicationContext as FraudDetectorApp).locator
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var record by remember { mutableStateOf<CallRecordEntry?>(null) }
    var confirmForget by remember { mutableStateOf(false) }

    LaunchedEffect(recordId) {
        record = locator.callHistoryRepo.byId(recordId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review call") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val r = record
        if (r == null) {
            Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
                Text("Loading…", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            ReviewBody(
                record = r,
                padding = padding,
                onBlocklist = {
                    scope.launch {
                        r.e164?.let {
                            locator.numberListRepo.add(it, NumberListKind.BLOCK, reason = "User-blocked from review")
                            snackbar.showSnackbar("Added $it to blocklist")
                        }
                        onDone()
                    }
                },
                onAllowlist = {
                    scope.launch {
                        r.e164?.let {
                            locator.numberListRepo.add(it, NumberListKind.ALLOW, reason = "User-allowed from review")
                            snackbar.showSnackbar("Added $it to allowlist")
                        }
                        onDone()
                    }
                },
                onReport = {
                    scope.launch {
                        locator.reportRepo.submit(r.e164, ReportCategory.SCAM)
                        snackbar.showSnackbar("Reported")
                        onDone()
                    }
                },
                onForget = { confirmForget = true },
                onIgnore = onDone,
            )
        }
    }

    if (confirmForget) {
        val r = record
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget this number?") },
            text = {
                Text(
                    "This wipes all reports, call records, and allow/block list " +
                        "entries for ${r?.e164 ?: r?.rawNumber}. Next call from this " +
                        "number is treated as brand new.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmForget = false
                    scope.launch {
                        val key = r?.e164 ?: r?.rawNumber
                        if (!key.isNullOrBlank()) {
                            val n = locator.numberAdminRepo.forget(key)
                            snackbar.showSnackbar("Forgot $key ($n rows removed)")
                        }
                        onDone()
                    }
                }) { Text("Forget") }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ReviewBody(
    record: CallRecordEntry,
    padding: PaddingValues,
    onBlocklist: () -> Unit,
    onAllowlist: () -> Unit,
    onReport: () -> Unit,
    onForget: () -> Unit,
    onIgnore: () -> Unit,
) {
    val signals = remember(record.signalsJson) { parseSignals(record.signalsJson) }

    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(colors = CardDefaults.cardColors()) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    record.e164 ?: record.rawNumber ?: "Unknown",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "${record.band} · score ${record.score}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    DateFormat.getDateTimeInstance().format(Date(record.occurredAt)),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (record.durationMs > 0) {
                    Text(
                        "Duration: ${record.durationMs / 1000}s",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (record.wasBlocked) {
                    Text(
                        "Blocked before ring",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(record.explanation, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Text("Evidence", style = MaterialTheme.typography.titleMedium)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (signals.isEmpty()) {
                item { Text("No signals recorded.", style = MaterialTheme.typography.bodySmall) }
            }
            items(signals) { sig ->
                Text(
                    "• [${sig.weight}] ${sig.kind} — ${sig.message}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        record.transcript?.takeIf { it.isNotBlank() }?.let { t ->
            Text("Transcript snippet", style = MaterialTheme.typography.titleMedium)
            Card(colors = CardDefaults.cardColors()) {
                Text(
                    if (t.length > 400) t.take(400) + "…" else t,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Text("What do you want to do?", style = MaterialTheme.typography.titleMedium)
        Button(modifier = Modifier.fillMaxWidth(), onClick = onBlocklist) {
            Text("Add to blocklist")
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onAllowlist) {
            Text("Add to allowlist (false positive)")
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onReport) {
            Text("Just report (no list change)")
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onForget) {
            Text("Forget this number (testing)")
        }
        TextButton(modifier = Modifier.fillMaxWidth(), onClick = onIgnore) {
            Text("Ignore")
        }
    }
}

private data class SignalRow(val kind: String, val weight: Int, val message: String)

private fun parseSignals(json: String): List<SignalRow> {
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SignalRow(
                kind = o.optString("kind"),
                weight = o.optInt("weight"),
                message = o.optString("message"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}
