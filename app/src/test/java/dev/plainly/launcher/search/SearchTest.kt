package dev.plainly.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTest {
    @Test fun sumsAreAnswered() {
        assertEquals("14", sumAnswer("2+3*4"))
        assertEquals("2.5", sumAnswer("5 / 2"))
        assertEquals("96", sumAnswer("12 x 8"))
        assertEquals("7", sumAnswer("10-3"))
        assertEquals("2,000", sumAnswer("1,000*2"))
    }

    @Test fun namesAndPlainNumbersAreNotSums() {
        listOf("maps", "2048", "x", "1+", "1/0", "e+e", "+91 98765 43210").forEach { assertNull(it, sumAnswer(it)) }
    }

    @Test fun unitsAreConverted() {
        assertEquals("3.106855961 mi", unitAnswer("5 km in miles"))
        assertEquals("12.7 cm", unitAnswer("5 in in cm"))
        assertEquals("212 °F", unitAnswer("100c to f"))
        assertEquals("−40 °C", unitAnswer("-40 F in C"))
        assertEquals("1,000 MB", unitAnswer("1 GB in mb"))
        assertEquals("1.8288 m", unitAnswer("6 feet as metres"))
        assertEquals("0.001 km", unitAnswer("1 m in km"))
    }

    @Test fun wordsAndMixedKindsAreNotConversions() {
        listOf("5 km in kg", "made in china", "5 in", "in", "5 apples in kg", "km in miles").forEach { assertNull(it, unitAnswer(it)) }
    }

    @Test fun phoneSettingsAreFoundByOtherNamesToo() {
        fun names(query: String) = phoneSettings(query).map { it.name }
        assertEquals(listOf("Wi-Fi"), names("wifi"))
        assertEquals(listOf("Display"), names("bright"))
        assertEquals(listOf("Security"), names("lock"))
        assertEquals(emptyList<String>(), names("b"))
        assertEquals(emptyList<String>(), names("zebra"))
    }

    @Test fun phoneNumbersCanBeCalled() {
        assertEquals("+919876543210", phoneNumber("+91 98765-43210"))
        assertEquals("18001234", phoneNumber("1800 1234"))
        listOf("10-5", "2048", "abc12345", "12345+1").forEach { assertNull(it, phoneNumber(it)) }
    }
}
