package com.fraud.detector.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fraud.detector.FraudDetectorApp
import com.fraud.detector.decision.RiskBand
import com.fraud.detector.devtools.SCENARIOS
import com.fraud.detector.devtools.Scenario
import com.fraud.detector.devtools.run
import com.fraud.detector.service.PostCallReview
import kotlinx.coroutines.launch

/**
 * Debug-only test harness. Picks a scenario from the shared catalog, runs it
 * through the real metadata + scam-pattern + decision pipeline, writes a
 * `call_record` so it appears in History, and fires the post-call review
 * notification for HIGH/BLOCKED outcomes. Lets us click-through the entire
 * UX (history row, notif, review screen, blocklist/forget actions) in
 * seconds without a real call.
 *
 * The route is only wired in MainActivity for `BuildConfig.DEBUG` builds, so
 * release APKs never expose this surface to end users.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val locator = (context.applicationContext as FraudDetectorApp).locator
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var lastResult by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Simulator (debug)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Pick a fixture. The pipeline runs synchronously, a History row " +
                    "is written, and for HIGH/BLOCKED a review notification fires.",
                style = MaterialTheme.typography.bodyMedium,
            )

            lastResult?.let { msg ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(msg, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val n = runAllScenarios(context, locator)
                        lastResult = "Ran ${SCENARIOS.size} scenarios — $n landed in expected band."
                        snackbar.showSnackbar("Replayed ${SCENARIOS.size} scenarios")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Replay all scenarios") }

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SCENARIOS, key = { it.name }) { scenario ->
                    ScenarioRow(scenario) {
                        scope.launch {
                            val verdict = runOne(context, locator, scenario)
                            lastResult = buildString {
                                append("${scenario.name}\n")
                                append("Expected ${scenario.expectedBand}, got ${verdict.band} (score ${verdict.score})\n")
                                append(verdict.explanation)
                            }
                            snackbar.showSnackbar("${verdict.band} (score ${verdict.score})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioRow(scenario: Scenario, onRun: () -> Unit) {
    Card {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(scenario.name, style = MaterialTheme.typography.titleMedium)
            Text(scenario.description, style = MaterialTheme.typography.bodySmall)
            Text(
                "Expected: ${scenario.expectedBand}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Button(onClick = onRun, modifier = Modifier.fillMaxWidth()) { Text("Run") }
        }
    }
}

private suspend fun runOne(
    context: android.content.Context,
    locator: com.fraud.detector.ServiceLocator,
    scenario: Scenario,
): com.fraud.detector.decision.Verdict {
    val result = scenario.run(
        metadataRules = locator.metadataRules,
        classifier = locator.scamClassifier,
        engine = locator.decisionEngine,
    )
    val recordId = locator.callHistoryRepo.record(
        rawNumber = scenario.rawNumber,
        e164 = scenario.rawNumber,
        occurredAt = System.currentTimeMillis(),
        verdict = result.verdict,
        wasBlocked = result.verdict.band == RiskBand.BLOCKED,
    )
    if (result.verdict.band == RiskBand.HIGH || result.verdict.band == RiskBand.BLOCKED) {
        PostCallReview.notify(
            context = context.applicationContext,
            recordId = recordId,
            e164 = scenario.rawNumber,
            band = result.verdict.band,
        )
    }
    return result.verdict
}

private suspend fun runAllScenarios(
    context: android.content.Context,
    locator: com.fraud.detector.ServiceLocator,
): Int {
    var matched = 0
    SCENARIOS.forEach { s ->
        val v = runOne(context, locator, s)
        if (v.band == s.expectedBand) matched++
    }
    return matched
}
