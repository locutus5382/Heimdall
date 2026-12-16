package com.locutus5382.heimdall.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryDeltaTest {
    @Test fun requiresTwoReadingsInBothModes() {
        val first = BackgroundMemory().add(1024)
        val pair = first.add(3072)
        assertEquals("",pair.deltaFromHidden(null))
        assertEquals("",first.deltaFromHidden(pair))
        assertEquals("",pair.deltaFromHidden(first))
        assertEquals(" · +1.0 MiB vs hidden",pair.deltaFromHidden(first.add(1024)))
        assertEquals(" · -1.0 MiB vs hidden",first.add(1024).deltaFromHidden(pair))
    }
}
