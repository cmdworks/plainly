package dev.plainly.launcher.calculator

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.BAR_ROOM
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Choice
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.Frame
import dev.plainly.launcher.ui.Glyph
import dev.plainly.launcher.ui.Heading
import dev.plainly.launcher.ui.LineIcon
import dev.plainly.launcher.ui.LocalLook
import dev.plainly.launcher.ui.NumberText
import dev.plainly.launcher.ui.OnEmber
import dev.plainly.launcher.ui.Title
import dev.plainly.launcher.ui.gives
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.unit.em
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import dev.plainly.launcher.BuiltInActivity
import dev.plainly.launcher.calculator.engine.*

private enum class Kind { NUMBER, TOOL, OPERATOR }

private data class Button(
    val key: Key, val label: String, val name: String, val kind: Kind = Kind.NUMBER,
    val secondLabel: String = label,
)

private fun digit(d: Int) = Button(Key.valueOf("DIGIT_$d"), "$d", "$d")

private val ROWS = listOf(
    listOf(
        Button(Key.CLEAR_ALL, "C", "Clear", Kind.TOOL), Button(Key.BACKSPACE, "⌫", "Delete", Kind.TOOL),
        Button(Key.PERCENT, "%", "Percent", Kind.TOOL), Button(Key.DIVIDE, "÷", "Divide", Kind.OPERATOR),
    ),
    listOf(digit(7), digit(8), digit(9), Button(Key.MULTIPLY, "×", "Multiply", Kind.OPERATOR)),
    listOf(digit(4), digit(5), digit(6), Button(Key.SUBTRACT, "−", "Minus", Kind.OPERATOR)),
    listOf(digit(1), digit(2), digit(3), Button(Key.ADD, "+", "Plus", Kind.OPERATOR)),
    listOf(
        Button(Key.PAREN_SMART, "( )", "Brackets"), digit(0), Button(Key.DECIMAL, ".", "Point"),
        Button(Key.EQUALS, "=", "Equals", Kind.OPERATOR),
    ),
)

private fun tool(key: Key, label: String, name: String, second: String = label) =
    Button(key, label, name, Kind.TOOL, second)

private val SCIENCE = listOf(
    listOf(
        tool(Key.PAREN_OPEN, "(", "Open bracket"), tool(Key.PAREN_CLOSE, ")", "Close bracket"),
        tool(Key.SQRT, "√", "Square root", "∛"), tool(Key.POWER, "xʸ", "Power", "ˣ√"),
        tool(Key.SQUARE, "x²", "Square", "x³"),
    ),
    listOf(
        tool(Key.SIN, "sin", "Sine", "sin⁻¹"), tool(Key.COS, "cos", "Cosine", "cos⁻¹"),
        tool(Key.TAN, "tan", "Tangent", "tan⁻¹"), tool(Key.LN, "ln", "Natural log", "eˣ"),
        tool(Key.LOG, "log", "Log", "10ˣ"),
    ),
    listOf(
        tool(Key.PI, "π", "Pi", "Ran"), tool(Key.EULER, "e", "e"), tool(Key.FACTORIAL, "!", "Factorial"),
        tool(Key.RECIPROCAL, "1/x", "Reciprocal", "|x|"), tool(Key.SECOND, "2nd", "Second functions"),
    ),
)

private fun message(error: CalcError?) = when (error) {
    CalcError.OVERFLOW -> t("Too large")
    CalcError.SYNTAX -> t("Check the sum")
    else -> t("Can't work that out")
}

private fun number(value: Double, grouping: Boolean = true) =
    NumberFormatter.format(value, FormatOptions(grouping = grouping))

class CalculatorActivity : BuiltInActivity() {
    private lateinit var session: CalculatorSession
    /** The session is plain Kotlin; bumping this redraws the screen. */
    private var changes by mutableIntStateOf(0)
    private var science by mutableStateOf(false)
    private var showHistory by mutableStateOf(false)
    private var showTools by mutableStateOf(false)

