package com.locutus5382.heimdall.recording

import android.content.Context
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.engine.duko.GameProfile
import java.util.UUID
import org.json.JSONArray

internal class GameProfileStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("game_profiles_v1",Context.MODE_PRIVATE)
    val tags = DukoSessionContextStore(app)
    private val hud = HudProfileStore(app)

    fun all(): List<Pair<String,GameProfile>> = prefs.all.mapNotNull { (id,value) ->
        val array = runCatching { JSONArray(value as String) }.getOrNull() ?: return@mapNotNull null
        if (array.length() != 12) return@mapNotNull null
        GameProfile.fromFields(List(array.length()) { array.optString(it) })?.let { id to it }
    }.sortedBy { it.second.name.lowercase() }

    fun save(id: String?, profile: GameProfile) {
        val clean = profile.normalized()
        require(all().none { it.first != id && it.second.name.equals(clean.name,true) })
        prefs.edit().putString(id ?: UUID.randomUUID().toString(),JSONArray(clean.fields()).toString()).apply()
    }

    fun remove(id: String) { prefs.edit().remove(id).apply() }
    fun capture() = hud.encodeAppearance(hud.read())

    fun use(profile: GameProfile, once: Boolean) {
        val state = RecorderStatusHub.state.value
        check(state is RecorderStatus.Idle || state is RecorderStatus.Finished)
        val appearance = profile.appearance?.let { requireNotNull(hud.decodeAppearance(it)) }
        tags.saveDraft(profile.tags,nextOnly=once)
        if (appearance != null) hud.save(appearance)
    }
}
