package com.somesh.arnav.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

private fun Context.hasAll(permissions: List<String>) = permissions.all {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * Shows [content] once every permission in [required] is granted. Requests them on first
 * show; if the user denies, shows [deniedMessage] with a button that opens app settings.
 * Re-checks on resume, so granting in Settings and coming back works without a restart.
 */
@Composable
fun PermissionGate(
    required: List<String>,
    deniedMessage: String,
    modifier: Modifier = Modifier,
    requestAlso: List<String> = emptyList(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var granted by rememberSaveable { mutableStateOf(context.hasAll(required)) }
    var asked by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        asked = true
        granted = context.hasAll(required)
    }

    LifecycleResumeEffect(Unit) {
        granted = context.hasAll(required)
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        if (!granted && !asked) launcher.launch((required + requestAlso).toTypedArray())
    }

    when {
        granted -> content()
        !asked -> Text("Requesting permission…", modifier.padding(16.dp))
        else -> Column(
            modifier = modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(deniedMessage)
            Button(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }) { Text("Open app settings") }
            Button(onClick = { launcher.launch((required + requestAlso).toTypedArray()) }) {
                Text("Try again")
            }
        }
    }
}
