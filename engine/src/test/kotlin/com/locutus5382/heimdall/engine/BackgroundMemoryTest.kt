package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class BackgroundMemoryTest {
    @Test fun excludesFailedSamples() {
        val empty = BackgroundMemory()
        assertSame(empty, empty.add(-1).add(0))
        assertEquals("No samples", empty.summary())
    }
    @Test fun summaryUsesKiBAndRetainsPeak() {
        assertEquals("75.0 avg / 100.0 peak MiB · n=2",
            BackgroundMemory().add(102400).add(51200).summary())
    }
    @Test fun handlesCriticalTrimBeforeUiHidden() {
        for (level in listOf(10,15,20,80)) {
            assertTrue(releaseBackgroundCaches(level,false))
            assertFalse(releaseBackgroundCaches(level,true))
        }
        assertFalse(releaseBackgroundCaches(5,false))
    }
}

class ResourceBudgetTest {
    @Test fun averagesCoreTimeAcrossDifferentIntervals() {
        val load = ProcessLoad().add(20000,10000).add(0,30000)
        assertEquals(" · CPU 50.0% (40s)",load.summary())
        assertSame(load,load.add(-1,500).add(50,0))
    }
    @Test fun rasterFitsEvenWithStridePadding() {
        assertEquals(2f,reportRasterScale(3),0f)
        for (n in 1..12) {
            val scale = reportRasterScale(n)
            val stride = ((595*scale).toInt()+1)/2*4
            assertTrue(stride * (842*scale).toInt() * n <= 12 * 1024 * 1024)
        }
    }
}
