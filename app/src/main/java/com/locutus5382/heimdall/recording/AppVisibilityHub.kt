package com.locutus5382.heimdall.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Same-process Activity visibility, not Usage Access and never a game watcher.
 * The HUD is only offered while the app is backgrounded; the recorder state
 * never changes when this value changes.
 */
object AppVisibilityHub {
    private val mutable = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = mutable
    fun setVisible(value: Boolean) { mutable.value = value }
}
