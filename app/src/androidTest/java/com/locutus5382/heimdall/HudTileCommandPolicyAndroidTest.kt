package com.locutus5382.heimdall

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.HudTileDecision
import com.locutus5382.heimdall.ui.hudTileDecision
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HudTileCommandPolicyAndroidTest {
    @Test fun noOverlayPermissionAlwaysOpensAppWithoutToggling() {
        assertEquals(HudTileDecision.OPEN_APP, hudTileDecision(false, false))
        assertEquals(HudTileDecision.OPEN_APP, hudTileDecision(true, false))
    }

    @Test fun armDisarmDoesNotDispatchRecorderCommands() {
        assertEquals(HudTileDecision.ARM, hudTileDecision(false, true))
        assertEquals(HudTileDecision.DISARM, hudTileDecision(true, true))
    }
}
