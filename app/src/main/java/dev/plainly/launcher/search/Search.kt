package dev.plainly.launcher.search

import dev.plainly.launcher.ui.t
import android.provider.Settings
import dev.plainly.launcher.calculator.MeasureUnit
import dev.plainly.launcher.calculator.UNITS
import dev.plainly.launcher.calculator.convert
import dev.plainly.launcher.calculator.engine.AngleUnit
import dev.plainly.launcher.calculator.engine.EvalContext
import dev.plainly.launcher.calculator.engine.EvalResult
import dev.plainly.launcher.calculator.engine.Evaluator
import dev.plainly.launcher.calculator.engine.FormatOptions
import dev.plainly.launcher.calculator.engine.NumberFormatter
import dev.plainly.launcher.calculator.engine.Symbols
import dev.plainly.launcher.calculator.plain
import dev.plainly.launcher.calculator.typedNumber
import dev.plainly.launcher.ui.Glyph

private val spacedNumbers = Regex("""\d\s+[\d.]""")
private val sumShape = Regex("""[0-9.+−×÷^%()]+""")
private val hasOperation = Regex("""[0-9)%][+−×÷^][0-9.(−]""")
private val phoneShape = Regex("""\+?[0-9 ()-]+""")

/** The answer if [query] is a sum typed with keyboard symbols, else null. */
fun sumAnswer(query: String): String? {
    if (spacedNumbers.containsMatchIn(query) || query.length > Symbols.MAX_LENGTH) return null
    val sum = query.replace(" ", "").replace(",", "")
        .replace('*', Symbols.TIMES).replace('x', Symbols.TIMES)
        .replace('/', Symbols.DIVIDE).replace('-', Symbols.MINUS)
    if (!sumShape.matches(sum) || !hasOperation.containsMatchIn(sum)) return null
    val result = Evaluator.evaluate(sum, EvalContext(AngleUnit.DEG, 0.0, 0.0)) as? EvalResult.Value ?: return null
    return NumberFormatter.format(result.value, FormatOptions(grouping = true))
}

/** The number to dial if [query] looks like one, else null. */
fun phoneNumber(query: String): String? {
    val text = query.trim()
    if (!phoneShape.matches(text)) return null
    val digits = text.filter { it.isDigit() || it == '+' }
    return digits.takeIf { it.count(Char::isDigit) >= 7 }
}

private val conversion = Regex("""([-−]?[\d.,]+)\s*(\S.*?)\s+(?:in|to|as)\s+(\S.*)""", RegexOption.IGNORE_CASE)

/** What people type that isn't a unit's name or sign. */
private val otherNames = mapOf(
    "foot" to listOf("feet"), "inch" to listOf("inches"), "pound" to listOf("lbs"), "celsius" to listOf("c", "centigrade"),
    "fahrenheit" to listOf("f"), "kilogram" to listOf("kilo"), "stone" to listOf("stone"),
    "kilometres an hour" to listOf("kph", "kmh"), "metre" to listOf("meter"), "kilometre" to listOf("kilometer"),
    "centimetre" to listOf("centimeter"), "millimetre" to listOf("millimeter"), "litre" to listOf("liter"),
    "millilitre" to listOf("milliliter"), "square metre" to listOf("m2", "sq m", "square meter"),
    "square foot" to listOf("ft2", "sq ft", "square feet"),
)

private fun MeasureUnit.isCalled(text: String): Boolean {
    val name = name.lowercase()
    val names = listOf(name, name.substringBefore(" (")) + otherNames[name].orEmpty()
    return symbol.equals(text, ignoreCase = true) || names.any { it == text || "${it}s" == text }
}

/** The answer if [query] asks for one unit in another, such as "5 km in miles", else null. */
fun unitAnswer(query: String): String? {
    val (number, from, to) = conversion.matchEntire(query.trim())?.destructured ?: return null
    val value = typedNumber(number) ?: return null
    // Both from one kind: "m" is a length, "MB" is data.
    return UNITS.firstNotNullOfOrNull { kind ->
        val a = kind.units.firstOrNull { it.isCalled(from.lowercase()) }
        val b = kind.units.firstOrNull { it.isCalled(to.lowercase()) }
        if (a == null || b == null) null
        else "${plain(convert(value, a, b))} ${b.symbol}"
    }
}

/** Something besides an app that matches what was typed. */
data class Found(val key: String, val title: String, val detail: String, val glyph: Glyph, val open: () -> Unit)

/** One of Android's own settings pages; [words] are other things people call it. */
class PhoneSetting(private val english: String, val action: String, private vararg val words: String) {
    val name get() = t(english)
    fun matches(query: String) = (words.toList() + english + name).any { it.startsWith(query, ignoreCase = true) || it.contains(" $query", ignoreCase = true) }
}

internal val PHONE_SETTINGS = listOf(
    PhoneSetting("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, "wifi", "internet"),
    PhoneSetting("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
    PhoneSetting("Mobile network", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, "roaming", "sim"),
    PhoneSetting("Mobile data use", Settings.ACTION_DATA_USAGE_SETTINGS, "data usage"),
    PhoneSetting("Aeroplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, "airplane", "flight mode"),
    PhoneSetting("VPN", Settings.ACTION_VPN_SETTINGS),
    PhoneSetting("NFC", Settings.ACTION_NFC_SETTINGS, "contactless"),
    PhoneSetting("Display", Settings.ACTION_DISPLAY_SETTINGS, "brightness", "screen", "font size", "dark mode"),
    PhoneSetting("Sound", Settings.ACTION_SOUND_SETTINGS, "volume", "ringtone", "vibration"),
    PhoneSetting("Battery saver", Settings.ACTION_BATTERY_SAVER_SETTINGS, "power saving"),
    PhoneSetting("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "space"),
    PhoneSetting("Apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, "permissions", "uninstall"),
    PhoneSetting("Default apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    PhoneSetting("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps"),
    PhoneSetting("Security", Settings.ACTION_SECURITY_SETTINGS, "screen lock", "fingerprint", "password"),
    PhoneSetting("Privacy", Settings.ACTION_PRIVACY_SETTINGS),
    PhoneSetting("Date and time", Settings.ACTION_DATE_SETTINGS, "time zone"),
    PhoneSetting("Language", Settings.ACTION_LOCALE_SETTINGS),
    PhoneSetting("Keyboard", Settings.ACTION_INPUT_METHOD_SETTINGS),
    PhoneSetting("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneSetting("Accounts", Settings.ACTION_SYNC_SETTINGS, "sync"),
    PhoneSetting("Printing", Settings.ACTION_PRINT_SETTINGS),
    PhoneSetting("About phone", Settings.ACTION_DEVICE_INFO_SETTINGS, "android version", "software"),
    PhoneSetting("All phone settings", Settings.ACTION_SETTINGS, "settings"),
)

fun phoneSettings(query: String) = query.trim().let { typed -> if (typed.length < 2) emptyList() else PHONE_SETTINGS.filter { it.matches(typed) }.take(3) }
