package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class GameProfileTest {
    private val tags = DukoSessionContext("Game 1","Eden","Turnip","Normal","Smart",
        "Balanced",true,"Tool","a, b | c\nIce ❄")

    @Test fun profileSnapshotKeepsAllFieldsAndTriState() {
        for (flag in listOf(true,false,null)) {
            val p = GameProfile("Quiet",tags.copy(clusterTuneEnabled=flag),"{\"text\":1}")
            assertEquals(p,GameProfile.fromFields(p.fields()))
        }
    }
    @Test fun malformedOrUnknownProfilesAreSkipped() {
        val fields = GameProfile("Demo",tags).fields()
        for ((i,v) in mapOf(0 to "2",1 to " ",2 to "",3 to " ",8 to "yes")) {
            assertNull(GameProfile.fromFields(fields.toMutableList().apply { set(i,v) }))
        }
        assertNull(GameProfile.fromFields(fields.dropLast(1)))
    }
    @Test fun recordingCopyDoesNotChangeHistory() {
        val old = tags.copy(origin=MeasurementOrigin.UNKNOWN)
        val new = GameProfile(" Test ",old).normalized()
        assertEquals(MeasurementOrigin.USER_DECLARED,new.tags.origin)
        assertEquals(MeasurementOrigin.UNKNOWN,old.origin)
        assertEquals("Test",new.name)
        assertNull(GameProfile.fromFields(new.fields())!!.appearance)
    }
    @Test fun historyMatchesExactTitlesAcrossRuntimes() {
        assertTrue(sameGame(" Game 1","GAME 1 "))
        assertFalse(sameGame("Game 1","Game 10"))
        assertFalse(sameGame("",""))
    }
}
