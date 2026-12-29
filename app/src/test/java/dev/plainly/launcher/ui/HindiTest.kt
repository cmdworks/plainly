package dev.plainly.launcher.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

class HindiTest {
    private val before = Locale.getDefault()
    @After fun back() = Locale.setDefault(before)

    /** Where words are kept in a list or an enum and turned into the phone's language only when shown. */
    private val kept = listOf(
        "ui/Theme.kt" to """[A-Z]+\("([^"]+)"""", "layout/HomeLayout.kt" to """[A-Z]+\("([^"]+)", \d""", "timer/TimerActivity.kt" to """\b[A-Z]+\("([^"]+)"\)""",
        "files/FileWork.kt" to """\b[A-Z]+\("([^"]+)"\)""", "files/FileWork.kt" to """^    "([^"]+)" to """", "notes/Notes.kt" to """\b[A-Z]+\("([^"]+)"\)""",
        "gallery/PhotoEditor.kt" to """\b[A-Z]+\("([^"]+)"\)""", "gesture/Gestures.kt" to """[A-Z_]+\("([^"]+)", G|Action\("[^"]+", "([^"]+)"""",
        "BuiltIn.kt" to """[A-Z]+\("([^"]+)", "|Glyph\.\w+, "([^"]+)"""", "calculator/Sums.kt" to """Measure(?:Unit)?\("([^"]+)"""",
        "search/Search.kt" to """PhoneSetting\("([^"]+)"""", "calculator/CalculatorActivity.kt" to """(?:Button|tool)\(Key\.\w+, "[^"]*", "([^"]{2,})"""",
    )

    private fun said(): Set<String> {
        val code = listOf("src/main/java", "src/full/java", "src/play/java").map(::File).flatMap { it.walkTopDown().filter { file -> file.extension == "kt" } }
        val spoken = Regex("""\bt\((?:if \(.*?\) )?"((?:[^"\\]|\\.)*)"(?: else "((?:[^"\\]|\\.)*)")?""")
        val shown = code.flatMap { file -> spoken.findAll(file.readText()).flatMap { it.groupValues.drop(1) } }.filterNot { "\$" in it }
        val main = "src/main/java/dev/plainly/launcher"
        val lists = kept.flatMap { (file, pattern) ->
            Regex(pattern, RegexOption.MULTILINE).findAll(File(main, file).readText()).flatMap { it.groupValues.drop(1) }.toList().also { check(it.isNotEmpty()) { file } }
        }
        return (shown + lists).filter { it.isNotEmpty() }.map { it.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"") }.toSet()
    }

    @Test fun everythingTheScreenSaysIsInHindi() {
        val said = said()
        check(said.size > 550) { said.size }
        assertEquals(emptyList<String>(), said.filter { it !in HINDI })
    }

    @Test fun theSameThingsAreFilledIn() {
        val slot = Regex("%[sd%]")
        HINDI.filterKeys { "%s" in it || "%d" in it }.forEach { (english, hindi) ->
            assertEquals(english, slot.findAll(english).map { it.value }.toList().sorted(), slot.findAll(hindi).map { it.value }.toList().sorted())
        }
        // Whoever fills these in counts on the order.
        assertEquals("आज 2 हुए, कुल 5", hindi { t("%d of %d done today", 2, 5) })
    }

    private fun <T> hindi(run: () -> T): T { Locale.setDefault(Locale.forLanguageTag("hi-IN")); return run() }

    @Test fun theLanguageIsThePhones() {
        Locale.setDefault(Locale.UK)
        assertEquals("Settings", t("Settings"))
        assertEquals("सेटिंग", hindi { t("Settings") })
        assertEquals("10% off", hindi { t("10% off") })
        Locale.setDefault(Locale.GERMANY)
        assertEquals("3 items", t("%s items", 3))
    }
}
