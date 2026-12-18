package com.locutus5382.heimdall.engine.duko

import com.locutus5382.heimdall.engine.*
import org.junit.Assert.*
import org.junit.Test

class RecordingTagsTest {
    @Test fun noGameIsAValidProfile() {
        val tags = DukoSessionContext(emulator="Eden",graphicsDriver="TurnipZ v0.5.0",tuningTool="PULSE")
        val profile = GameProfile("Quiet",tags)
        val restored = requireNotNull(GameProfile.fromFields(profile.fields()))
        assertEquals("",restored.tags.game)
        assertEquals("Eden · TurnipZ v0.5.0 · PULSE",restored.tags.setupLabel())
    }
    @Test fun customAndStockDoNotInheritAnOldPreset() {
        val a = DukoSessionContext(clusterTuneEnabled=true,clusterTuneProfile="Eco")
        val b = TagField.TUNING.applyTo(a,"Stock")
        assertEquals(false,b.clusterTuneEnabled)
        assertEquals("Unknown",b.clusterTuneProfile)
        assertNull(TagField.TUNING.applyTo(a,"PULSE").clusterTuneEnabled)
        assertEquals("Custom driver",TagField.DRIVER.applyTo(a," Custom\ndriver  ").graphicsDriver)
        assertEquals("Eco",a.clusterTuneProfile)
    }
    @Test fun distinctCardAndVerticalGeometry() {
        val profile = HudProfile(layout=HudLayout.CARD)
        val fields = HudMetric.entries.take(6)
        val card = HudPrecisionFit.plan(profile,fields,900,520,1f)
        assertEquals(2,card.columns)
        assertEquals(3,card.rows)
        val vertical = HudPrecisionFit.plan(profile.copy(layout=HudLayout.SPINE),fields,900,520,1f)
        assertEquals(1,vertical.columns)
        assertTrue(vertical.table)
    }
}
