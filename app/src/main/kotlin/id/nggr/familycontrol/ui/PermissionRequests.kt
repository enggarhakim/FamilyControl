package id.nggr.familycontrol.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.nggr.familycontrol.R

/** Explains the permission and opens Android's page for it. Sends data once it was granted. */
@Composable
fun UsageAccessRequest(missing: Boolean, onGranted: () -> Unit) {
    var wasMissing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(missing) {
        if (wasMissing && !missing) onGranted()
        wasMissing = missing
    }
    if (!missing) return
    val context = LocalContext.current
    Panel {
        Note(stringResource(R.string.usage_access_body))
        WideButton(stringResource(R.string.usage_access_open)) { context.openUsageAccess() }
        // Android blocks this permission for apps from outside a store until the owner allows it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Note(stringResource(R.string.usage_access_restricted))
        }
    }
}

private fun Context.openUsageAccess() {
    val own = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:$packageName".toUri())
    try {
        startActivity(own)
    } catch (_: ActivityNotFoundException) {
        // Some phones only have the list of all apps.
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}

/** Shown only while notifications are off, because the child must be able to see the app work. */
@Composable
fun NotificationRequest(onChanged: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.canNotify()) }
    val refresh = {
        allowed = context.canNotify()
        if (allowed) onChanged()
    }
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After two refusals Android no longer asks, so only the settings page helps.
        if (granted) refresh() else context.openNotificationSettings()
    }
    if (allowed) return
    Panel {
        SectionTitle(stringResource(R.string.notification_title))
        Note(stringResource(R.string.notification_body))
        WideButton(stringResource(R.string.notification_allow)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.openNotificationSettings()
            }
        }
    }
}

private fun Context.canNotify() = NotificationManagerCompat.from(this).areNotificationsEnabled()

private fun Context.openNotificationSettings() = startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
)
