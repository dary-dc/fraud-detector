package com.fraud.detector.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Compose-friendly handles for the permissions the app needs to run. */
data class PermissionState(
    val phoneState: Boolean,
    val callLog: Boolean,
    val contacts: Boolean,
    val recordAudio: Boolean,
    val notifications: Boolean,
    val overlay: Boolean,
    val isDefaultScreener: Boolean,
) {
    val allReady: Boolean get() =
        phoneState && callLog && contacts && recordAudio && notifications && overlay && isDefaultScreener
}

@Composable
fun rememberPermissionState(): MutableState<PermissionState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(read(context)) }
    LaunchedEffect(Unit) { state.value = read(context) }
    return state
}

fun read(context: Context): PermissionState = PermissionState(
    phoneState = granted(context, Manifest.permission.READ_PHONE_STATE),
    callLog = granted(context, Manifest.permission.READ_CALL_LOG),
    contacts = granted(context, Manifest.permission.READ_CONTACTS),
    recordAudio = granted(context, Manifest.permission.RECORD_AUDIO),
    notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        granted(context, Manifest.permission.POST_NOTIFICATIONS) else true,
    overlay = Settings.canDrawOverlays(context),
    isDefaultScreener = isDefaultScreener(context),
)

private fun granted(c: Context, p: String): Boolean =
    c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

fun isDefaultScreener(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val rm = context.getSystemService(RoleManager::class.java) ?: return false
    return rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
}

@Composable
fun rememberRuntimePermissionLauncher(onResult: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onResult()
    }

@Composable
fun rememberOverlayLauncher(onResult: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        onResult()
    }

@Composable
fun rememberRoleLauncher(onResult: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        onResult()
    }

fun overlayIntent(context: Context): Intent =
    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

fun roleIntent(context: Context): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val rm = context.getSystemService(RoleManager::class.java) ?: return null
    return rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
}

val runtimePermissions: Array<String> = buildList {
    add(Manifest.permission.READ_PHONE_STATE)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()
