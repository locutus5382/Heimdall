package com.locutus5382.heimdall.engine

/**
 * HUD window truth is independent of the enabled preference. It is impossible
 * to claim a visible overlay when permission is denied, Heimdall is foreground,
 * a detach is unresolved, or the actual window is missing or hidden.
 *
 * Pure Kotlin so these invariants can be tested without WindowManager.
 */
data class HudWindowTruth(
    val requested: Boolean,
    val attached: Boolean,
    val visible: Boolean,
    val detachPending: Boolean,
    val reason: String,
) {
    companion object {
        fun resolve(
            requested: Boolean,
            overlayPermission: Boolean,
            appForeground: Boolean,
            detachPending: Boolean,
            windowAttached: Boolean,
            windowVisible: Boolean,
        ): HudWindowTruth {
            val policy = HudVisibilityGate.resolve(
                requested, overlayPermission, appForeground, detachPending
            )
            val reason = when {
                !policy.show -> policy.reason.name
                !windowAttached -> "NOT_ATTACHED"
                !windowVisible -> "VIEW_HIDDEN"
                else -> "VISIBLE"
            }
            return HudWindowTruth(
                requested = requested,
                attached = windowAttached,
                visible = reason == "VISIBLE",
                detachPending = detachPending,
                reason = reason,
            )
        }
    }
}
