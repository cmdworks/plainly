package dev.plainly.launcher.calculator

import dev.plainly.launcher.ui.t
import dev.plainly.launcher.ui.BackButton
import dev.plainly.launcher.ui.Bar
import dev.plainly.launcher.ui.BarText
import dev.plainly.launcher.ui.Choice
import dev.plainly.launcher.ui.Ember
import dev.plainly.launcher.ui.LocalLook
import dev.plainly.launcher.ui.NumberText
import dev.plainly.launcher.ui.Page
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.em
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import dev.plainly.launcher.calculator.engine.FormatOptions
import dev.plainly.launcher.calculator.engine.NumberFormatter
import dev.plainly.launcher.ui.AppMenu
import dev.plainly.launcher.ui.MenuAction
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val TOOLS = listOf("Convert", "Discount", "Tip", "Loan", "Dates", "Currency")

private fun money(value: Double) = String.format(Locale.UK, "%,.2f", value)
/** Ten digits: more than any everyday measurement has. */
internal fun plain(value: Double) =
    NumberFormatter.format(BigDecimal(value).round(MathContext(10)).toDouble(), FormatOptions(grouping = true))

/** Units and everyday sums. [settings] keeps the exchange rate that was typed. */
@Composable
fun ToolsScreen(settings: SharedPreferences, onClose: () -> Unit) {
    var tool by rememberSaveable { mutableStateOf(TOOLS.first()) }
    Page(t("Tools"), bar = { Bar { BackButton(); BarText(t("Calculator"), onClick = onClose) } }) {
        Choices(TOOLS, tool) { tool = it }
        Spacer(Modifier.height(16.dp))
        key(tool) {
            when (tool) {
                t("Convert") -> Convert()
                t("Discount") -> Discount()
                t("Tip") -> Tip()
                t("Loan") -> Loan()
                t("Dates") -> Dates()
                else -> Currency(settings)
            }
        }
    }
}

@Composable
private fun Choices(labels: List<String>, chosen: String, onChoose: (String) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).selectableGroup(),
) { labels.forEach { label -> Choice(t(label), label == chosen) { onChoose(label) } } }

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) = TextField(
    value, onChange, Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 12.dp), label = { Text(label) }, singleLine = true,
    shape = RoundedCornerShape(20.dp, 20.dp, 8.dp, 20.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    colors = TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        focusedContainerColor = LocalLook.current.ground,
        unfocusedContainerColor = LocalLook.current.ground, cursorColor = Ember,
    ),
)

/** The first is the one looked for; a null answer means something is still missing. */
@Composable
private fun Answers(vararg rows: Pair<String, String?>) = Column(Modifier.fillMaxWidth()) {
    rows.forEachIndexed { i, (label, value) ->
        Row(Modifier.fillMaxWidth().padding(24.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value ?: "–", Modifier.weight(1f).padding(start = 12.dp), textAlign = TextAlign.End,
                style = NumberText.copy(fontSize = if (i == 0) 40.sp else 20.sp, lineHeight = if (i == 0) 46.sp else 26.sp, letterSpacing = (-0.02).em),
            )
        }
    }
}

@Composable
private fun Convert() {
    var kindName by rememberSaveable { mutableStateOf(UNITS.first().name) }
    val kind = UNITS.first { it.name == kindName }
    Choices(UNITS.map { it.name }, kindName) { kindName = it }
    Spacer(Modifier.height(16.dp))
    var text by rememberSaveable { mutableStateOf("1") }
    key(kindName) {
        var from by rememberSaveable { mutableIntStateOf(0) }
        var to by rememberSaveable { mutableIntStateOf(1) }
        NumberField(t("Value"), text) { text = it }
        // Many number keyboards have no minus.
        if (kindName == "Temperature") BarText(t("Change sign")) { text = if (text.startsWith("-")) text.drop(1) else "-$text" }
        Row(Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            UnitChoice(t("From"), kind, from, Modifier.weight(1f)) { from = it }
            BarText(t("Swap")) { from = to.also { to = from } }
            UnitChoice(t("To"), kind, to, Modifier.weight(1f)) { to = it }
        }
        val result = typedNumber(text)?.let { convert(it, kind.units[from], kind.units[to]) }?.takeIf { it.isFinite() }
        Answers(t(kind.units[to].name) to result?.let { "${plain(it)} ${kind.units[to].symbol}" })
    }
}

