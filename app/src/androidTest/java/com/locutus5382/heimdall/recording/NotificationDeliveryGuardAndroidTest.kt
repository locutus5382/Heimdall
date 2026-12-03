package com.locutus5382.heimdall.recording

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationDeliveryGuardAndroidTest {
    @Test fun rejectedNotificationDoesNotBreakLaterRecorderUpdates() {
        var delivered = 0
        var diagnostics = 0
        assertFalse(deliverNotificationSafely(
            deliver = { throw SecurityException("notifications restricted") },
            report = { diagnostics++ }
        ))
        assertTrue(deliverNotificationSafely(
            deliver = { delivered++ },
            report = { diagnostics++ }
        ))
        assertEquals(1, diagnostics)
        assertEquals(1, delivered)
    }

    @Test fun brokenDiagnosticLoggerCannotCrashServiceStatusCollector() {
        assertFalse(deliverNotificationSafely(
            deliver = { throw IllegalStateException("vendor notification failure") },
            report = { throw IllegalArgumentException("log unavailable") }
        ))
    }

    @Test fun coroutineCancellationIsNeverTreatedAsNotificationFailure() {
        var reported = false
        try {
            deliverNotificationSafely(
                deliver = { throw CancellationException("service destroyed") },
                report = { reported = true }
            )
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertFalse(reported)
        }
    }
}
