package com.locutus5382.heimdall

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.HudTileDecision
import com.locutus5382.heimdall.ui.hudTileDecision
import com.locutus5382.heimdall.ui.v2.mayToggleHud
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HudTileCommandPolicyAndroidTest {
    @Test fun noOverlayPermissionAlwaysOpensAppWithoutToggling() {
        assertEquals(HudTileDecision.OPEN_APP, hudTileDecision(false, false))
        assertEquals(HudTileDecision.OPEN_APP, hudTileDecision(true, false))
    }

    @Test fun liveCanDisarmHudEvenAfterPermissionRevocation() {
        assertTrue(mayToggleHud(true, false))
        assertTrue(mayToggleHud(true, true))
        assertTrue(mayToggleHud(false, true))
        assertFalse(mayToggleHud(false, false))
    }

    @Test fun armDisarmDoesNotDispatchRecorderCommands() {
        assertEquals(HudTileDecision.ARM, hudTileDecision(false, true))
        assertEquals(HudTileDecision.DISARM, hudTileDecision(true, true))
    }
}
