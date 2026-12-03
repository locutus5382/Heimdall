package com.locutus5382.heimdall.engine

/** Pixel coordinates for a WindowManager HUD and its independent unlock chip. */
data class HudPixelPoint(val x: Int, val y: Int)

/**
 * Android-independent screen placement. No sensor data, display assumptions
 * or reliance on a particular Odin resolution.
 */
object HudWindowPlacement {
    fun clamp(
        x: Int, y: Int,
        screenWidth: Int, screenHeight: Int,
        windowWidth: Int, windowHeight: Int,
    ): HudPixelPoint {
        val maxX = (screenWidth.coerceAtLeast(0) -
            windowWidth.coerceAtLeast(0)).coerceAtLeast(0)
        val maxY = (screenHeight.coerceAtLeast(0) -
            windowHeight.coerceAtLeast(0)).coerceAtLeast(0)
        return HudPixelPoint(x.coerceIn(0, maxX), y.coerceIn(0, maxY))
    }

    /** Snap to the closest horizontal screen edge; preserve vertical position. */
    fun snap(
        x: Int, y: Int,
        screenWidth: Int, screenHeight: Int,
        windowWidth: Int, windowHeight: Int,
        marginPx: Int,
    ): HudPixelPoint {
        val clamped = clamp(
            x, y, screenWidth, screenHeight, windowWidth, windowHeight
        )
        val maxX = (screenWidth.coerceAtLeast(0) -
            windowWidth.coerceAtLeast(0)).coerceAtLeast(0)
        val margin = marginPx.coerceAtLeast(0).coerceAtMost(maxX / 2)
        return HudPixelPoint(
            if (clamped.x <= maxX / 2) margin else maxX - margin,
            clamped.y
        )
    }

    /**
     * Place the always-touchable unlock chip outside the HUD where possible.
     * Prefer immediately below its right side; flip above near the bottom.
     */
    fun unlock(
        hudX: Int, hudY: Int, hudWidth: Int, hudHeight: Int,
        screenWidth: Int, screenHeight: Int,
        chipSize: Int, cornerInsetPx: Int,
    ): HudPixelPoint {
        val chip = chipSize.coerceAtLeast(1)
        val width = screenWidth.coerceAtLeast(0)
        val height = screenHeight.coerceAtLeast(0)
        val desiredX = hudX.toLong() + hudWidth.coerceAtLeast(0) -
            chip - cornerInsetPx.coerceAtLeast(0)
        val below = hudY.toLong() + hudHeight.coerceAtLeast(0)
        val desiredY = if (below + chip <= height) below
            else hudY.toLong() - chip
        return clamp(
            desiredX.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(),
            desiredY.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(),
            width, height, chip, chip
        )
    }
}
