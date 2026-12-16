package com.locutus5382.heimdall.recording

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.GameProfile
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Give every preferences file a unique test namespace, including the draft and HUD. */
internal class IsolatedProfileContext : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
    private val prefix = "profile_test_" + java.util.UUID.randomUUID() + "_"
    private val files = mutableSetOf<String>()
    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        files.add(prefix+name)
        return baseContext.getSharedPreferences(prefix+name,mode)
    }
    fun cleanUp() { files.forEach { baseContext.deleteSharedPreferences(it) } }
}

@RunWith(AndroidJUnit4::class)
class GameProfileAndroidTest {
    private val app = IsolatedProfileContext()
    @After fun reset() = app.cleanUp()

    @Test fun restoreAppearanceAndKeepCurrentTouchLock() {
        val profiles = GameProfileStore(app)
        val hud = HudProfileStore(app)
        hud.save(hud.read().copy(locked=false,opacity=.55f))
        val profile = GameProfile("Quiet",DukoSessionContext(game="Demo",emulator="Eden"),profiles.capture())
        profiles.save(null,profile)
        hud.save(hud.read().copy(locked=true,opacity=.85f))
        val (id,saved) = GameProfileStore(app).all().single()
        assertEquals(profile,saved)
        profiles.use(saved,true)
        assertTrue(profiles.tags.isNextOnly())
        assertEquals("Demo",profiles.tags.readDraft().game)
        assertTrue(hud.read().locked)
        assertEquals(.55f,hud.read().opacity,.001f)
        profiles.remove(id)
        assertTrue(profiles.all().isEmpty())
        assertEquals("Demo",profiles.tags.readDraft().game)
        profiles.tags.clearDraft()
        assertTrue(profiles.tags.readDraft().game.isEmpty())
    }
}
