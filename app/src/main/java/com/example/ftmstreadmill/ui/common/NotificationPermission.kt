package com.example.ftmstreadmill.ui.common

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether the app may post notifications, and a way to ask. Re-checked on every resume. */
@Stable
class NotificationPermission internal constructor(granted: Boolean) {
    internal var launch: () -> Unit = {}

    var granted by mutableStateOf(granted)
        internal set

    /** Android 13 and up can be asked; earlier versions always allow notifications. */
    val canAsk: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun request() {
        if (canAsk) launch()
    }
}

fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** [onResult] runs after the user answers the system dialog. */
@Composable
fun rememberNotificationPermission(onResult: (Boolean) -> Unit = {}): NotificationPermission {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onResult)
    val permission = remember { NotificationPermission(hasNotificationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission.granted = granted
        callback(granted)
    }
    permission.launch = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    LifecycleResumeEffect(Unit) {
        permission.granted = hasNotificationPermission(context)
        onPauseOrDispose { }
    }
    return permission
}

/** Opens the system's notification settings for this app. */
fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