    private val settings by lazy { getSharedPreferences("calculator", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        val angle = if (settings.getBoolean("radians", false)) AngleUnit.RAD else AngleUnit.DEG
        session = CalculatorSession(angle, ans = savedInstanceState?.getDouble("ans") ?: 0.0)
        savedInstanceState?.let { saved ->
            val text = saved.getString("text").orEmpty()
            session.restore(
                text, saved.getInt("cursor", text.length),
                DisplayMode.valueOf(saved.getString("mode") ?: DisplayMode.EDITING.name),
                saved.getDouble("result").takeIf { saved.containsKey("result") },
                saved.getString("error")?.let(CalcError::valueOf), false,
            )
        }
        science = settings.getBoolean("science", false)
        showTools = savedInstanceState?.getBoolean("tools") ?: false
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("text", session.text)
        outState.putInt("cursor", session.cursor)
        outState.putString("mode", session.mode.name)
        session.result?.let { outState.putDouble("result", it) }
        session.error?.let { outState.putString("error", it.name) }
        outState.putDouble("ans", session.ans)
        outState.putBoolean("tools", showTools)
    }

    private fun press(key: Key) {
        val before = session.ans
        val outcome = session.press(key)
        if (outcome is PressOutcome.Evaluated) {
            // "Ans" means nothing later on, so history gets the number it stood for.
            val ans = number(before, grouping = false).let { if (it.startsWith(Symbols.MINUS)) "($it)" else it }
            History.add(this, outcome.expression.replace(Symbols.ANS, ans), outcome.value)
        }
        if (key == Key.ANGLE) settings.edit { putBoolean("radians", session.angleUnit == AngleUnit.RAD) }
        changes++
    }

    private fun copy(value: Double) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(t("Result"), number(value, grouping = false)))
        // Android 13 and later show their own "copied" notice.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, t("Copied"), Toast.LENGTH_SHORT).show()
    }

    @Composable
    override fun Content() {
        changes // read, so that a key press redraws
        if (showHistory) {
            BackHandler { showHistory = false }
            HistoryList()
            return
        }
        if (showTools) {
            BackHandler { showTools = false }
            ToolsScreen(settings) { showTools = false }
            return
        }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).statusBarsPadding()) { Display(Modifier.weight(1f).padding(horizontal = 24.dp)) }
            Column(
                Modifier.fillMaxWidth().background(LocalLook.current.ground).navigationBarsPadding().padding(top = 16.dp),
            ) {
                if (science) SCIENCE.forEach { Keys(it, 46.dp, 17) }
                ROWS.forEach { Keys(it, if (science) 60.dp else 76.dp, 32) }
                Row(Modifier.fillMaxWidth().padding(12.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton()
                    Choice(t("Sci"), science) {
                        science = !science
                        if (!science) session.clearModifiers()
                        settings.edit { putBoolean("science", science) }
                    }
                    if (science) BarText(session.angleUnit.name) { press(Key.ANGLE) }
                    Spacer(Modifier.weight(1f))
                    BarText(t("Tools")) { showTools = true }
                    BarText(t("History")) { showHistory = true }
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Display(modifier: Modifier) {
        changes // each part that shows the session watches it, or Compose would skip it
        val preview = session.preview
        val result = session.result
        val (main, sub) = when (session.mode) {
            DisplayMode.RESULT -> number(result ?: 0.0) to session.text
            DisplayMode.ERROR -> message(session.error) to session.text
            DisplayMode.EDITING -> session.text.ifEmpty { "0" } to (preview?.let { number(it) } ?: "")
        }
        val size = when {
            main.length <= 8 -> 80.sp
            main.length <= 10 -> 62.sp
            main.length <= 14 -> 42.sp
            else -> 30.sp
        }
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End) {
            // While typing the live result sits under the sum; after "=" the sum sits above the result.
            val small: @Composable () -> Unit = {
                Text(
                    sub, Modifier.testTag("sub"), maxLines = 1, style = NumberText.copy(fontSize = 28.sp, lineHeight = 34.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (session.mode != DisplayMode.EDITING) small()
            Box(Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true)) {
                Text(
                    main,
                    Modifier.testTag("main").padding(vertical = 4.dp).combinedClickable(
                        onClick = {},
                        onLongClickLabel = t("Copy result"),
                        onLongClick = { (result ?: preview)?.let(::copy) },
                    ),
                    style = NumberText.copy(
                        fontSize = if (session.mode == DisplayMode.ERROR) 30.sp else size, lineHeight = 88.sp, letterSpacing = (-0.03).em,
                    ),
                    maxLines = 1, softWrap = false,
                )
            }
            if (session.mode == DisplayMode.EDITING) small()
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun Keys(row: List<Button>, height: Dp, textSize: Int) = Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        val colors = MaterialTheme.colorScheme
        changes
        val second = session.second
        row.forEach { button ->
            val on = button.key == Key.SECOND && second
            val equals = button.key == Key.EQUALS
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            Box(
                Modifier.weight(1f).height(height).clip(CircleShape)
                    .clickable(touch, ripple()) { press(button.key) }
                    .clearAndSetSemantics {
                        contentDescription = t(button.name)
                        onClick { press(button.key); true }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (equals || on) Box(Modifier.gives(pressed).size(minOf(height - 4.dp, 60.dp)).background(Ember, CircleShape))
                if (button.key == Key.BACKSPACE) LineIcon(Glyph.DELETE, 28.dp, Modifier.gives(pressed), colors.onSurface)
                else Text(
                    if (second) button.secondLabel else button.label, Modifier.gives(pressed), fontSize = textSize.sp, fontFamily = Heading,
                    color = if (equals || on) OnEmber else if (button.kind == Kind.OPERATOR) colors.primary else colors.onSurface,
                )
            }
        }
    }

    @Composable
    private fun HistoryList() {
        var entries by remember { mutableStateOf(History.load(this)) }
        Frame(
            bar = {
                Bar {
                    BackButton()
                    if (entries.isNotEmpty()) BarText(t("Clear history")) {
                        History.clear(this@CalculatorActivity)
                        entries = emptyList()
                    }
                }
            },
        ) {
            LazyColumn(contentPadding = PaddingValues(bottom = BAR_ROOM)) {
                item { Title(t("History"), if (entries.isEmpty()) t("Nothing yet") else null) }
                items(entries) { entry ->
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable {
                                session.loadExpression(entry.expression)
                                changes++
                                showHistory = false
                            }
                            .padding(24.dp, 10.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(entry.expression, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                        Text(number(entry.value), style = NumberText.copy(fontSize = 30.sp, lineHeight = 36.sp))
                    }
                }
            }
        }
    }
}
