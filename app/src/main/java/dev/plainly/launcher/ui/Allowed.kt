package dev.plainly.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

/** Shows [content] once Android has granted [permission]; until then says why it is needed. */
@Composable
fun Allowed(permission: String, why: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.has(permission)) }
    // It may have been changed in Android's settings meanwhile.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = context.has(permission) }
    if (granted) return content()
    val ask = rememberAsk(permission) { granted = it }
    Ask(why, t("Allow"), ask)
}

/** Asks for [permission]; once Android no longer shows its question, opens App info instead. */
@Composable
fun rememberAsk(permission: String, onAnswer: (Boolean) -> Unit): () -> Unit {
    val activity: Activity? = LocalActivity.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        onAnswer(yes)
        if (!yes && activity?.shouldShowRequestPermissionRationale(permission) == false) activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
        )
    }
    return { launcher.launch(permission) }
}

@Composable
fun Ask(why: String, button: String, onClick: () -> Unit) = Frame {
    Column(Modifier.fillMaxSize().padding(24.dp).padding(bottom = BAR_ROOM), verticalArrangement = Arrangement.Center) {
        Text(why, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainButton(button, Modifier.padding(top = 24.dp), onClick = onClick)
    }
}
