package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudVisibilityGateTest {
    @Test fun idleHudDoesNotDependOnRecorderPhase() {
        val ready = HudVisibilityGate.resolve(true, true, false, false)
        assertTrue(ready.show)
        assertEquals(HudVisibilityGate.Reason.ENABLED, ready.reason)
    }

    @Test fun suppressionReasonsAreDeterministic() {
        assertEquals(HudVisibilityGate.Reason.DISABLED,
            HudVisibilityGate.resolve(false, true, false, false).reason)
        assertEquals(HudVisibilityGate.Reason.PERMISSION_REQUIRED,
            HudVisibilityGate.resolve(true, false, false, false).reason)
        assertEquals(HudVisibilityGate.Reason.APP_FOREGROUND,
            HudVisibilityGate.resolve(true, true, true, false).reason)
        assertEquals(HudVisibilityGate.Reason.WINDOW_DETACH_PENDING,
            HudVisibilityGate.resolve(true, true, false, true).reason)
    }
}
