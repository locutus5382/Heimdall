package com.locutus5382.heimdall.engine.duko

/** A local test setup. No recording IDs, access grants or hardware commands. */
data class GameProfile(
    val name: String,
    val tags: DukoSessionContext,
    val appearance: String? = null,
) {
    fun normalized(): GameProfile {
        val clean = tags.sanitized().copy(origin = MeasurementOrigin.USER_DECLARED)
        val title = name.trim().take(64).trim()
        require(title.isNotEmpty() && clean.game.isNotEmpty() && clean.emulator.isNotEmpty())
        return copy(name = title,tags = clean,appearance = appearance?.takeIf { it.isNotBlank() })
    }

    /** Fixed, versioned string fields keep punctuation and multiline notes intact. */
    fun fields(): List<String> {
        val p = normalized()
        return with(p.tags) { listOf("1",p.name,game,emulator,graphicsDriver,performanceMode,fanProfile,
            clusterTuneProfile,clusterTuneEnabled?.toString() ?: "?",tuningTool,notes,p.appearance.orEmpty()) }
    }

    companion object {
        fun fromFields(f: List<String>): GameProfile? {
            if (f.size != 12 || f[0] != "1" || f[8] !in listOf("true","false","?")) return null
            return runCatching {
                GameProfile(f[1],DukoSessionContext(game=f[2],emulator=f[3],graphicsDriver=f[4],
                    performanceMode=f[5],fanProfile=f[6],clusterTuneProfile=f[7],
                    clusterTuneEnabled=f[8].toBooleanStrictOrNull(),tuningTool=f[9],notes=f[10]),f[11]).normalized()
            }.getOrNull()
        }
    }
}

fun sameGame(a: String,b: String) = a.isNotBlank() && a.trim().equals(b.trim(),ignoreCase=true)
