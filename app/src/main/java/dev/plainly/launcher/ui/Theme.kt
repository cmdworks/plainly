package dev.plainly.launcher.ui

import java.util.Locale
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.plainly.launcher.R

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The colour of the dot, and of words and small signs in light and in dark. */
enum class Accent(private val english: String, val dot: Color, internal val onLight: Color, internal val onDark: Color) {
    EMBER("Ember", Color(0xFFF26A3D), Color(0xFFB03E16), Color(0xFFFF9A75)),
    SUN("Sun", Color(0xFFE5A823), Color(0xFF7A5300), Color(0xFFF2C45A)),
    MOSS("Moss", Color(0xFF4FB07A), Color(0xFF1F6B42), Color(0xFF86D3A6)),
    SEA("Sea", Color(0xFF4AA3D8), Color(0xFF1B5F8C), Color(0xFF8CC8EE)),
    PLUM("Plum", Color(0xFFC58AE0), Color(0xFF7A3B98), Color(0xFFDDB0F0));

    val label get() = t(english)
}

/** The shape every app icon is cut to. */
enum class IconShape(private val english: String, val shape: Shape) {
    LEAF("Leaf", RoundedCornerShape(37, 37, 14, 37)),
    ROUND("Round", CircleShape),
    SOFT("Square", RoundedCornerShape(24));

    val label get() = t(english)
}

/** Chosen in Settings; the launcher's state sets both when it loads. */
var accent by mutableStateOf(Accent.EMBER)
var iconShape by mutableStateOf(IconShape.LEAF)

/** The one dot. Everything drawn on it is [OnEmber]. */
val Ember: Color get() = accent.dot
val OnEmber = Color(0xFF1B2A24)

internal val LightColors = lightColorScheme(
    // For words and small signs; the dot itself is Ember.
    primary = Color(0xFFB03E16), onPrimary = Color.White,
    background = Color(0xFFFBFCFB), onBackground = Color(0xFF1B2A24),
    surface = Color.White, onSurface = Color(0xFF1B2A24), onSurfaceVariant = Color(0xFF5A6962),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFF0F4F2), surfaceVariant = Color(0xFFF0F4F2),
    outline = Color(0xFF8FA097), outlineVariant = Color(0xFFE1E8E4), secondaryContainer = Color(0xFFE1E8E4),
    error = Color(0xFFA8321A),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFFF9A75), onPrimary = Color(0xFF1B2A24),
    background = Color(0xFF101714), onBackground = Color(0xFFEDF2EF),
    surface = Color(0xFF1F2B26), onSurface = Color(0xFFEDF2EF), onSurfaceVariant = Color(0xFFA9BDB3),
    surfaceContainerLow = Color(0xFF1F2B26), surfaceContainer = Color(0xFF1F2B26), surfaceContainerHigh = Color(0xFF1F2B26),
    surfaceContainerHighest = Color(0xFF24332D), surfaceVariant = Color(0xFF24332D),
    outline = Color(0xFF7C8B84), outlineVariant = Color(0xFF2A3832), secondaryContainer = Color(0xFF2A3832),
    error = Color(0xFFFFA38C),
)

/** What Material has no name for. */
data class Look(
    /** Below the horizon. */
    val ground: Color,
    /** The part of a line the dot has not reached. */
    val rest: Color,
    /** The hollow dot of a switch that is off. */
    val ring: Color,
    val shadow: Color,
)

internal val LightLook = Look(Color(0xFFF0F4F2), Color(0xFFC6D1CB), Color(0xFF5F7168), Color(0xFF1B2A24).copy(alpha = 0.09f))
internal val DarkLook = Look(Color(0xFF161F1B), Color(0xFF3A4A43), Color(0xFF8FA097), Color.Transparent)

val LocalLook = staticCompositionLocalOf { LightLook }

@OptIn(ExperimentalTextApi::class)
private fun family(file: Int, vararg weights: FontWeight) = FontFamily(
    weights.map { Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

/** Titles, app names and large numbers. */
val Heading = family(R.font.familjen_grotesk, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
private val Body = family(R.font.hanken_grotesk, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

val TitleText get() = TextStyle(
    fontFamily = Heading, fontWeight = FontWeight.Medium, fontSize = 40.sp, lineHeight = 46.sp,
    // Hindi letters are joined, so they can't be moved closer.
    letterSpacing = if (wordsLocale() == Locale.UK) (-0.03).em else 0.sp,
)
/** Large numbers; digits are equally wide so a running clock stands still. */
val NumberText = TextStyle(fontFamily = Heading, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

private val Type = Typography().run {
    fun TextStyle.ours() = copy(fontFamily = Body, letterSpacing = 0.sp)
    copy(
        bodyLarge = bodyLarge.ours().copy(fontSize = 17.sp, lineHeight = 23.sp),
        bodyMedium = bodyMedium.ours().copy(fontSize = 15.sp, lineHeight = 21.sp), bodySmall = bodySmall.ours(),
        labelLarge = labelLarge.ours().copy(fontSize = 16.sp), labelMedium = labelMedium.ours(), labelSmall = labelSmall.ours(),
        titleLarge = titleLarge.ours(), titleMedium = titleMedium.ours(), titleSmall = titleSmall.ours(),
        headlineLarge = headlineLarge.copy(fontFamily = Heading), headlineMedium = headlineMedium.copy(fontFamily = Heading),
        headlineSmall = headlineSmall.copy(fontFamily = Heading),
    )
}

/** What icons are cut to: Plainly's own corner unless another was chosen. */
val Leaf: Shape get() = iconShape.shape

/** One set of movements. Android's "Remove animations" switches all of them off. */
object Motion {
    val out = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
    private val leave = CubicBezierEasing(0.4f, 0f, 0.8f, 0.4f)
    fun <T> open() = tween<T>(380, easing = out)
    fun <T> close() = tween<T>(240, easing = leave)
    fun <T> slide() = tween<T>(320, easing = out)
    fun <T> touch() = tween<T>(160, easing = out)
}

/** Whether text on a wallpaper of this colour should be dark. */
fun darkTextOn(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return 0.299 * r + 0.587 * g + 0.114 * b > 150
}

@Composable
fun isDark(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun PlainlyTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    CompositionLocalProvider(LocalLook provides if (dark) DarkLook else LightLook) {
        val colors = if (dark) DarkColors.copy(primary = accent.onDark) else LightColors.copy(primary = accent.onLight)
        MaterialTheme(colorScheme = colors, typography = Type, content = content)
    }
}
