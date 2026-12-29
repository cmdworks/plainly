package dev.plainly.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class AwayAppsTest {
    @Test fun aSecondCopyHasItsOwnKey() {
        assertEquals("chat/chat.Main", AppEntry("chat", "chat.Main", "Chat").key)
        assertEquals("chat/chat.Main#10", AppEntry("chat", "chat.Main", "Chat", user = 10).key)
    }

    private fun away(key: String) = keepsPlace(key, profiles = setOf(10, 11), locked = setOf(11), awayPackages = setOf("sd"))

    @Test fun appsOnMissingStorageKeepTheirPlace() {
        assertEquals(true, away("sd/sd.Main"))
        assertEquals(true, away("sd/sd.Main#10"))
    }

    @Test fun appsOfALockedOrPausedProfileKeepTheirPlace() = assertEquals(true, away("chat/chat.Main#11"))

    @Test fun removedAppsAndProfilesDoNot() {
        assertEquals(false, away("chat/chat.Main"))
        assertEquals(false, away("chat/chat.Main#10"))
        assertEquals(false, away("sd/sd.Main#99"))
    }
}
