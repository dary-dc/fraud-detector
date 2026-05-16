package com.fraud.detector

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fraud.detector.BuildConfig
import com.fraud.detector.service.PostCallReview
import com.fraud.detector.ui.HistoryScreen
import com.fraud.detector.ui.HomeScreen
import com.fraud.detector.ui.NumberListScreen
import com.fraud.detector.ui.OnboardingScreen
import com.fraud.detector.ui.ReviewScreen
import com.fraud.detector.ui.SimulatorScreen
import com.fraud.detector.ui.rememberPermissionState

class MainActivity : ComponentActivity() {

    private var pendingIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingIntent = intent
        setContent { App(pendingIntent) { pendingIntent = null } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingIntent = intent
    }
}

@Composable
private fun App(initialIntent: Intent?, onIntentConsumed: () -> Unit) {
    MaterialTheme {
        Surface {
            val nav = rememberNavController()
            val perms by rememberPermissionState()
            val start = if (perms.allReady) "home" else "onboarding"
            var pending by remember { mutableStateOf(initialIntent) }

            // If we were launched from a post-call review notification, jump
            // straight to the review screen for that record id. Done once per
            // intent so the user can navigate freely afterwards.
            DisposableEffect(pending) {
                val i = pending
                if (i != null && i.action == PostCallReview.ACTION_OPEN_REVIEW) {
                    val id = i.getLongExtra(PostCallReview.EXTRA_RECORD_ID, -1L)
                    if (id > 0) nav.navigate("review/$id")
                    pending = null
                    onIntentConsumed()
                }
                onDispose { }
            }

            NavHost(nav, startDestination = start) {
                composable("onboarding") {
                    OnboardingScreen(onDone = {
                        nav.navigate("home") { popUpTo("onboarding") { inclusive = true } }
                    })
                }
                composable("home") {
                    HomeScreen(
                        onOpenHistory = { nav.navigate("history") },
                        onOpenLists = { nav.navigate("lists") },
                        onOpenSimulator = if (BuildConfig.DEBUG) {
                            { nav.navigate("simulator") }
                        } else null,
                    )
                }
                if (BuildConfig.DEBUG) {
                    composable("simulator") {
                        SimulatorScreen(onBack = { nav.popBackStack() })
                    }
                }
                composable("history") {
                    HistoryScreen(
                        onBack = { nav.popBackStack() },
                        onReview = { id -> nav.navigate("review/$id") },
                    )
                }
                composable("lists") { NumberListScreen(onBack = { nav.popBackStack() }) }
                composable(
                    route = "review/{recordId}",
                    arguments = listOf(navArgument("recordId") { type = NavType.LongType }),
                ) { entry ->
                    val id = entry.arguments?.getLong("recordId") ?: -1L
                    ReviewScreen(recordId = id, onDone = {
                        if (!nav.popBackStack()) nav.navigate("home")
                    })
                }
            }
        }
    }
}
