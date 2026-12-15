package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudWindowPlacementTest {
    @Test fun clampNeverLosesHudOutsideScreenEdges() {
        assertEquals(HudPixelPoint(0, 0),
            HudWindowPlacement.clamp(-90, -100, 800, 450, 300, 120))
        assertEquals(HudPixelPoint(500, 330),
            HudWindowPlacement.clamp(900, 600, 800, 450, 300, 120))
        assertEquals(HudPixelPoint(0, 0),
            HudWindowPlacement.clamp(20, 20, 240, 100, 300, 120))
    }

    @Test fun snapChoosesNearestSideAndPreservesClampedHeight() {
        assertEquals(HudPixelPoint(10, 170),
            HudWindowPlacement.snap(30, 170, 800, 450, 300, 120, 10))
        assertEquals(HudPixelPoint(490, 170),
            HudWindowPlacement.snap(470, 170, 800, 450, 300, 120, 10))
        assertEquals(HudPixelPoint(0, 0),
            HudWindowPlacement.snap(50, -20, 300, 120, 300, 120, 10))
    }

    @Test fun unlockPadlockFollowsTheStatusRowOnEitherSide() {
        assertEquals(HudPixelPoint(272, 100),
            HudWindowPlacement.unlock(20, 100, 252, 100, 800, 500, 32, 1))
        assertEquals(HudPixelPoint(516, 100),
            HudWindowPlacement.unlock(548, 100, 252, 100, 800, 500, 32, 1))
    }

    @Test fun unlockChipFlipsAboveWhenNeitherSideFits() {
        assertEquals(HudPixelPoint(222, 200),
            HudWindowPlacement.unlock(20, 100, 252, 100, 280, 500, 48, 2))
        assertEquals(HudPixelPoint(222, 332),
            HudWindowPlacement.unlock(20, 380, 252, 90, 280, 500, 48, 2))
    }

    @Test fun unlockChipRemainsInsideTinyScreens() {
        assertEquals(HudPixelPoint(0, 0),
            HudWindowPlacement.unlock(0, 0, 320, 130, 32, 32, 48, 2))
    }
}
