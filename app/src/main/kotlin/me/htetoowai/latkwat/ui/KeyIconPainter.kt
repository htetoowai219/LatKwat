package me.htetoowai.latkwat.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.NumberBarMode
import me.htetoowai.latkwat.core.ShiftState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Draws crisp vector icons directly onto Canvas for special keys. */
object KeyIconPainter {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val path = Path()
    private val tempRect = RectF()

    fun drawShift(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        shiftState: ShiftState,
        color: Int,
    ) {
        val half = size * 0.42f
        val topY = if (shiftState == ShiftState.CAPS_LOCK) cy - half * 1.05f else cy - half * 0.9f
        val shoulderY = topY + half * 0.92f
        val bottomY = topY + half * 1.62f
        val neckHalf = half * 0.42f

        path.reset()
        path.moveTo(cx, topY)
        path.lineTo(cx + half, shoulderY)
        path.lineTo(cx + neckHalf, shoulderY)
        path.lineTo(cx + neckHalf, bottomY)
        path.lineTo(cx - neckHalf, bottomY)
        path.lineTo(cx - neckHalf, shoulderY)
        path.lineTo(cx - half, shoulderY)
        path.close()

        if (shiftState == ShiftState.OFF) {
            strokePaint.color = color
            strokePaint.strokeWidth = maxStroke(size)
            canvas.drawPath(path, strokePaint)
        } else {
            fillPaint.color = color
            canvas.drawPath(path, fillPaint)
        }

        if (shiftState == ShiftState.CAPS_LOCK) {
            val barY = bottomY + half * 0.34f
            strokePaint.color = color
            strokePaint.strokeWidth = maxStroke(size) * 1.1f
            canvas.drawLine(cx - neckHalf * 1.15f, barY, cx + neckHalf * 1.15f, barY, strokePaint)
        }
    }

    fun drawBackspace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val w = size * 0.96f
        val h = size * 0.66f
        val left = cx - w * 0.5f
        val right = cx + w * 0.5f
        val top = cy - h * 0.5f
        val bottom = cy + h * 0.5f
        val tipX = left + w * 0.27f

        path.reset()
        path.moveTo(left, cy)
        path.lineTo(tipX, top)
        path.lineTo(right, top)
        path.lineTo(right, bottom)
        path.lineTo(tipX, bottom)
        path.close()

        val sw = maxStroke(size)
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        canvas.drawPath(path, strokePaint)

