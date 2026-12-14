package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudObsidianOpacityTest {
    @Test fun opaqueWindowPreservesPreference() {
        assertEquals(.85f, hudPanelPaintAlpha(.85f, 1f), .0001f)
        assertEquals(0f, hudPanelPaintAlpha(0f, 1f), .0001f)
    }
    @Test fun lockedBackdropCompensatesButCannotExceedPlatformAlpha() {
        val window = hudWindowAlpha(true, .8f)
        assertEquals(.60f, hudPanelPaintAlpha(.60f, window) * window, .0001f)
        assertEquals(window, hudPanelPaintAlpha(.85f, window) * window, .0001f)
        assertEquals(.79f, window, .0001f)
        assertEquals(0f, hudPanelPaintAlpha(.85f, 0f), .0001f)
    }
}
