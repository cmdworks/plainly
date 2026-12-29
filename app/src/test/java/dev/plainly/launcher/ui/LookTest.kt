package dev.plainly.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.plainly.launcher.notes.CHECK
import dev.plainly.launcher.notes.CHECKED
import dev.plainly.launcher.notes.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.LocalTime

/** The parts every screen is made of. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class LookTest {
    @get:Rule val compose = createComposeRule()

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test fun allTextCanBeReadInLightAndDark() {
        listOf(LightColors to LightLook, DarkColors to DarkLook).forEach { (colors, look) ->
            listOf(colors.background, colors.surface, look.ground).forEach { behind ->
                listOf(colors.onBackground, colors.onSurfaceVariant, colors.primary, colors.error).forEach { text ->
                    assertTrue("$text on $behind: ${contrast(text, behind)}", contrast(text, behind) >= 4.5f)
                }
                assertTrue("off switch on $behind", contrast(look.ring, behind) >= 3f)
            }
        }
        assertTrue(contrast(OnEmber, Ember) >= 4.5f)
    }

    @Test fun everyColourCanBeRead() = Accent.entries.forEach { one ->
        assertTrue("${one.label} dot", contrast(OnEmber, one.dot) >= 4.5f)
        listOf(LightColors.background, LightColors.surface, LightLook.ground).forEach { assertTrue("${one.label} in light", contrast(one.onLight, it) >= 4.5f) }
        listOf(DarkColors.background, DarkColors.surface, DarkLook.ground).forEach { assertTrue("${one.label} in dark", contrast(one.onDark, it) >= 4.5f) }
    }

    @Test fun aSwitchRowSaysAndChangesItsState() {
        var on by mutableStateOf(false)
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { Column { SwitchRow("Notes", on) { on = it } } } }
        compose.onNodeWithText("Notes").assertIsOff().performClick()
        compose.onNodeWithText("Notes").assertIsOn()
    }

    @Test fun aSliderCanBeMovedWithoutDragging() {
        var value by mutableStateOf(0.2f)
        compose.setContent { PlainlyTheme(ThemeMode.LIGHT) { LineSlider(value, { value = it }, "Light") } }
        compose.onNodeWithContentDescription("Light").assertRangeInfoEquals(ProgressBarRangeInfo(0.2f, 0f..1f))
        compose.onNodeWithContentDescription("Light").performSemanticsAction(SemanticsActions.SetProgress) { it(0.7f) }
        compose.runOnIdle { assertEquals(0.7f, value, 0.01f) }
    }

    @Test fun barButtonsAreNamedAndBigEnough() {
        var taps = 0
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) { Bar { BarButton(Glyph.SEARCH, "Search") { taps++ }; MainDot(Glyph.PLUS, "New note") { taps++ } } }
        }
        listOf("Search", "New note").forEach {
            compose.onNodeWithContentDescription(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        }
        compose.runOnIdle { assertEquals(2, taps) }
    }

    @Test fun theDotOnHomeIsWhereTheDayIs() {
        assertEquals(0f, dayPassed(LocalTime.MIDNIGHT), 0f)
        assertEquals(0.5f, dayPassed(LocalTime.NOON), 0f)
        assertEquals(0.75f, dayPassed(LocalTime.of(18, 0)), 0f)
    }

    private val evening = LocalDateTime.of(2026, 12, 27, 21, 40)
    private fun line(alarm: LocalDateTime?, vararg notes: Note) = homeLine(evening, alarm, notes.toList(), clock = LocalTime::toString)
    private val packing = Note(1, "Weekend trip\n${CHECK}Jacket\n${CHECK}Book\n${CHECKED}Passport", 1, pinned = true)

    @Test fun theLineUnderTheClockSaysTheNextAlarm() {
        assertEquals("Alarm at 22:30", line(LocalDateTime.of(2026, 12, 27, 22, 30), packing))
        assertEquals("Alarm at 07:00 tomorrow", line(LocalDateTime.of(2026, 12, 28, 7, 0)))
    }

    @Test fun theLineSaysTheEventIfItComesBeforeTheAlarm() {
        fun line(event: LocalDateTime, alarm: LocalDateTime?) = homeLine(evening, alarm, listOf(packing), "Dentist" to event, LocalTime::toString)
        val night = LocalDateTime.of(2026, 12, 27, 22, 30)
        val morning = LocalDateTime.of(2026, 12, 28, 9, 30)
        assertEquals("Dentist at 22:30", line(night, morning))
        assertEquals("Dentist at 09:30 tomorrow", line(morning, null))
        assertEquals("Alarm at 22:30", line(morning, night))
        assertEquals("Weekend trip, 2 left", line(evening, null))
    }

    @Test fun withoutAnAlarmSoonItSaysWhatIsLeftOnThePinnedList() {
        assertEquals("Weekend trip, 2 left", line(LocalDateTime.of(2026, 12, 30, 7, 0), packing))
        assertNull(line(null))
        assertNull(line(null, packing.copy(pinned = false)))
        assertNull(line(null, packing.copy(text = "Weekend trip\n${CHECKED}Passport")))
    }

    /** Home can be seen by anyone holding the phone. */
    @Test fun lockedAndDeletedNotesStayOffHome() {
        assertNull(line(null, packing.copy(locked = true)))
        assertNull(line(null, packing.copy(deleted = 1)))
    }
}