        val xCenter = (tipX + right) * 0.5f
        val xHalf = h * 0.23f
        canvas.drawLine(xCenter - xHalf, cy - xHalf, xCenter + xHalf, cy + xHalf, strokePaint)
        canvas.drawLine(xCenter + xHalf, cy - xHalf, xCenter - xHalf, cy + xHalf, strokePaint)
    }

    fun drawGlobe(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val r = size * 0.42f
        val sw = maxStroke(size)
        strokePaint.color = color
        strokePaint.strokeWidth = sw

        canvas.drawCircle(cx, cy, r, strokePaint)
        canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
        canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)

        val meridianRect = RectF(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r)
        canvas.drawOval(meridianRect, strokePaint)

        val latOffset = r * 0.52f
        val latHalfW = r * 0.84f
        canvas.drawLine(cx - latHalfW, cy - latOffset, cx + latHalfW, cy - latOffset, strokePaint)
        canvas.drawLine(cx - latHalfW, cy + latOffset, cx + latHalfW, cy + latOffset, strokePaint)
    }

    fun drawNumberBarGrid(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
        numberBarMode: NumberBarMode = NumberBarMode.OFF,
    ) {
        fillPaint.color = color
        val cols = 3
        val rows = 4
        val dotR = when (numberBarMode) {
            NumberBarMode.OFF -> size * 0.068f
            NumberBarMode.SINGLE,
            NumberBarMode.LOCKED,
            -> size * 0.082f
        }
        val spacingX = size * 0.22f
        val spacingY = size * 0.19f
        val centerOffsetY = if (numberBarMode == NumberBarMode.LOCKED) -size * 0.06f else 0f
        val startX = cx - spacingX
        val startY = cy + centerOffsetY - spacingY * 1.5f
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                canvas.drawCircle(startX + col * spacingX, startY + row * spacingY, dotR, fillPaint)
            }
        }
        if (numberBarMode == NumberBarMode.SINGLE || numberBarMode == NumberBarMode.LOCKED) {
            val barY = startY + (rows - 1) * spacingY + size * 0.20f
            val halfBar = spacingX * 0.85f
            strokePaint.color = color
            strokePaint.strokeWidth = maxStroke(size) * if (numberBarMode == NumberBarMode.LOCKED) 1.15f else 0.78f
            if (numberBarMode == NumberBarMode.LOCKED) {
                canvas.drawLine(cx - halfBar, barY, cx + halfBar, barY, strokePaint)
            } else {
                // Short horizontal dash under the grid for single-tap active state (distinct from sticky lock bar)
                canvas.drawLine(cx - halfBar * 0.45f, barY, cx + halfBar * 0.45f, barY, strokePaint)
            }
        }
    }

    fun drawEnter(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        imeAction: ImeAction,
        color: Int,
    ) {
        val sw = maxStroke(size) * 1.05f
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        fillPaint.color = color

        when (imeAction) {
            ImeAction.SEARCH -> {
                val r = size * 0.26f
                val circleCx = cx - size * 0.08f
                val circleCy = cy - size * 0.08f
                canvas.drawCircle(circleCx, circleCy, r, strokePaint)
                canvas.drawLine(
                    circleCx + r * 0.72f,
                    circleCy + r * 0.72f,
                    cx + size * 0.34f,
                    cy + size * 0.34f,
                    strokePaint,
                )
            }

            ImeAction.GO -> {
                drawHorizontalArrow(canvas, cx, cy, size * 0.72f, pointingRight = true, sw = sw)
            }

            ImeAction.NEXT -> {
                drawHorizontalArrow(canvas, cx - size * 0.08f, cy, size * 0.56f, pointingRight = true, sw = sw)
                val barX = cx + size * 0.28f
                canvas.drawLine(barX, cy - size * 0.24f, barX, cy + size * 0.24f, strokePaint)
            }

            ImeAction.PREVIOUS -> {
                drawHorizontalArrow(canvas, cx + size * 0.08f, cy, size * 0.56f, pointingRight = false, sw = sw)
                val barX = cx - size * 0.28f
                canvas.drawLine(barX, cy - size * 0.24f, barX, cy + size * 0.24f, strokePaint)
            }

            ImeAction.SEND -> {
                val half = size * 0.36f
                path.reset()
                path.moveTo(cx - half, cy - half * 0.72f)
                path.lineTo(cx + half, cy)
                path.lineTo(cx - half, cy + half * 0.72f)
                path.lineTo(cx - half * 0.45f, cy)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            ImeAction.DONE -> {
                val s = size * 0.36f
                path.reset()
                path.moveTo(cx - s, cy + s * 0.05f)
                path.lineTo(cx - s * 0.25f, cy + s * 0.72f)
                path.lineTo(cx + s, cy - s * 0.65f)
                canvas.drawPath(path, strokePaint)
            }

            ImeAction.ENTER,
            ImeAction.NONE,
            -> {
                val left = cx - size * 0.34f
                val right = cx + size * 0.34f
                val top = cy - size * 0.24f
                val bottom = cy + size * 0.16f
                val arrow = size * 0.16f
                path.reset()
                path.moveTo(right, top)
                path.lineTo(right, bottom)
                path.lineTo(left, bottom)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(left, bottom, left + arrow, bottom - arrow, strokePaint)
                canvas.drawLine(left, bottom, left + arrow, bottom + arrow, strokePaint)
            }
        }
    }

    fun drawTab(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size)
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        drawHorizontalArrow(canvas, cx - size * 0.06f, cy, size * 0.56f, pointingRight = true, sw = sw)
        val barX = cx + size * 0.28f
        canvas.drawLine(barX, cy - size * 0.22f, barX, cy + size * 0.22f, strokePaint)
    }

    fun drawDirectionArrow(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        keyCode: Int,
        color: Int,
    ) {
        val sw = maxStroke(size)
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        val arm = size * 0.22f
        path.reset()
        when (keyCode) {
            KeyCodes.ARROW_LEFT -> {
                path.moveTo(cx + arm * 0.5f, cy - arm)
                path.lineTo(cx - arm * 0.6f, cy)
                path.lineTo(cx + arm * 0.5f, cy + arm)
            }

            KeyCodes.ARROW_RIGHT -> {
                path.moveTo(cx - arm * 0.5f, cy - arm)
                path.lineTo(cx + arm * 0.6f, cy)
                path.lineTo(cx - arm * 0.5f, cy + arm)
            }

            KeyCodes.ARROW_UP -> {
                path.moveTo(cx - arm, cy + arm * 0.5f)
                path.lineTo(cx, cy - arm * 0.6f)
                path.lineTo(cx + arm, cy + arm * 0.5f)
            }

            KeyCodes.ARROW_DOWN -> {
                path.moveTo(cx - arm, cy - arm * 0.5f)
                path.lineTo(cx, cy + arm * 0.6f)
                path.lineTo(cx + arm, cy - arm * 0.5f)
            }
        }
        canvas.drawPath(path, strokePaint)
    }

    /** Draws a dotted circle (`◌`) with a small `+` underneath for Virama (`U+1039`). */
    fun drawVirama(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        fillPaint.color = color
        val ringCy = cy - size * 0.14f
        val ringRadius = size * 0.28f
        val dotRadius = (size * 0.045f).coerceAtLeast(1.4f)
        val dotCount = 12
        for (i in 0 until dotCount) {
            val angle = (2.0 * PI * i) / dotCount
            val dx = cx + (ringRadius * cos(angle)).toFloat()
            val dy = ringCy + (ringRadius * sin(angle)).toFloat()
            canvas.drawCircle(dx, dy, dotRadius, fillPaint)
        }

        val plusCy = cy + size * 0.34f
        val plusArm = size * 0.15f
        strokePaint.color = color
        strokePaint.strokeWidth = maxStroke(size) * 0.85f
        canvas.drawLine(cx - plusArm, plusCy, cx + plusArm, plusCy, strokePaint)
        canvas.drawLine(cx, plusCy - plusArm, cx, plusCy + plusArm, strokePaint)
    }

    /** Draws a crisp angled stylus pen with an ink stroke for Row 0 Handwriting Toggle. */
    fun drawHandwriting(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.92f
        strokePaint.color = color
        strokePaint.strokeWidth = sw

        // Angled stylus body pointing toward bottom-left tip
        val tipX = cx - size * 0.34f
        val tipY = cy + size * 0.32f
        val topRightX = cx + size * 0.28f
        val topRightY = cy - size * 0.34f
        val bodyHalf = size * 0.11f

        path.reset()
        path.moveTo(tipX, tipY)
        path.lineTo(tipX + size * 0.08f, tipY - size * 0.22f)
        path.lineTo(topRightX - bodyHalf, topRightY - bodyHalf)
        path.lineTo(topRightX + bodyHalf, topRightY + bodyHalf)
        path.lineTo(tipX + size * 0.22f, tipY - size * 0.08f)
        path.close()
        canvas.drawPath(path, strokePaint)

        // Small horizontal ink baseline beside the nib
        canvas.drawLine(tipX + size * 0.18f, tipY + size * 0.06f, cx + size * 0.42f, tipY + size * 0.06f, strokePaint)
    }

    /** Draws a minimal keyboard icon for switching back from handwriting pad to the keyboard. */
    fun drawKeyboard(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.88f
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        fillPaint.color = color

        val halfW = size * 0.44f
        val halfH = size * 0.30f
        tempRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        canvas.drawRoundRect(tempRect, size * 0.08f, size * 0.08f, strokePaint)

        val dotR = (size * 0.055f).coerceAtLeast(1.4f)
        val row1Y = cy - halfH * 0.38f
        val row2Y = cy + halfH * 0.06f
        val cols = 4
        val stepX = (halfW * 1.44f) / (cols - 1)
        val startX = cx - halfW * 0.72f
        for (c in 0 until cols) {
            val dx = startX + c * stepX
            canvas.drawCircle(dx, row1Y, dotR, fillPaint)
            canvas.drawCircle(dx, row2Y, dotR, fillPaint)
        }
        val spaceY = cy + halfH * 0.48f
        canvas.drawLine(cx - halfW * 0.45f, spaceY, cx + halfW * 0.45f, spaceY, strokePaint)
    }

    /** Draws a minimal clipboard outline for Row 0 Paste. */
    fun drawPaste(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.92f
        strokePaint.color = color
        strokePaint.strokeWidth = sw

        val halfW = size * 0.32f
        val halfH = size * 0.40f
        val boardTop = cy - halfH + size * 0.08f
        val boardBottom = cy + halfH
        tempRect.set(cx - halfW, boardTop, cx + halfW, boardBottom)
        canvas.drawRoundRect(tempRect, size * 0.08f, size * 0.08f, strokePaint)

        // Top clipboard clip tab
        val clipW = size * 0.30f
        val clipH = size * 0.16f
        tempRect.set(
            cx - clipW * 0.5f,
            boardTop - clipH * 0.55f,
            cx + clipW * 0.5f,
            boardTop + clipH * 0.45f,
        )
        canvas.drawRoundRect(tempRect, size * 0.04f, size * 0.04f, strokePaint)
    }

    /** Draws a flat pin icon for clipboard drawer pin/unpin actions. */
    fun drawPin(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        filled: Boolean,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.85f
        val headY = cy - size * 0.22f
        val collarY = cy + size * 0.06f
        val tipY = cy + size * 0.39f
        val headHalfW = size * 0.16f
        val collarHalfW = size * 0.28f

        path.reset()
        path.moveTo(cx - headHalfW, headY)
        path.lineTo(cx + headHalfW, headY)
        path.lineTo(cx + headHalfW * 0.85f, collarY - size * 0.07f)
        path.lineTo(cx + collarHalfW, collarY)
        path.lineTo(cx - collarHalfW, collarY)
        path.lineTo(cx - headHalfW * 0.85f, collarY - size * 0.07f)
        path.close()

        if (filled) {
            fillPaint.color = color
            canvas.drawPath(path, fillPaint)
        } else {
            strokePaint.color = color
            strokePaint.strokeWidth = sw
            canvas.drawPath(path, strokePaint)
        }

        strokePaint.color = color
        strokePaint.strokeWidth = sw
        canvas.drawLine(cx, collarY, cx, tipY, strokePaint)
    }

    /** Draws a crisp flat close ('X') icon. */
    fun drawCloseX(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.90f
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        val half = size * 0.28f
        canvas.drawLine(cx - half, cy - half, cx + half, cy + half, strokePaint)
        canvas.drawLine(cx - half, cy + half, cx + half, cy - half, strokePaint)
    }

    /** Draws a crisp 8-tooth gear icon for Row 0 Settings. */
    fun drawSettings(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size) * 0.88f
        strokePaint.color = color
        strokePaint.strokeWidth = sw

        // Inner axle ring
        canvas.drawCircle(cx, cy, size * 0.14f, strokePaint)

        // Outer 8-tooth gear contour
        val teeth = 8
        val outerR = size * 0.39f
        val innerR = size * 0.285f
        val stepRad = (Math.PI * 2.0) / teeth
        val toothHalfArc = stepRad * 0.18
        val valleyHalfArc = stepRad * 0.22

        path.reset()
        for (i in 0 until teeth) {
            val centerAngle = i * stepRad - Math.PI / 2.0
            val a1 = centerAngle - toothHalfArc
            val a2 = centerAngle + toothHalfArc
            val a3 = centerAngle + stepRad * 0.5 - valleyHalfArc
            val a4 = centerAngle + stepRad * 0.5 + valleyHalfArc

            val x1 = cx + (outerR * kotlin.math.cos(a1)).toFloat()
            val y1 = cy + (outerR * kotlin.math.sin(a1)).toFloat()
            val x2 = cx + (outerR * kotlin.math.cos(a2)).toFloat()
            val y2 = cy + (outerR * kotlin.math.sin(a2)).toFloat()
            val x3 = cx + (innerR * kotlin.math.cos(a3)).toFloat()
            val y3 = cy + (innerR * kotlin.math.sin(a3)).toFloat()
            val x4 = cx + (innerR * kotlin.math.cos(a4)).toFloat()
            val y4 = cy + (innerR * kotlin.math.sin(a4)).toFloat()

            if (i == 0) {
                path.moveTo(x1, y1)
            } else {
                path.lineTo(x1, y1)
            }
            path.lineTo(x2, y2)
            path.lineTo(x3, y3)
            path.lineTo(x4, y4)
        }
        path.close()
        canvas.drawPath(path, strokePaint)
    }

    fun drawUndo(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val sw = maxStroke(size)
        strokePaint.color = color
        strokePaint.strokeWidth = sw
        val radius = size * 0.36f
        val arcCy = cy + size * 0.06f
        tempRect.set(cx - radius, arcCy - radius, cx + radius, arcCy + radius)
        canvas.drawArc(tempRect, 35f, -195f, false, strokePaint)

        val endRad = Math.toRadians(-160.0)
        val tipX = cx + (radius * cos(endRad)).toFloat()
        val tipY = arcCy + (radius * sin(endRad)).toFloat()
        val barbLen = size * 0.22f
        val barbAngle1 = Math.toRadians(255.0)
        val barbAngle2 = Math.toRadians(-35.0)
        canvas.drawLine(
            tipX,
            tipY,
            tipX + (barbLen * cos(barbAngle1)).toFloat(),
            tipY + (barbLen * sin(barbAngle1)).toFloat(),
            strokePaint,
        )
        canvas.drawLine(
            tipX,
            tipY,
            tipX + (barbLen * cos(barbAngle2)).toFloat(),
            tipY + (barbLen * sin(barbAngle2)).toFloat(),
            strokePaint,
        )
    }

    private fun drawHorizontalArrow(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        length: Float,
        pointingRight: Boolean,
        sw: Float,
    ) {
        strokePaint.strokeWidth = sw
        val half = length * 0.5f
        val head = length * 0.34f
        canvas.drawLine(cx - half, cy, cx + half, cy, strokePaint)
        if (pointingRight) {
            canvas.drawLine(cx + half, cy, cx + half - head, cy - head, strokePaint)
            canvas.drawLine(cx + half, cy, cx + half - head, cy + head, strokePaint)
        } else {
            canvas.drawLine(cx - half, cy, cx - half + head, cy - head, strokePaint)
            canvas.drawLine(cx - half, cy, cx - half + head, cy + head, strokePaint)
        }
    }

    private fun maxStroke(size: Float): Float = min(size * 0.085f, 4.5f).coerceAtLeast(2.2f)
}
