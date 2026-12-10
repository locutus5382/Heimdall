package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class GamingRuntimeTest {
    @Test fun explicitRuntimeLabelsAndVersionsAreRecognized() {
        assertEquals(GamingRuntime.EDEN, GamingRuntime.fromDeclared("Eden (Nightly)"))
        assertEquals(GamingRuntime.EDEN, GamingRuntime.fromDeclared("Eden Duo"))
        assertEquals(GamingRuntime.PEANUTS_NATIVE, GamingRuntime.fromDeclared(" peanuts native 0.1.11 "))
        assertEquals(GamingRuntime.ANDROID_NATIVE, GamingRuntime.fromDeclared("Native Android"))
        assertEquals(GamingRuntime.UNKNOWN, GamingRuntime.fromDeclared(""))
        assertEquals(GamingRuntime.OTHER, GamingRuntime.fromDeclared("Edenlike"))
        assertEquals(GamingRuntime.OTHER, GamingRuntime.fromDeclared("Dolphin"))
        assertEquals(GamingRuntime.ARMSX2, GamingRuntime.fromDeclared("ARMSX2 Nightly"))
        assertEquals(GamingRuntime.ARMSX3, GamingRuntime.fromDeclared("ARMSX3 v1"))
        assertEquals(GamingRuntime.XENDROID_PLUS, GamingRuntime.fromDeclared("Xendroid+ 0.5.1"))
        assertEquals(GamingRuntime.XENDROID_PLUS, GamingRuntime.fromDeclared("Xendroid-Plus"))
        assertEquals(GamingRuntime.XENDROID, GamingRuntime.fromDeclared("Xendroid"))
        assertTrue(GamingRuntime.differentKnownFamilies("ARMSX2", "ARMSX3"))
        assertTrue(GamingRuntime.differentKnownFamilies("ARMSX3", "Xendroid Plus"))
        assertTrue(GamingRuntime.differentKnownFamilies("Xendroid", "Xendroid Plus"))
        assertFalse(GamingRuntime.differentKnownFamilies("Xendroid+", "Xendroid Plus"))
        assertTrue(GamingRuntime.differentKnownFamilies("Eden", "Peanuts Native"))
        assertFalse(GamingRuntime.differentKnownFamilies("Eden", "Eden Nightly"))
        assertFalse(GamingRuntime.differentKnownFamilies("Eden", ""))
        assertFalse(GamingRuntime.differentKnownFamilies("Eden", "Custom"))
    }
}
