package com.locutus5382.heimdall.recording

import com.locutus5382.heimdall.engine.HudWindowTruth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Process-local presentation state; the Compose overlay alone publishes it.
 * No polling, second sampler, persistence, or synthetic attachment flags.
 */
internal object HudWindowStatusHub {
    private val mutable = MutableStateFlow(
        HudWindowTruth.resolve(false, false, true, false, false, false)
    )
    val state: StateFlow<HudWindowTruth> = mutable

    fun publish(value: HudWindowTruth) {
        mutable.value = value
    }
}
