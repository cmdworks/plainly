package dev.plainly.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppIndexTest {
    private fun app(label: String, activity: String = label) = AppEntry("p", activity, label)

    @Test fun sortsIgnoringCase() = assertEquals(
        listOf("Calendar", "camera", "Clock"),
        sortApps(listOf(app("Clock"), app("camera"), app("Calendar"))).map { it.label },
    )

    @Test fun nonLettersGoUnderHash() {
        listOf("1Password", "@home", "नोट्स", "", "  ").forEach { assertEquals('#', sectionLetter(it)) }
        assertEquals('E', sectionLetter("Éditeur"))
    }

    @Test fun hashAppsSortLastSoSectionsStayTogether() = assertEquals(
        listOf("Zoom", "1Password"),
        sortApps(listOf(app("1Password"), app("Zoom"))).map { it.label },
    )

    @Test fun searchPutsPrefixMatchesFirst() = assertEquals(
        listOf("Calculator", "Camera", "Local"),
        searchApps(listOf(app("Local"), app("Camera"), app("Calculator")), " ca ").map { it.label },
    )

    @Test fun blankSearchReturnsAll() =
        assertEquals(2, searchApps(listOf(app("A"), app("B")), "  ").size)

    @Test fun twoEntriesInOnePackageStayDistinct() =
        assertNotEquals(app("Phone", "A").key, app("Phone", "B").key)

    @Test fun jumpGoesToFirstAppAtOrAfterTheLetter() {
        val apps = sortApps(listOf(app("Calc"), app("Clock"), app("Maps"), app("9GAG")))
        assertEquals(0, indexForLetter(apps, 'A'))
        assertEquals(0, indexForLetter(apps, 'C'))
        assertEquals(2, indexForLetter(apps, 'D'))
        assertEquals(3, indexForLetter(apps, 'Z'))
        assertEquals(3, indexForLetter(apps, '#'))
        assertEquals(0, indexForLetter(emptyList(), 'A'))
    }
}
