package com.locutus5382.heimdall.engine

/** Pure overlay policy. Recorder state is deliberately NOT a visibility input:
 * the HUD must be available in READY state before START and after STOP.
 */
object HudVisibilityGate {
    enum class Reason {
        ENABLED, DISABLED, PERMISSION_REQUIRED, APP_FOREGROUND, WINDOW_DETACH_PENDING
    }
    data class Decision(val show: Boolean, val reason: Reason)

    fun resolve(
        requested: Boolean,
        overlayPermission: Boolean,
        appForeground: Boolean,
        detachPending: Boolean,
    ): Decision = when {
        !requested -> Decision(false, Reason.DISABLED)
        !overlayPermission -> Decision(false, Reason.PERMISSION_REQUIRED)
        appForeground -> Decision(false, Reason.APP_FOREGROUND)
        detachPending -> Decision(false, Reason.WINDOW_DETACH_PENDING)
        else -> Decision(true, Reason.ENABLED)
    }
}
