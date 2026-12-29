package dev.plainly.launcher

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import dev.plainly.launcher.clock.Nights
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import dev.plainly.launcher.ui.isDark

/** A phone stays upright where that is asked for; a tablet may be held either way. */
fun ComponentActivity.turnOnLargeScreens() {
    if (resources.configuration.smallestScreenWidthDp >= 600) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

/** The built-in apps: the launcher's theme and edge-to-edge bars. */
abstract class BuiltInActivity : ComponentActivity() {
    @Composable
    protected abstract fun Content()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        turnOnLargeScreens()
        Nights.look(this)
        val state = (application as PlainlyApp).state
        setContent {
            val theme = if (Nights.dark) ThemeMode.DARK else state.theme
            val dark = isDark(theme)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            PlainlyTheme(theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Content() }
            }
        }
    }
}
