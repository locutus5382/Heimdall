package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class RecordingCadenceTest {
    @Test fun choicesAndDefault() {
        assertEquals(listOf(1_000L, 3_000L, 5_000L), RecordingCadence.options)
        assertEquals(3_000L, RecordingCadence.normalize(2_000L))
        assertEquals(3_000L, RecordingCadence.normalize(-1L))
        RecordingCadence.options.forEach { assertEquals(it, RecordingCadence.normalize(it)) }
    }

    @Test fun freshnessAllowsNormalFiveSecondTickButNotMissedTick() {
        assertEquals(4_000L, RecordingCadence.alertFreshnessMs(2_000L))
        assertEquals(7_000L, RecordingCadence.alertFreshnessMs(5_000L))
        assertEquals(7_000L, RecordingCadence.readingFreshnessMs(5_000L))
    }
}
