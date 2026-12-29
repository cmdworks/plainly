package dev.plainly.launcher.calculator

import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import kotlin.math.pow

/** [size] is how many of the kind's base unit one of these is; [zero] is where its 0 sits on the base scale. */
data class MeasureUnit(val name: String, val symbol: String, val size: Double, val zero: Double = 0.0)

data class Measure(val name: String, val units: List<MeasureUnit>)

private const val CUP = 0.2365882365

val UNITS = listOf(
    Measure("Length", listOf(
        MeasureUnit("Metre", "m", 1.0), MeasureUnit("Kilometre", "km", 1000.0), MeasureUnit("Centimetre", "cm", 0.01),
        MeasureUnit("Millimetre", "mm", 0.001), MeasureUnit("Inch", "in", 0.0254), MeasureUnit("Foot", "ft", 0.3048),
        MeasureUnit("Yard", "yd", 0.9144), MeasureUnit("Mile", "mi", 1609.344), MeasureUnit("Nautical mile", "nmi", 1852.0),
    )),
    Measure("Weight", listOf(
        MeasureUnit("Kilogram", "kg", 1.0), MeasureUnit("Pound", "lb", 0.45359237), MeasureUnit("Gram", "g", 0.001),
        MeasureUnit("Milligram", "mg", 1e-6), MeasureUnit("Tonne", "t", 1000.0), MeasureUnit("Ounce", "oz", 0.028349523125),
        MeasureUnit("Stone", "st", 6.35029318),
    )),
    Measure("Temperature", listOf(
        MeasureUnit("Celsius", "°C", 1.0, 273.15), MeasureUnit("Fahrenheit", "°F", 5.0 / 9, 459.67 * 5 / 9),
        MeasureUnit("Kelvin", "K", 1.0),
    )),
    Measure("Area", listOf(
        MeasureUnit("Square metre", "m²", 1.0), MeasureUnit("Square foot", "ft²", 0.09290304),
        MeasureUnit("Square centimetre", "cm²", 1e-4), MeasureUnit("Square inch", "in²", 0.00064516),
        MeasureUnit("Square kilometre", "km²", 1e6), MeasureUnit("Hectare", "ha", 1e4),
        MeasureUnit("Acre", "ac", 4046.8564224), MeasureUnit("Square mile", "mi²", 2589988.110336),
    )),
    Measure("Volume", listOf(
        MeasureUnit("Litre", "L", 1.0), MeasureUnit("Millilitre", "mL", 0.001), MeasureUnit("Cubic metre", "m³", 1000.0),
        MeasureUnit("Cup (US)", "cup", CUP), MeasureUnit("Tablespoon (US)", "tbsp", CUP / 16),
        MeasureUnit("Teaspoon (US)", "tsp", CUP / 48), MeasureUnit("Fluid ounce (US)", "fl oz", CUP / 8),
        MeasureUnit("Pint (US)", "pt (US)", CUP * 2), MeasureUnit("Pint (UK)", "pt (UK)", 0.56826125),
        MeasureUnit("Gallon (US)", "gal (US)", CUP * 16), MeasureUnit("Gallon (UK)", "gal (UK)", 4.54609),
    )),
    Measure("Speed", listOf(
        MeasureUnit("Kilometres an hour", "km/h", 1 / 3.6), MeasureUnit("Miles an hour", "mph", 0.44704),
        MeasureUnit("Metres a second", "m/s", 1.0), MeasureUnit("Knots", "kn", 1852 / 3600.0),
    )),
    Measure("Data", listOf(
        MeasureUnit("Megabyte", "MB", 1e6), MeasureUnit("Gigabyte", "GB", 1e9), MeasureUnit("Kilobyte", "KB", 1e3),
        MeasureUnit("Terabyte", "TB", 1e12), MeasureUnit("Byte", "B", 1.0), MeasureUnit("Kibibyte", "KiB", 1024.0),
        MeasureUnit("Mebibyte", "MiB", 1048576.0), MeasureUnit("Gibibyte", "GiB", 1073741824.0),
        MeasureUnit("Megabit", "Mbit", 125_000.0), MeasureUnit("Gigabit", "Gbit", 125_000_000.0),
    )),
)

fun convert(value: Double, from: MeasureUnit, to: MeasureUnit) = (value * from.size + from.zero - to.zero) / to.size

fun afterDiscount(price: Double, percent: Double) = price * (1 - percent / 100)

data class Split(val tip: Double, val total: Double, val each: Double)

fun splitBill(bill: Double, tipPercent: Double, people: Int): Split {
    val tip = bill * tipPercent / 100
    return Split(tip, bill + tip, (bill + tip) / people.coerceAtLeast(1))
}

/** The monthly payment that clears [amount] in [months], with interest added monthly. */
fun loanPayment(amount: Double, yearlyPercent: Double, months: Int): Double? {
    if (months <= 0) return null
    val rate = yearlyPercent / 1200
    return if (rate == 0.0) amount / months else amount * rate / (1 - (1 + rate).pow(-months))
}

data class DatesApart(val days: Long, val weeks: String, val calendar: String)

fun datesApart(a: LocalDate, b: LocalDate): DatesApart {
    val (from, to) = if (a <= b) a to b else b to a
    fun words(vararg parts: Pair<Long, String>) = parts.filter { it.first > 0 }
        .joinToString { (n, word) -> if (n == 1L) "1 $word" else "$n ${word}s" }.ifEmpty { "0 days" }
    val days = ChronoUnit.DAYS.between(from, to)
    val period = Period.between(from, to)
    return DatesApart(
        days, words(days / 7 to "week", days % 7 to "day"),
        words(period.years.toLong() to "year", period.months.toLong() to "month", period.days.toLong() to "day"),
    )
}

/** What was typed: a lone comma is a decimal point; commas beside a point group thousands. */
fun typedNumber(text: String): Double? {
    val plain = text.trim().replace('−', '-').replace(" ", "")
    val dotted = if ('.' in plain) plain.replace(",", "") else plain.replace(',', '.')
    return dotted.takeIf { Regex("-?\\d*\\.?\\d*").matches(it) }?.toDoubleOrNull()?.takeIf { it.isFinite() }
}
