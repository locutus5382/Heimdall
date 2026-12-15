// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.recording

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * One UI attachment owns exactly one Compose composition.
 *
 * The recorder remains independent of this view, and WindowManager retains
 * ownership until its confirmed removal. The outer HUD controller is the
 * sole party allowed to dispose this host after removal/rollback.
 *
 * This replacement uses standard AndroidX ViewTree ownership APIs with a
 * dedicated, explicit attachment lifetime rather than making the Compose
 * view itself act as a lifecycle owner. Licensing/provenance of the entire
 * existing HUD remains a separate release-review gate.
 */
internal class ComposeHudHost(context: Context) : GameplayHudHost {
    private val attachment = HudViewAttachment()

    override val view = ComposeView(context).also { attachment.installOwners(it) }

    fun setContent(ui: @Composable () -> Unit) {
        attachment.requireUsable()
        view.setContent(ui)
    }

    /** Called only once WindowManager has accepted and attached this view. */
    override fun attached() = attachment.activate()

    /** Called only after window removal is confirmed; safe to repeat. */
    override fun dispose() {
        if (attachment.terminated) return
        try {
            view.disposeComposition()
        } finally {
            // Even a failed composition cleanup must retire its scoped owners.
            attachment.terminate()
        }
    }
}

/**
 * Owners are a resource associated with *one* WindowManager insertion, not
 * with the recorder service and not with the lifetime of the app process.
 *
 * The state machine prevents accidentally reviving a destroyed composition
 * while leaving the attachment/detachment failure logic in ComposeHudOverlay.
 */
private class HudViewAttachment : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private enum class Phase { PREPARED, VISIBLE, RELEASED }

    private val lifecycleMachine = LifecycleRegistry(this)
    private val scopedModels = ViewModelStore()
    private val savedStateMachine = SavedStateRegistryController.create(this)
    private var phase = Phase.PREPARED

    override val lifecycle: Lifecycle get() = lifecycleMachine
    override val viewModelStore: ViewModelStore get() = scopedModels
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateMachine.savedStateRegistry

    init {
        // Establish an owner in CREATED so ComposeView can receive content
        // before WindowManager.addView and resume after successful attachment.
        lifecycleMachine.currentState = Lifecycle.State.INITIALIZED
        savedStateMachine.performRestore(null)
        lifecycleMachine.currentState = Lifecycle.State.CREATED
    }

    fun installOwners(target: View) {
        check(phase == Phase.PREPARED) { "HUD attachment already activated or released" }
        target.setViewTreeLifecycleOwner(this)
        target.setViewTreeViewModelStoreOwner(this)
        target.setViewTreeSavedStateRegistryOwner(this)
    }

    fun requireUsable() {
        check(phase != Phase.RELEASED) { "HUD attachment was already disposed" }
    }

    fun activate() {
        when (phase) {
            Phase.PREPARED -> {
                lifecycleMachine.currentState = Lifecycle.State.RESUMED
                phase = Phase.VISIBLE
            }
            Phase.VISIBLE -> Unit
            Phase.RELEASED -> error("Disposed HUD must not be reattached")
        }
    }

    val terminated: Boolean get() = phase == Phase.RELEASED

    fun terminate() {
        if (phase == Phase.RELEASED) return
        phase = Phase.RELEASED
        try {
            lifecycleMachine.currentState = Lifecycle.State.DESTROYED
        } finally {
            scopedModels.clear()
        }
    }
}
