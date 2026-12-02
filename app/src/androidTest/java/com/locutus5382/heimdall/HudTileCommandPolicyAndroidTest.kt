package com.locutus5382.heimdall

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.HudTileDecision
import com.locutus5382.heimdall.ui.hudTileDecision
import com.locutus5382.heimdall.ui.v2.mayToggleHud
import com.locutus5382.heimdall.ui.v2.setHudArmed
import com.locutus5382.heimdall.recording.HudProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HudTileCommandPolicyAndroidTest {
    @Test fun permissionRevocationStillAllowsQuickSettingsDisarm() {
        assertEquals(HudTileDecision.OPEN_APP, hudTileDecision(false, false))
        assertEquals(HudTileDecision.DISARM, hudTileDecision(true, false))
    }

    @Test fun liveCanDisarmHudEvenAfterPermissionRevocation() {
        assertTrue(mayToggleHud(true, false))
        assertTrue(mayToggleHud(true, true))
        assertTrue(mayToggleHud(false, true))
        assertFalse(mayToggleHud(false, false))
    }

    @Test fun liveDisarmIsLocalAndSurvivesRejectedBackgroundServiceDispatch() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val store = HudProfileStore(app)
        val prior = store.enabled()
        val rejected = object : ContextWrapper(app) {
            override fun startService(service: Intent): ComponentName? {
                throw IllegalStateException("simulated background restriction")
            }
            override fun startForegroundService(service: Intent): ComponentName? {
                throw IllegalStateException("simulated background restriction")
            }
        }
        try {
            store.setEnabled(true)
            assertNull(setHudArmed(rejected, store, requested = false))
            assertFalse(store.enabled())
            assertNotNull(setHudArmed(rejected, store, requested = true))
            assertFalse(store.enabled())
        } finally {
            store.setEnabled(prior)
        }
    }

    @Test fun armDisarmDoesNotDispatchRecorderCommands() {
        assertEquals(HudTileDecision.ARM, hudTileDecision(false, true))
        assertEquals(HudTileDecision.DISARM, hudTileDecision(true, true))
    }
}
