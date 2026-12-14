package com.locutus5382.heimdall.engine.duko

data class PolicyClockTraces(val policyId: String, val current: TimedSignalSummary,
    val ceiling: TimedSignalSummary, val hardware: TimedSignalSummary)

/** Bounded chart evidence from stored per-policy readings; no new sensor reads. */
class PolicyClockTraceAccumulator(private val window: DukoWindow, private val cadence: Long) {
    private class Policy(val current: TimedSignalAccumulator, val ceiling: TimedSignalAccumulator,
        val hardware: TimedSignalAccumulator)
    private val policies = linkedMapOf<String, Policy>()
    private val idPattern = Regex("policy[0-9]+")
    fun accept(t: Long, current: Map<String, Long>, ceiling: Map<String, Long>, hardware: Map<String, Long>) {
        if (t !in window.startMs..window.endMs) return
        // At most 16 hardware policies, even if a corrupt imported row invents more.
        for (map in listOf(current, ceiling, hardware)) {
            for (id in map.keys) {
                if (policies.size >= 16) break
                if (idPattern.matches(id) && id !in policies) {
                    fun trace(label: String) = TimedSignalAccumulator(label, "MHz", window, expectedCadenceMs = cadence)
                    policies[id] = Policy(trace("CURRENT"), trace("PERMITTED MAX"), trace("HARDWARE MAX"))
                }
            }
        }
        fun valid(value: Long?) = value?.takeIf { it in 1L..10_000L }?.toDouble()
        policies.forEach { (id, p) ->
            p.current.accept(t, valid(current[id]))
            p.ceiling.accept(t, valid(ceiling[id]))
            p.hardware.accept(t, valid(hardware[id]))
        }
    }
    fun result(): List<PolicyClockTraces> = policies.entries.sortedBy { it.key.removePrefix("policy").toIntOrNull() ?: Int.MAX_VALUE }
        .map { (id, p) -> PolicyClockTraces(id, p.current.result(), p.ceiling.result(), p.hardware.result()) }
        .filter { it.current.samples + it.ceiling.samples + it.hardware.samples > 0 }
}
