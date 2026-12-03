package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The UI must only claim tile activation after Android's returned result. */
@RunWith(AndroidJUnit4::class)
class V2HudQuickTileOnboardingAndroidTest {
    @Test fun resultMessagesDistinguishAddedAlreadyAddedAndRejected() {
        assertTrue(quickTileResultMessage(2).contains("added"))
        assertTrue(quickTileResultMessage(1).contains("already added"))
        assertTrue(quickTileResultMessage(0).contains("not added"))
        assertTrue(quickTileResultMessage(1003).contains("not added"))
    }
}