@Composable
private fun UnitChoice(label: String, kind: Measure, chosen: Int, modifier: Modifier, onChoose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            "$label: ${kind.units[chosen].symbol}",
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp, 20.dp, 8.dp, 20.dp)).background(LocalLook.current.ground)
                .clickable(role = Role.DropdownList) { open = true }.padding(16.dp),
            maxLines = 1,
        )
        AppMenu(open, kind.units.mapIndexed { i, unit -> MenuAction("${t(unit.name)} (${unit.symbol})") { onChoose(i) } }) { open = false }
    }
}

@Composable
private fun Discount() {
    var price by rememberSaveable { mutableStateOf("") }
    var percent by rememberSaveable { mutableStateOf("20") }
    NumberField(t("Price"), price) { price = it }
    NumberField(t("% off"), percent) { percent = it }
    val before = typedNumber(price)
    val after = before?.let { p -> typedNumber(percent)?.let { afterDiscount(p, it) } }
    Answers(t("You pay") to after?.let(::money), t("You save") to after?.let { money(before - it) })
}

@Composable
private fun Tip() {
    var bill by rememberSaveable { mutableStateOf("") }
    var tip by rememberSaveable { mutableStateOf("10") }
    var people by rememberSaveable { mutableStateOf("1") }
    NumberField(t("Bill"), bill) { bill = it }
    NumberField(t("Tip %"), tip) { tip = it }
    NumberField(t("People"), people) { people = it }
    val count = people.trim().toIntOrNull()?.takeIf { it > 0 }
    val split = typedNumber(bill)?.let { b -> typedNumber(tip)?.let { t -> count?.let { splitBill(b, t, it) } } }
    Answers(
        t("Each pays") to split?.let { money(it.each) }, t("Tip") to split?.let { money(it.tip) },
        t("Total") to split?.let { money(it.total) },
    )
}

@Composable
private fun Loan() {
    var amount by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf("12") }
    NumberField(t("Amount"), amount) { amount = it }
    NumberField(t("Interest % a year"), rate) { rate = it }
    NumberField(t("Months"), months) { months = it }
    val sum = typedNumber(amount)
    val count = months.trim().toIntOrNull() ?: 0
    val each = sum?.let { a -> typedNumber(rate)?.let { loanPayment(a, it, count) } }
    Answers(
        t("Each month") to each?.let(::money), t("Total paid") to each?.let { money(it * count) },
        t("Interest") to each?.let { money(it * count - sum) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dates() {
    var from by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var to by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var choosing by remember { mutableStateOf<Boolean?>(null) }
    Column {
        listOf(t("From") to true, t("To") to false).forEach { (label, first) ->
            dev.plainly.launcher.ui.TextRow(
                label, DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(LocalDate.ofEpochDay(if (first) from else to)),
            ) { choosing = first }
        }
    }
    Spacer(Modifier.height(16.dp))
    val apart = datesApart(LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(to))
    Answers(t("Days") to "%,d".format(apart.days), t("In weeks") to apart.weeks, t("In months") to apart.calendar)

    choosing?.let { first ->
        val state = rememberDatePickerState(LocalDate.ofEpochDay(if (first) from else to).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { choosing = null },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        if (first) from = day else to = day
                    }
                    choosing = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ choosing = null }) { Text(t("Cancel")) } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Currency(settings: SharedPreferences) {
    var rate by rememberSaveable { mutableStateOf(settings.getString("rate", "").orEmpty()) }
    var amount by rememberSaveable { mutableStateOf("") }
    NumberField(t("Rate"), rate) { rate = it; settings.edit { putString("rate", it) } }
    NumberField(t("Amount"), amount) { amount = it }
    val by = typedNumber(rate)?.takeIf { it > 0 }
    val sum = typedNumber(amount)
    Answers(
        t("Amount × rate") to by?.let { r -> sum?.let { money(it * r) } },
        t("Amount ÷ rate") to by?.let { r -> sum?.let { money(it / r) } },
    )
    Text(
        t("Type today's rate yourself. Plainly has no internet access, so it can't look it up."),
        Modifier.padding(24.dp, 14.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
