package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class PolicyClockTraceAccumulatorTest {
    @Test fun preservesPolicyIdentityAndMissingCeilings() {
        val a = PolicyClockTraceAccumulator(DukoWindow(0, 9000), 3000)
        a.accept(0, mapOf("policy4" to 1800L), mapOf("policy4" to 2200L), mapOf("policy4" to 2800L))
        a.accept(3000, mapOf("policy4" to 1900L), emptyMap(), mapOf("policy4" to 2800L))
        a.accept(6000, mapOf("policy4" to 2000L), mapOf("policy4" to 2400L), mapOf("policy4" to 2800L))
        val p = a.result().single()
        assertEquals("policy4", p.policyId)
        assertEquals(3, p.current.samples)
        assertEquals(2, p.ceiling.samples)
        assertEquals(2300.0, p.ceiling.arithmeticMean!!, 0.001)
        assertFalse(p.ceiling.trace.last().continuousFromPrevious)
        assertEquals(2800.0, p.hardware.maximum!!, 0.001)
    }
    @Test fun boundsPolicyAllocation() {
        val a = PolicyClockTraceAccumulator(DukoWindow(0, 9000), 3000)
        a.accept(0, (0..100).associate { "policy$it" to 1000L }, emptyMap(), emptyMap())
        assertEquals(16, a.result().size)
        assertEquals(0, a.result().first().ceiling.samples)
    }
}
