package com.locutus5382.heimdall.engine.duko

import org.junit.Test
import org.junit.Assert.*

class SessionClockTest {
    private val t=1797000000000L
    private fun range(a: Long,b: Long)=requireNotNull(SessionClock.from(t+a,t+b))
    @Test fun partial() = assertEquals(5000L,range(0,8000).overlapMs(range(3000,12000)))
    @Test fun contained() = assertEquals(2000L,range(0,8000).overlapMs(range(3000,5000)))
    @Test fun separate() = assertEquals(0L,range(0,8000).overlapMs(range(8000,9000)))
    @Test fun missingOrInvalid() {
        assertNull(SessionClock.from(t,null))
        assertNull(SessionClock.from(t,t-1))
        assertNull(SessionClock.from(t/1000,t/1000+60))
    }
}
