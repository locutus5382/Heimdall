package com.locutus5382.heimdall.engine.duko

/** Descriptions supplied by the player. These never select an FPS provider. */
enum class TagField(val title: String, val presets: List<String>) {
    EMULATOR("Emulator", listOf("Eden", "Peanuts Native", "Xendroid+", "Dolphin", "NetherSX2",
        "AetherSX2", "PPSSPP", "RetroArch", "Azahar", "Cemu", "Winlator", "GameHub", "Native Android")),
    DRIVER("Driver", listOf("System driver", "Mesa Turnip", "Qualcomm Adreno", "StevenMXZ",
        "Balemuni Aurora Apex V2", "TurnipZ v0.5.0", "StevenMXZ Turnip v39",
        "Purple Turnip T31v2 Toasted", "K11MCH1 Turnip 26.0.0 R8", "Banners Turnip v27.0.0-20261217-r3")),
    TUNING("Tuning", listOf("Stock", "ClusterTune", "PULSE", "ClusterTune + PULSE")),
    GAME("Game", emptyList());

    fun value(t: DukoSessionContext) = when (this) {
        EMULATOR -> t.emulator
        DRIVER -> t.graphicsDriver
        TUNING -> t.tuningTool
        GAME -> t.game
    }

    fun applyTo(t: DukoSessionContext, raw: String): DukoSessionContext {
        val v = raw.replace(Regex("[\\p{Cc}\\s]+"), " ").trim().take(if (this == TUNING) 80 else 120)
            .dropLastWhile { it.isHighSurrogate() }
        return when (this) {
            EMULATOR -> t.copy(emulator = v)
            DRIVER -> t.copy(graphicsDriver = v)
            TUNING -> {
                val ct = when (v) {
                    "ClusterTune", "ClusterTune + PULSE" -> true
                    "Stock" -> false
                    else -> null
                }
                t.copy(tuningTool = v, clusterTuneEnabled = ct,
                    clusterTuneProfile = if (ct == true && t.clusterTuneEnabled == true)
                        t.clusterTuneProfile else "Unknown")
            }
            GAME -> t.copy(game = v)
        }.copy(origin = MeasurementOrigin.USER_DECLARED).sanitized()
    }
}

fun DukoSessionContext.setupLabel() = listOf(game, emulator, graphicsDriver, tuningTool)
    .filter(String::isNotBlank).joinToString(" · ")
