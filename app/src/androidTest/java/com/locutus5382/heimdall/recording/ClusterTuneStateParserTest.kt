package com.locutus5382.heimdall.recording

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClusterTuneStateParserTest {
    @Test fun autoTuneGoalIsATargetOnly() {
        val result = parseClusterTuneState("""{"auto_tune":{"active":true,"target_fps":60}}""")
        assertEquals(true,result.autoActive)
        assertEquals(60,result.targetFps)
        assertNull(parseClusterTuneState("{}").targetFps)
    }

    @Test fun parsesOnlyReadOnlyStateWithoutInventingMissingLimits() {
        val result = parseClusterTuneState("""
          {
            "profile": {"id":"p1","name":"Eco"},
            "effective":{"name":"Eco active","source":"manual"},
            "execution_method":"shizuku",
            "cpu":[
              {"id":7,"max_khz":2350000},
              {"id":0,"max_khz":null},
              {"id":3,"max_khz":1800000}
            ],
            "gpu":{"max_hz":600000000}
          }
        """.trimIndent())
        assertEquals("Eco", result.profile)
        assertEquals("Eco active", result.effectiveName)
        assertEquals("manual", result.effectiveSource)
        assertEquals(listOf(0 to null, 3 to 1800L, 7 to 2350L),
            result.cpuMaximumsMHz)
        assertEquals(600.0, result.gpuMaximumMHz!!, 0.0001)
    }

    @Test fun absentProfileAndHardwareValuesRemainUnknown() {
        val result = parseClusterTuneState("""
            {"profile":null,"effective":null,"cpu":[{"id":2,"max_khz":0}],
              "gpu":null,"execution_method":null}
        """.trimIndent())
        assertNull(result.profile)
        assertNull(result.effectiveName)
        assertEquals(listOf(2 to null), result.cpuMaximumsMHz)
        assertNull(result.gpuMaximumMHz)
        assertNull(result.executionMethod)
    }
    @Test fun explicitNullFieldsStayUnknown() {
        val result = parseClusterTuneState("""
            {"profile":{"name":null}, "effective":{"name":null,"source":null},
              "execution_method":null,"cpu":[],"gpu":{"max_hz":null}}
        """.trimIndent())
        assertNull(result.profile)
        assertNull(result.effectiveName)
        assertNull(result.effectiveSource)
        assertNull(result.executionMethod)
        assertNull(result.gpuMaximumMHz)
    }

    @Test fun tooManyPoliciesAreBoundedAndDuplicateIdsAreNotRepeated() {
        val entries = (0..20).joinToString(",") {
            """{"id":$it,"max_khz":2000000}"""
        }
        val state = parseClusterTuneState(
            """{"cpu":[$entries],"profile":{"name":"Eco"}}"""
        )
        assertEquals(16, state.cpuMaximumsMHz.size)
        assertEquals(0, state.cpuMaximumsMHz.first().first)
        assertEquals(15, state.cpuMaximumsMHz.last().first)
    }
}
