package com.locutus5382.heimdall.engine

enum class GuideTopic(val title: String, val meaning: String, val example: String, val limit: String) {
    START("Getting started",
        "Use a repeatable scene. Save the game, emulator, resolution, driver, performance mode and fan profile before recording.",
        "Warm up first. Record the same route twice, then change one setting. Keep the sampling interval and charging state consistent.",
        "A matching game title alone cannot tell you whether the workload was the same."),
    CPU("CPU load and clocks",
        "Load measures how busy the processor was. Clock speed in MHz measures how fast a core ran. A cluster is a group of cores that can share a frequency policy.",
        "If total load is 35% but one core stays near 100%, inspect the busiest core over time. One busy thread can limit progress.",
        "These readings include other apps. A steady frequency ceiling alone cannot identify its cause."),
    GPU("GPU load and clocks",
        "GPU load describes how often the graphics processor was busy. Read it alongside clock speed and frame delivery.",
        "If GPU load stays high while FPS falls, repeat the scene at a lower rendering resolution. An improvement suggests graphics work matters.",
        "A frame cap, compilation or CPU stall can all leave the GPU waiting."),
    FPS("FPS and frame pacing",
        "Guest FPS counts frames reported by the emulator. Presented FPS describes frames delivered to the display layer. Frame pacing describes the spacing between frames.",
        "At 60 FPS the frame budget is about 16.7 ms. At 30 FPS it is 33.3 ms. A frame interval P95 of 24.1 ms exceeds the 60 FPS budget.",
        "A histogram loses event order. Overlapping session clocks cannot reveal when a slow frame occurred. A dash means no valid reading."),
    HEAT("Temperature and headroom",
        "CPU, GPU and battery temperatures come from different sensors. Thermal headroom is a device estimate of proximity to severe thermal throttling.",
        "On the Android headroom scale, a value approaching 1 indicates increasing pressure. Compare sustained temperature, clocks and FPS during the same workload.",
        "A hot sensor alone cannot establish throttling. Device policies and sensor locations vary."),
    POWER("Power and energy",
        "Watts measure the rate of energy use. Watt-hours measure energy consumed over time. Discharge readings reflect the whole device.",
        "An average draw of 8 W for 15 minutes uses 2 Wh. Compare power at similar FPS, brightness and scene complexity.",
        "Charging or bypass operation can make battery discharge a poor measure of device demand."),
    MEMORY("RAM and pressure",
        "Available RAM measures system capacity. PSS estimates process memory by dividing shared pages among processes. PSI tracks time lost to resource stalls.",
        "Compare hidden and expanded HUD modes in the same scene. Allow at least 45 seconds per mode with Memory & CPU enabled.",
        "A PSS difference includes other changes inside Heimdall. Low free memory alone does not establish a performance problem."),
    STATS("Statistics and graphs",
        "Minimum and maximum are the extremes. Mean is the arithmetic average. Median is the midpoint. P95 is the 95th percentile, near the upper end of the readings.",
        "For frame intervals, a high P95 can expose slow frames hidden by the mean. For FPS, low values indicate slow periods. Tap the chart title for reference lines.",
        "Zoom changes the view. Reference lines describe the selected analysis range. Averaged chart points can hide individual peaks."),
    COMPARE("Comparing runs",
        "Elapsed time aligns recordings by time since their selected starts. Normalized progress maps each run from 0% to 100%.",
        "Use elapsed time for identical routes. Use progress to examine the shape of runs with different lengths. Check the baseline A before reading differences.",
        "Normalized positions can represent different scenes. Imported summaries still describe their whole session."),
    QUALITY("Data quality",
        "Coverage describes how much of a window has valid evidence. Missing sensors, interruptions or a source change can leave gaps.",
        "If readings disappear after switching apps, check the selected foreground target and frame monitoring diagnostics before interpreting the gap.",
        "A missing reading is never a measured zero. Treat sparse coverage and unequal windows with caution.")
}

fun guideSearch(query: String): List<GuideTopic> {
    val words = query.trim().split(Regex("\\s+"))
    return GuideTopic.entries.filter { topic ->
        val text = listOf(topic.title,topic.meaning,topic.example,topic.limit).joinToString(" ")
        words.all { text.contains(it,ignoreCase=true) }
    }
}

fun panChart(start: Float, zoom: Int, gestureFraction: Float): Float {
    val span = 1f / zoom.coerceIn(1,8)
    val origin = start.takeIf { it.isFinite() } ?: 0f
    return (origin - (gestureFraction.takeIf { it.isFinite() } ?: 0f) * span).coerceIn(0f,1f-span)
}
