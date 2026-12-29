package dev.plainly.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WelcomeScreen(onSetDefault: () -> Unit, onSkip: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(0.42f))
        Box(Modifier.weight(0.58f).fillMaxWidth().background(LocalLook.current.ground))
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(0.42f), Alignment.BottomStart) { Horizon(0.43f, Modifier.offset(y = 11.dp), line = null) }
        Column(
            Modifier.weight(0.58f).fillMaxWidth().navigationBarsPadding().padding(28.dp).arrive(), verticalArrangement = Arrangement.Bottom,
        ) {
            Text(t("A calmer home screen"), style = TitleText)
            Text(
                t("Nothing runs in the background. Your apps and data stay as they are."), lineHeight = 25.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 36.dp),
            )
            MainButton(t("Set as home app"), Modifier.fillMaxWidth(), onClick = onSetDefault)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) { BarText(t("Not now"), onClick = onSkip) }
        }
    }
}
