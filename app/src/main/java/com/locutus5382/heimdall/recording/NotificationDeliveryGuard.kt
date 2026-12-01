package com.locutus5382.heimdall.recording

import kotlinx.coroutines.CancellationException

/**
 * Synchronous, non-critical Android notification delivery.
 *
 * A vendor or permission-related RuntimeException must not abort the
 * recorder's canonical status observer. Cancellation is not a notification
 * failure and must always propagate.
 */
internal fun deliverNotificationSafely(
    deliver: () -> Unit,
    report: (RuntimeException) -> Unit,
): Boolean {
    return try {
        deliver()
        true
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: RuntimeException) {
        // Diagnostic logging can also fail; keep the recording path alive.
        try { report(failure) } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: RuntimeException) { }
        false
    }
}
