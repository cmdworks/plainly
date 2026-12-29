package dev.plainly.launcher.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SumsTest {
    private fun convert(kind: String, from: String, to: String, value: Double): Double {
        val units = UNITS.first { it.name == kind }.units
        return convert(value, units.first { it.symbol == from }, units.first { it.symbol == to })
    }

    @Test fun knownConversions() {
        assertEquals(1.609344, convert("Length", "mi", "km", 1.0), 1e-9)
        assertEquals(30.48, convert("Length", "ft", "cm", 1.0), 1e-9)
        assertEquals(0.45359237, convert("Weight", "lb", "kg", 1.0), 1e-12)
        assertEquals(4046.8564224, convert("Area", "ac", "m²", 1.0), 1e-6)
        assertEquals(3.785411784, convert("Volume", "gal (US)", "L", 1.0), 1e-9)
        assertEquals(4.54609, convert("Volume", "gal (UK)", "L", 1.0), 1e-9)
        assertEquals(100.0, convert("Speed", "km/h", "m/s", 360.0), 1e-9)
        assertEquals(8.0, convert("Data", "MB", "Mbit", 1.0), 1e-9)
        assertEquals(1.024, convert("Data", "KiB", "KB", 1.0), 1e-9)
    }

    @Test fun temperatureIsNotAMultiplication() {
        assertEquals(212.0, convert("Temperature", "°C", "°F", 100.0), 1e-9)
        assertEquals(-40.0, convert("Temperature", "°F", "°C", -40.0), 1e-9)
        assertEquals(0.0, convert("Temperature", "K", "°C", 273.15), 1e-9)
    }

    @Test fun everyUnitGoesThereAndBack() = UNITS.forEach { kind ->
        assertEquals(kind.units.size, kind.units.map { it.symbol }.toSet().size)
        kind.units.forEach { a -> kind.units.forEach { b ->
            assertEquals("${a.symbol} ${b.symbol}", 7.0, convert(convert(7.0, a, b), b, a), 1e-6)
        } }
    }

    @Test fun moneySums() {
        assertEquals(60.0, afterDiscount(80.0, 25.0), 1e-9)
        val split = splitBill(100.0, 10.0, 4)
        assertEquals(10.0, split.tip, 1e-9); assertEquals(110.0, split.total, 1e-9); assertEquals(27.5, split.each, 1e-9)
        assertEquals(888.49, loanPayment(10_000.0, 12.0, 12)!!, 0.01)
        assertEquals(100.0, loanPayment(1200.0, 0.0, 12)!!, 1e-9)
        assertEquals(null, loanPayment(1200.0, 5.0, 0))
    }

    @Test fun datesApart() {
        val a = LocalDate.of(2026, 1, 31)
        assertEquals(DatesApart(29, "4 weeks, 1 day", "1 month, 1 day"), datesApart(a, LocalDate.of(2026, 3, 1)))
        assertEquals(datesApart(a, LocalDate.of(2026, 3, 1)), datesApart(LocalDate.of(2026, 3, 1), a))
        assertEquals(DatesApart(0, "0 days", "0 days"), datesApart(a, a))
        assertTrue(datesApart(a, LocalDate.of(2028, 3, 31)).calendar.startsWith("2 years, 2 months"))
    }

    @Test fun typedNumbers() {
        assertEquals(1.5, typedNumber("1,5")!!, 0.0)
        assertEquals(1234.5, typedNumber("1,234.5")!!, 0.0)
        assertEquals(-3.0, typedNumber("-3")!!, 0.0)
        listOf("", "-", "1.2.3", "NaN", "1e999").forEach { assertEquals(it, null, typedNumber(it)) }
    }
}
