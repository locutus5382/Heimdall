package com.locutus5382.heimdall.engine

/**
 * HUD convenience view derived from the exact per-core load sample already
 * taken by the recorder. Not a game-thread measurement or another sampler.
 * Never substitute zero for missing, stale or invalid core readings.
 */
fun DeviceSample.busiestObservedCore(): Pair<Int, Double>? =
    cpuCoreLoadPercent.entries.asSequence()
        .filter { (id, value) ->
            id in 0..127 && value.isFinite() && value in 0.0..100.0
        }
        .maxWithOrNull(compareBy<Map.Entry<Int, Double>> { it.value }
            .thenBy { -it.key })
        ?.let { it.key to it.value }
