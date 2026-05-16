package com.fraud.detector.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 4-step intro shown only until the device has all required permissions and
 * the screener role. Each step explains *why* before asking for the grant —
 * the system permission dialogs Android shows are bare and unconvincing on
 * their own.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var perms by rememberPermissionState()
    val refresh = { perms = read(context) }

    val runtimeLauncher = rememberRuntimePermissionLauncher(refresh)
    val overlayLauncher = rememberOverlayLauncher(refresh)
    val roleLauncher = rememberRoleLauncher(refresh)

    val steps = remember(perms) {
        listOf(
            Step(
                title = "Why this app needs access",
                body = "Fraud Detector screens incoming calls on your phone. Nothing leaves the device — " +
                    "no audio, no numbers, no transcripts. The next steps grant the access Android requires.",
                action = "Continue",
                done = false,
                onAction = { /* advance via index */ },
            ),
            Step(
                title = "Phone, call log, contacts, microphone",
                body = "Phone state lets us see incoming calls. Contacts and call log let us tell strangers " +
                    "from people you know. Microphone is needed to listen for synthetic-voice and scam " +
                    "phrases — only during a live call.",
                action = "Grant permissions",
                done = perms.phoneState && perms.callLog && perms.contacts && perms.recordAudio && perms.notifications,
                onAction = { runtimeLauncher.launch(runtimePermissions) },
            ),
            Step(
                title = "Display over other apps",
                body = "When a call looks dangerous mid-conversation, we draw a small banner over the dialer " +
                    "so you see the warning without hunting in the notification shade.",
                action = "Open settings",
                done = perms.overlay,
                onAction = { overlayLauncher.launch(overlayIntent(context)) },
            ),
            Step(
                title = "Default call-screening app",
                body = "Android only invokes screeners that hold the call-screening role. Without it we can " +
                    "still warn you, but we can't reject obviously-bad calls before they ring.",
                action = "Make default screener",
                done = perms.isDefaultScreener,
                onAction = { roleIntent(context)?.let { roleLauncher.launch(it) } },
            ),
        )
    }

    var index by remember { mutableStateOf(0) }
    LaunchedEffect(perms) {
        // Auto-advance past steps that became done (e.g. user already granted earlier).
        while (index < steps.lastIndex && steps[index].done) index++
        if (perms.allReady) onDone()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                "Step ${index + 1} of ${steps.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    (fadeIn() togetherWith fadeOut()).using(SizeTransform(clip = false))
                },
                label = "onboarding-step",
            ) { i ->
                val step = steps[i]
                Column {
                    Text(
                        step.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(step.body, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (index > 0) {
                    OutlinedButton(
                        onClick = { index-- },
                        modifier = Modifier.weight(1f),
                    ) { Text("Back") }
                }
                Button(
                    onClick = {
                        val step = steps[index]
                        if (index == 0) {
                            index = 1
                        } else if (step.done) {
                            if (index < steps.lastIndex) index++ else onDone()
                        } else {
                            step.onAction()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    val label = when {
                        index == 0 -> "Continue"
                        steps[index].done && index == steps.lastIndex -> "Done"
                        steps[index].done -> "Next"
                        else -> steps[index].action
                    }
                    Text(label)
                }
            }
        }
    }
}

private data class Step(
    val title: String,
    val body: String,
    val action: String,
    val done: Boolean,
    val onAction: () -> Unit,
)
