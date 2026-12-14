package com.locutus5382.heimdall.recording

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** No SYSTEM_ALERT_WINDOW needed: test the owner tree and idempotent lifetime. */
@RunWith(AndroidJUnit4::class)
class ComposeHudHostLifecycleAndroidTest {
    @Test fun viewTreeOwnersFollowOneAttachmentLifetime() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val host = ComposeHudHost(instrumentation.targetContext)
            val lifecycleOwner = host.view.findViewTreeLifecycleOwner()
            assertNotNull(lifecycleOwner)
            assertSame(lifecycleOwner, host.view.findViewTreeViewModelStoreOwner())
            assertSame(lifecycleOwner, host.view.findViewTreeSavedStateRegistryOwner())
            assertEquals(Lifecycle.State.CREATED, lifecycleOwner!!.lifecycle.currentState)
            host.attached()
            assertEquals(Lifecycle.State.RESUMED, lifecycleOwner.lifecycle.currentState)
            host.attached() // double attach is harmless
            host.dispose()
            assertEquals(Lifecycle.State.DESTROYED, lifecycleOwner.lifecycle.currentState)
            host.dispose() // second cleanup is harmless
        }
    }

    @Test fun newAttachmentHasIndependentOwners() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val first = ComposeHudHost(context)
            val second = ComposeHudHost(context)
            try {
                first.attached()
                val firstOwner = first.view.findViewTreeLifecycleOwner()!!
                val secondOwner = second.view.findViewTreeLifecycleOwner()!!
                assertTrue(firstOwner !== secondOwner)
                first.dispose()
                assertEquals(Lifecycle.State.DESTROYED, firstOwner.lifecycle.currentState)
                assertEquals(Lifecycle.State.CREATED, secondOwner.lifecycle.currentState)
                second.attached()
                assertEquals(Lifecycle.State.RESUMED, secondOwner.lifecycle.currentState)
            } finally {
                first.dispose()
                second.dispose()
            }
        }
    }

    @Test fun disposedOwnerCannotReceiveContentOrBeResumed() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val host = ComposeHudHost(instrumentation.targetContext)
            host.dispose() // legitimate rollback before ever attaching
            assertTrue(runCatching { host.setContent { } }.isFailure)
            assertTrue(runCatching { host.attached() }.isFailure)
        }
    }
}
