package com.locutus5382.heimdall.engine

/** Pixel coordinates for a WindowManager HUD and its independent unlock chip. */
data class HudPixelPoint(val x: Int, val y: Int)

/**
 * Android-independent screen placement. No sensor data, display assumptions
 * or reliance on a particular Odin resolution.
 */
enum class HudAnchor(val title: String) {
    FREE("Free drag"), TOP_LEFT("Top left"), TOP_CENTER("Top center"), TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"), BOTTOM_CENTER("Bottom center"), BOTTOM_RIGHT("Bottom right");
    companion object {
        fun from(raw: String?): HudAnchor = entries.firstOrNull { it.name == raw } ?: FREE
    }
}

object HudWindowPlacement {
    fun anchored(anchor: HudAnchor, screenWidth: Int, screenHeight: Int,
        windowWidth: Int, windowHeight: Int, margin: Int): HudPixelPoint? {
        if (anchor == HudAnchor.FREE) return null
        val maxX = (screenWidth.coerceAtLeast(0) - windowWidth.coerceAtLeast(0)).coerceAtLeast(0)
        val maxY = (screenHeight.coerceAtLeast(0) - windowHeight.coerceAtLeast(0)).coerceAtLeast(0)
        val mx = margin.coerceIn(0, maxX / 2)
        val my = margin.coerceIn(0, maxY / 2)
        val x = when (anchor) {
            HudAnchor.TOP_LEFT, HudAnchor.BOTTOM_LEFT -> mx
            HudAnchor.TOP_RIGHT, HudAnchor.BOTTOM_RIGHT -> maxX - mx
            else -> maxX / 2
        }
        val y = if (anchor.name.startsWith("TOP")) my else maxY - my
        return HudPixelPoint(x, y)
    }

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
     * Keep the padlock beside the status row. Fall back below or above a full-width HUD.
     */
    fun unlock(
        hudX: Int, hudY: Int, hudWidth: Int, hudHeight: Int,
        screenWidth: Int, screenHeight: Int,
        chipSize: Int, cornerInsetPx: Int,
    ): HudPixelPoint {
        val chip = chipSize.coerceAtLeast(1)
        val width = screenWidth.coerceAtLeast(0)
        val height = screenHeight.coerceAtLeast(0)
        val right = hudX.toLong() + hudWidth.coerceAtLeast(0)
        if (right >= 0L && right + chip <= width)
            return clamp(right.toInt(), hudY, width, height, chip, chip)
        if (hudX >= chip && hudX <= width)
            return clamp(hudX - chip, hudY, width, height, chip, chip)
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
