package dev.plainly.launcher.calculator

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class CalculatorScreenTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun switchOn() { BuiltIn.CALCULATOR.set(context, true) }

    private fun open() = ActivityScenario.launch(CalculatorActivity::class.java)
    private fun tap(vararg keys: String) = keys.forEach { compose.onNodeWithContentDescription(it).performClick() }
    private fun main(text: String) = compose.onNodeWithTag("main").assertTextEquals(text)
    private fun sub(text: String) = compose.onNodeWithTag("sub").assertTextEquals(text)

    private fun save(name: String) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun theResultShowsWhileTyping() {
        open().use {
            main("0")
            tap("1", "2", "Multiply", "Brackets", "3", "Plus", "4")
            main("12×(3+4"); sub("84")
            tap("Equals")
            main("84"); sub("12×(3+4)")
        }
    }

    @Test fun thousandsAreGroupedInResults() {
        open().use { tap("1", "0", "0", "0", "Multiply", "2", "Equals"); main("2,000") }
    }

    @Test fun mistakesAreSaid() {
        open().use { tap("5", "Divide", "0", "Equals"); main("Can't work that out") }
    }

    @Test fun scientificKeysAreBehindTheSciButton() {
        open().use {
            compose.onNodeWithContentDescription("Sine").assertDoesNotExist()
            compose.onNodeWithText("Sci").performClick()
            tap("Sine", "9", "0", "Equals")
            main("1")
            compose.onNodeWithText("DEG").performClick()
            compose.onNodeWithText("RAD").assertIsDisplayed()
            tap("Clear", "Second functions", "Sine", "1")
            main("sin⁻¹(1")
            save("calculator-sci")
        }
        // Remembered next time.
        open().use { compose.onNodeWithContentDescription("Sine").assertIsDisplayed() }
    }

    @Test fun historyKeepsReusesAndClears() {
        open().use {
            tap("2", "Plus", "3", "Equals", "Clear")
            compose.onNodeWithText("History").performClick()
            compose.onNodeWithText("2+3").assertIsDisplayed()
            save("calculator-history")
            compose.onNodeWithText("2+3").performClick()
            main("2+3"); sub("5")
            compose.onNodeWithText("History").performClick()
            compose.onNodeWithText("Clear history").performClick()
            compose.onNodeWithText("Nothing yet").assertIsDisplayed()
        }
    }

    @Test fun holdingTheResultCopiesIt() {
        open().use {
            tap("6", "Multiply", "7", "Equals")
            compose.onNodeWithTag("main").performTouchInput { longClick() }
            compose.waitForIdle()
            val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
            assertEquals("42", clip?.getItemAt(0)?.text.toString())
        }
    }

    @Test fun theSumSurvivesTheScreenBeingRecreated() {
        open().use { screen ->
            tap("1", "2", "Plus", "3")
            screen.recreate()
            main("12+3"); sub("15")
            save("calculator")
        }
    }

    @Test fun historyShowsTheNumberAnsStoodFor() {
        open().use {
            tap("2", "Plus", "3", "Equals", "Multiply", "2", "Equals")
            main("10")
            compose.onNodeWithText("History").performClick()
            compose.onNodeWithText("5×2").assertIsDisplayed()
        }
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
    private fun answer(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    @Test fun convertingUnits() {
        open().use {
            compose.onNodeWithText("Tools").performClick()
            field("Value").performTextReplacement("5")
            answer("0.005 km")
            compose.onNodeWithText("To: km").performClick()
            compose.onNodeWithText("Foot (ft)").performClick()
            answer("16.40419948 ft")
            save("calculator-convert")
            compose.onNodeWithText("Swap").performClick()
            answer("1.524 m")
        }
    }

    @Test fun splittingABill() {
        open().use {
            compose.onNodeWithText("Tools").performClick()
            compose.onNodeWithText("Tip").performScrollTo().performClick()
            field("Bill").performTextReplacement("100")
            field("Tip %").performTextReplacement("10")
            field("People").performTextReplacement("4")
            answer("27.50")
            save("calculator-tip")
        }
    }

    @Test fun theCurrencyRateIsRemembered() {
        open().use {
            compose.onNodeWithText("Tools").performClick()
            compose.onNodeWithText("Currency").performScrollTo().performClick()
            field("Rate").performTextReplacement("1.25")
            field("Amount").performTextReplacement("10")
            answer("12.50")
        }
        open().use {
            compose.onNodeWithText("Tools").performClick()
            compose.onNodeWithText("Currency").performScrollTo().performClick()
            field("Amount").performTextReplacement("100")
            answer("125.00")
        }
    }
}
