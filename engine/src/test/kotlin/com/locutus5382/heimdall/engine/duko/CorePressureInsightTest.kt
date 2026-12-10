package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class CorePressureInsightTest {
    private val window = DukoWindow(0L, 10_000L)

    private fun activity(coverage: Double = 0.9, busyMean: Double = 88.0) =
        CoreActivityReport(
            window = window,
            cores = listOf(
                CoreLoadSummary(7, 9_000L, 6, busyMean, null, 98.0,
                    8_000L, 7_000L),
                CoreLoadSummary(0, 9_000L, 6, 21.0, null, 34.0,
                    6_000L, 2_000L),
            ),
            clusters = emptyList(),
            busiestCore = 7,
            busiestCluster = null,
            coverageFraction = coverage,
        )

    private fun cpu(mean: Double) = DukoStatistics.analyze(
        DukoMetric.CPU_LOAD, window,
        (0L..5L).map { tick ->
            DukoObservation(tick * 2_000L, DukoMetric.CPU_LOAD, mean)
        },
    )

    @Test fun concentratedCoreIsNotRelabeledAsAggregateCpuLoad() {
        val x = requireNotNull(CorePressureAnalysis.assess(activity(), cpu(35.0)))
        assertEquals(7, x.coreId)
        assertEquals(88.0, x.averagePercent, 0.001)
        assertEquals(35.0, x.aggregateAveragePercent!!, 0.001)
        assertEquals(98.0, x.peakPercent!!, 0.001)
        assertEquals(8_000L, x.peakAtElapsedMs)
        assertEquals(100.0 * 7 / 9, x.leadSharePercent!!, 0.001)
        assertTrue(x.concentrated)
    }

    @Test fun highOverallCpuDoesNotImplySingleCoreConcentration() {
        assertFalse(requireNotNull(CorePressureAnalysis.assess(
            activity(), cpu(84.0))).concentrated)
    }

    @Test fun absentOrPoorlyCoveredCoreStaysUnknown() {
        assertNull(CorePressureAnalysis.assess(null, cpu(35.0)))
        assertNull(CorePressureAnalysis.assess(activity(0.35), cpu(35.0)))
        val present = requireNotNull(CorePressureAnalysis.assess(activity(), null))
        assertNull(present.aggregateAveragePercent)
        assertFalse(present.concentrated)
    }

    @Test fun cannotFlagConcentrationWhenCoverageNotQualified() {
        val x = requireNotNull(CorePressureAnalysis.assess(activity(0.70), cpu(30.0)))
        assertFalse(x.concentrated)
    }
}
