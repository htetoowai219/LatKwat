package me.htetoowai.latkwat.core

import kotlin.math.atan2
import kotlin.math.max

/** Five cardinal flick gestures on a 12-key Japanese flick keycap. */
enum class FlickDirection {
    CENTER,
    LEFT,
    UP,
    RIGHT,
    DOWN,
}

/** Directional character mapping for a single 12-key flick keycap. */
data class FlickSpec(
    val center: String,
    val left: String,
    val up: String,
    val right: String,
    val down: String,
) {
    /** Returns the mapped character or string for [direction]. */
    fun textFor(direction: FlickDirection): String = when (direction) {
        FlickDirection.CENTER -> center
        FlickDirection.LEFT -> left
        FlickDirection.UP -> up
        FlickDirection.RIGHT -> right
        FlickDirection.DOWN -> down
    }
}

/** Pure-Kotlin detector resolving pointer deltas against a 26dp deadzone and 45-degree quadrants. */
object FlickGestureDetector {
    const val DEADZONE_DP: Float = 26f

    /**
     * Resolves pointer displacement ([dxPx], [dyPx]) into a [FlickDirection].
     *
     * Distances `<= 26dp * density` remain [FlickDirection.CENTER], so dragging outside and
     * returning inside the deadzone before release cleanly restores [FlickDirection.CENTER].
     */
    fun resolveDirection(dxPx: Float, dyPx: Float, density: Float): FlickDirection {
        val safeDensity = density.coerceAtLeast(0f)
        val deadzonePx = DEADZONE_DP * safeDensity
        val distanceSq = dxPx * dxPx + dyPx * dyPx
        if (distanceSq <= deadzonePx * deadzonePx) {
            return FlickDirection.CENTER
        }
        val angleDeg = Math.toDegrees(atan2(dyPx.toDouble(), dxPx.toDouble()))
        return when {
            angleDeg >= -45.0 && angleDeg < 45.0 -> FlickDirection.RIGHT
            angleDeg >= 45.0 && angleDeg < 135.0 -> FlickDirection.DOWN
            angleDeg >= -135.0 && angleDeg < -45.0 -> FlickDirection.UP
            else -> FlickDirection.LEFT
        }
    }
}

/** Cell bounds in local coordinates `[0, width] x [0, height]` of a [FlickCrossPopupLayout]. */
data class FlickPopupCell(
    val direction: FlickDirection,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** Computed geometry of the 5-way cross overlay in anchor view coordinates. */
data class FlickCrossPopupLayout(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cells: Map<FlickDirection, FlickPopupCell>,
)

/** Pure-Kotlin layout and edge-clamping calculator for the 5-way flick cross popup. */
object FlickCrossPopupCalculator {

    /**
     * Computes an edge-clamped 5-way cross layout centered around ([keyCenterX], [keyCenterY])
     * within `[[minLeft, maxRight]] x [[minTop, maxBottom]]` in anchor coordinates.
     *
     * [minTop] may be negative (for example `-candidateBarHeightPx`) so Row 1 top petals stay
     * visible above the keyboard grid over the top strip without clipping off the IME window.
     */
    fun compute(
        keyCenterX: Float,
        keyCenterY: Float,
        cellWidth: Float,
        cellHeight: Float,
        gapPx: Float,
        outerPadPx: Float,
        minLeft: Float,
        maxRight: Float,
        minTop: Float,
        maxBottom: Float,
    ): FlickCrossPopupLayout {
        val contentWidth = 3f * cellWidth + 2f * gapPx + 2f * outerPadPx
        val contentHeight = 3f * cellHeight + 2f * gapPx + 2f * outerPadPx

        val idealLeft = keyCenterX - contentWidth * 0.5f
        val idealTop = keyCenterY - contentHeight * 0.5f

        val clampedMaxLeft = max(minLeft, maxRight - contentWidth)
        val clampedMaxTop = max(minTop, maxBottom - contentHeight)
        val left = idealLeft.coerceIn(minLeft, clampedMaxLeft)
        val top = idealTop.coerceIn(minTop, clampedMaxTop)

        val stepX = cellWidth + gapPx
        val stepY = cellHeight + gapPx

        fun cell(dir: FlickDirection, col: Int, row: Int): FlickPopupCell {
            val l = outerPadPx + col * stepX
            val t = outerPadPx + row * stepY
            return FlickPopupCell(
                direction = dir,
                left = l,
                top = t,
                right = l + cellWidth,
                bottom = t + cellHeight,
            )
        }

        val cells = mapOf(
            FlickDirection.UP to cell(FlickDirection.UP, col = 1, row = 0),
            FlickDirection.LEFT to cell(FlickDirection.LEFT, col = 0, row = 1),
            FlickDirection.CENTER to cell(FlickDirection.CENTER, col = 1, row = 1),
            FlickDirection.RIGHT to cell(FlickDirection.RIGHT, col = 2, row = 1),
            FlickDirection.DOWN to cell(FlickDirection.DOWN, col = 1, row = 2),
        )

        return FlickCrossPopupLayout(
            left = left,
            top = top,
            width = contentWidth,
            height = contentHeight,
            cells = cells,
        )
    }
}
