package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudStartRetryGateTest {
    @Test fun repeatedReadyRendersAndFastTapsCannotDispatchDuplicateStart() {
        val gate = HudStartRetryGate()
        assertTrue(gate.acquire(10_000))
        // READY may be re-rendered arbitrarily often; no state reset occurs.
        repeat(30) { assertFalse(gate.acquire(10_100L + it * 100L)) }
        assertFalse(gate.acquire(14_999))
        assertTrue(gate.acquire(15_000))
        assertFalse(gate.acquire(15_001))
    }

    @Test fun rejectedLaunchCanBeRetriedImmediately() {
        val gate = HudStartRetryGate()
        assertTrue(gate.acquire(42))
        assertFalse(gate.acquire(43))
        gate.reset()
        assertTrue(gate.acquire(43))
    }

    @Test fun confirmedRecordingResetsGuardForNextRun() {
        val gate = HudStartRetryGate()
        assertTrue(gate.acquire(3_000))
        gate.reset() // new authoritative session became RECORDING
        assertTrue(gate.acquire(3_001))
    }

    @Test fun elapsedClockRollbackDoesNotPermanentlySuppressCommands() {
        val gate = HudStartRetryGate()
        assertTrue(gate.acquire(123_456))
        assertTrue(gate.acquire(12)) // conservative on abnormal reboot/clock reset
        assertFalse(gate.acquire(13))
    }

    @Test fun rejectsInvalidRetryWindow() {
        try {
            HudStartRetryGate(0)
            fail("Zero retry window should be rejected")
        } catch (_: IllegalArgumentException) {
        }
    }
}
