package me.htetoowai.latkwat.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.KeyCodes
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
    ) {
        fillPaint.color = color
        val cols = 3
        val rows = 4
        val dotR = size * 0.068f
        val spacingX = size * 0.22f
        val spacingY = size * 0.19f
        val startX = cx - spacingX
        val startY = cy - spacingY * 1.5f
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                canvas.drawCircle(startX + col * spacingX, startY + row * spacingY, dotR, fillPaint)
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
