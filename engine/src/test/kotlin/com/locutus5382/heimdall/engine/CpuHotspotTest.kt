package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class CpuHotspotTest {
    private fun sample(cores: Map<Int, Double>) = DeviceSample(
        observedAtMs = 100L, cpuLoadPercent = 30.0,
        batteryLevelPercent = null, batteryTemperatureC = null,
        availableMemoryMiB = null, cpuClockMHz = null, gpuClockMHz = null,
        cpuCoreLoadPercent = cores,
    )

    @Test fun busiestCoreIsNotOverallCpuMean() {
        val data = sample(mapOf(0 to 10.0, 3 to 91.3, 7 to 55.0))
        assertEquals(3, data.busiestObservedCore()?.first)
        assertEquals(91.3, data.busiestObservedCore()!!.second, 0.0001)
        assertEquals(30.0, data.cpuLoadPercent!!, 0.0001)
    }

    @Test fun missingOrInvalidCoreDataIsNeverZero() {
        assertNull(sample(emptyMap()).busiestObservedCore())
        assertNull(sample(mapOf(1 to Double.NaN, 2 to -4.0)).busiestObservedCore())
        assertEquals(5, sample(mapOf(-1 to 100.0, 5 to 9.0,
            129 to 99.0)).busiestObservedCore()?.first)
    }

    @Test fun tiesPreferStableLowestCoreNumber() {
        assertEquals(1, sample(mapOf(7 to 92.0, 1 to 92.0))
            .busiestObservedCore()?.first)
    }
}
