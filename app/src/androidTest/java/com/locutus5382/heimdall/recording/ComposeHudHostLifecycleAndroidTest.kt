package com.locutus5382.heimdall.recording

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewTreeLifecycleOwner
import androidx.lifecycle.ViewTreeViewModelStoreOwner
import androidx.savedstate.ViewTreeSavedStateRegistryOwner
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
            val lifecycleOwner = ViewTreeLifecycleOwner.get(host.view)
            assertNotNull(lifecycleOwner)
            assertSame(lifecycleOwner, ViewTreeViewModelStoreOwner.get(host.view))
            assertSame(lifecycleOwner, ViewTreeSavedStateRegistryOwner.get(host.view))
            assertEquals(Lifecycle.State.CREATED, lifecycleOwner!!.lifecycle.currentState)
            host.attached()
            assertEquals(Lifecycle.State.RESUMED, lifecycleOwner.lifecycle.currentState)
            host.attached() // double attach is harmless
            host.dispose()
            assertEquals(Lifecycle.State.DESTROYED, lifecycleOwner.lifecycle.currentState)
            host.dispose() // second cleanup is harmless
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
