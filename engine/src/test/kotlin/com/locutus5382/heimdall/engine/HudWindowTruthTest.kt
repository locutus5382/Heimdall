package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudWindowTruthTest {
    @Test fun enabledPreferenceIsNotProofOfAttachment() {
        val state = HudWindowTruth.resolve(true, true, false, false, false, false)
        assertTrue(state.requested)
        assertFalse(state.attached)
        assertFalse(state.visible)
        assertEquals("NOT_ATTACHED", state.reason)
    }

    @Test fun foregroundAndPermissionSuppressEvenAttachedWindow() {
        val foreground = HudWindowTruth.resolve(true, true, true, false, true, true)
        assertTrue(foreground.attached)
        assertFalse(foreground.visible)
        assertEquals("APP_FOREGROUND", foreground.reason)

        val denied = HudWindowTruth.resolve(true, false, false, false, true, true)
        assertFalse(denied.visible)
        assertEquals("PERMISSION_REQUIRED", denied.reason)
    }

    @Test fun pendingDetachmentAndHiddenViewAreNeverVisible() {
        val removing = HudWindowTruth.resolve(true, true, false, true, true, true)
        assertFalse(removing.visible)
        assertTrue(removing.detachPending)
        assertEquals("WINDOW_DETACH_PENDING", removing.reason)

        val hidden = HudWindowTruth.resolve(true, true, false, false, true, false)
        assertFalse(hidden.visible)
        assertEquals("VIEW_HIDDEN", hidden.reason)
    }

    @Test fun onlyAnAttachedShownAllowedWindowIsVisible() {
        val state = HudWindowTruth.resolve(true, true, false, false, true, true)
        assertTrue(state.requested)
        assertTrue(state.attached)
        assertTrue(state.visible)
        assertEquals("VISIBLE", state.reason)
    }
}
