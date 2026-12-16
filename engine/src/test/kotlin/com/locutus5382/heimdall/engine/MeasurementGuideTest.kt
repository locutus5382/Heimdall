package com.locutus5382.heimdall.engine

import org.junit.Test
import org.junit.Assert.*

class MeasurementGuideTest {
    @Test fun allChapters() = assertEquals(10,guideSearch("   ").size)
    @Test fun termsAcrossFields() = assertEquals(listOf(GuideTopic.MEMORY),guideSearch("pss   RAM"))
    @Test fun percentile() = assertTrue(GuideTopic.STATS in guideSearch("P95"))
    @Test fun unknown() = assertTrue(guideSearch("zzzz").isEmpty())
    @Test fun panUsesVisibleSpan() = assertEquals(.25f,panChart(.375f,4,.5f),.0001f)
    @Test fun clampAndReset() {
        assertEquals(.875f,panChart(.85f,8,-.9f),.0001f)
        assertEquals(0f,panChart(.5f,1,-1f),.0001f)
        assertEquals(0f,panChart(Float.NaN,2,Float.NaN),.0001f)
    }
}
