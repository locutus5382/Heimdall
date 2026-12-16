package com.locutus5382.heimdall.engine

/** One instance per recording. Unknown observations never imply a game switch. */
class GameTracking(private val followAll: Boolean, preferred: String?, private val own: String) {
    var target = preferred?.takeIf { !followAll && FrameEvidenceValidator.validPackage(it) && it != own }
        private set
    private var seen = false
    private var away = false
    data class Decision(val reading: FrameEvidence?, val waiting: Boolean, val marker: String?)

    fun accept(raw: FrameEvidence?, verifiedForeground: String?): Decision {
        val candidate = raw?.takeUnless { it.app == own }
        if (followAll) return Decision(candidate, false, null)
        val foreground = verifiedForeground?.takeIf(FrameEvidenceValidator::validPackage)
        if (target == null && candidate != null && (foreground == null || candidate.app == foreground) &&
            candidate.app !in utilities &&
            !candidate.app.startsWith("com.android.") && !candidate.app.contains("launcher",true)) {
            target = candidate.app
        }
        val game = target ?: return Decision(null, candidate != null, null)
        var marker: String? = null
        // A tuned package alone is not evidence that an app moved to the foreground.
        if (foreground != null) {
            if (foreground == game) {
                if (away) marker = "Game back in foreground"
                seen = true
                away = false
            } else if (seen && !away) {
                marker = "Game left foreground"
                away = true
            }
        }
        val other = foreground != null && foreground != game ||
            candidate != null && candidate.app != game
        val waiting = other || away
        return Decision(candidate?.takeUnless { waiting }, waiting, marker)
    }

    private companion object {
        val utilities = setOf("com.kei.pulse", "com.google.android.apps.nexuslauncher")
    }
}

object RecordingLimit {
    val choices = listOf(0, 5, 10, 15, 30, 60)
    fun remaining(minutes: Int, started: Long?, now: Long): Long? {
        if (minutes !in choices || minutes == 0 || started == null || started < 0 || now < started) return null
        return (minutes * 60_000L - (now - started)).coerceAtLeast(0)
    }
}
