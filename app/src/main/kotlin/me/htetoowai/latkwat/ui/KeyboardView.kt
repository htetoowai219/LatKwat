package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.ShiftState
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single-surface Canvas keyboard view supporting multi-touch rollover, key previews,
 * clamped slide-to-select long-press popup strips, repeatable Backspace/arrows,
 * double-tap Shift detection, horizontal Spacebar swipe, and a collapsible top Number Bar.
 */
class KeyboardView(context: Context) : View(context) {

    interface Callbacks {
        fun onKeyTap(
            key: KeySpec,
            fromPopup: PopupItem? = null,
            eventTimeMs: Long = SystemClock.uptimeMillis(),
        )
        fun onLongPressAction(code: Int)
        fun onShiftDoubleTap()
        fun onBackspaceRepeat(isShifted: Boolean)
        fun onSpaceSwipeSwitch()
    }

    private data class KeyBox(
        val spec: KeySpec,
        val hitRect: RectF,
        val drawRect: RectF,
        val isNumberBarKey: Boolean = false,
    )

    private data class PointerSession(
        val pointerId: Int,
        val keyBox: KeyBox,
        val downX: Float = 0f,
        var ownsPreview: Boolean = false,
        var inPopupStrip: Boolean = false,
        var popupItems: List<PopupItem> = emptyList(),
        var selectedPopupIndex: Int = 0,
        var longPressConsumed: Boolean = false,
        var spaceSwipeTriggered: Boolean = false,
        var repeatStarted: Boolean = false,
        var committedByRollover: Boolean = false,
        var longPressRunnable: Runnable? = null,
        var repeatRunnable: Runnable? = null,
    )

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            if (view.paddingLeft != insets.left ||
                view.paddingRight != insets.right ||
                view.paddingBottom != insets.bottom
            ) {
                view.setPadding(insets.left, 0, insets.right, insets.bottom)
                if (view.width > 0 && view.height > 0) {
                    if (activePointers.isNotEmpty()) {
                        cancelTransientInteractions()
                    }
                    recomputeKeyBoxes(view.width, view.height)
                    view.invalidate()
                }
            }
            windowInsets
        }
    }

    var callbacks: Callbacks? = null
    var hapticEnabled: Boolean = true
    var soundEnabled: Boolean = false

    private val density: Float = resources.displayMetrics.density
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val popupOverlay = PopupOverlayController(context)

    private var layout: KeyboardLayout? = null
    private var state: KeyboardState = KeyboardState()
    private var editorContext: EditorContext = EditorContext()
    private var theme: KeyboardTheme = KeyboardTheme.Dark

    private val keyBoxes = mutableListOf<KeyBox>()
    private val activePointers = linkedMapOf<Int, PointerSession>()
    private var lastShiftTapUptimeMs: Long = 0L

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.DEFAULT
    }

    fun updateState(
        layout: KeyboardLayout,
        state: KeyboardState,
        editorContext: EditorContext,
        theme: KeyboardTheme,
    ) {
        val layoutChanged = this.layout != layout
        val numberBarChanged = this.state.numberBarVisible != state.numberBarVisible
        val rowCountChanged = this.layout?.rows?.size != layout.rows.size
        this.layout = layout
        this.state = state
        this.editorContext = editorContext
        this.theme = theme

        if (numberBarChanged || rowCountChanged) {
            requestLayout()
        }
        if (layoutChanged || numberBarChanged || rowCountChanged || keyBoxes.isEmpty()) {
            recomputeKeyBoxes(width, height)
        }
        invalidate()
    }

    fun cancelTransientInteractions() {
        val sessions = activePointers.values.toList()
        for (session in sessions) {
            session.longPressRunnable?.let(::removeCallbacks)
            session.repeatRunnable?.let(::removeCallbacks)
        }
        activePointers.clear()
        popupOverlay.dismiss()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = layout?.rows?.size ?: DEFAULT_ROW_COUNT
        val numberBarPx = if (state.numberBarVisible) theme.numberBarHeightDp * density else 0f
        val rowsPx = rowCount * theme.rowHeightDp * density
        val verticalPadPx = TOP_BOTTOM_PADDING_DP * 2f * density
        val desiredHeight = (numberBarPx + rowsPx + verticalPadPx).roundToInt() + paddingTop + paddingBottom
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if ((w != oldw || h != oldh) && activePointers.isNotEmpty()) {
            cancelTransientInteractions()
        }
        recomputeKeyBoxes(w, h)
    }

    override fun onDetachedFromWindow() {
        cancelTransientInteractions()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)

        val corner = theme.keyCornerRadiusDp * density

        for (box in keyBoxes) {
            val isPressed = isKeyPressed(box)
            if (!box.isNumberBarKey) {
                fillPaint.color = resolveKeyFillColor(box.spec, isPressed)
                canvas.drawRoundRect(box.drawRect, corner, corner, fillPaint)
            } else if (isPressed) {
                fillPaint.color = theme.keyPressedFill
                canvas.drawRoundRect(box.drawRect, corner, corner, fillPaint)
            }

            drawKeyContent(canvas, box)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN,
            -> handlePointerDown(event)

            MotionEvent.ACTION_MOVE -> handlePointerMove(event)

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            -> handlePointerUp(event)

            MotionEvent.ACTION_CANCEL -> cancelTransientInteractions()
        }
        return true
    }

    private fun handlePointerDown(event: MotionEvent) {
        if (hasActivePopupStrip()) return

        val actionIndex = event.actionIndex
        val pointerId = event.getPointerId(actionIndex)
        val x = event.getX(actionIndex)
        val y = event.getY(actionIndex)

        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            commitRolloverPointers()
        }

        val hitBox = findKeyBoxAt(x, y) ?: return
        performKeyFeedback()

        val session = PointerSession(pointerId = pointerId, keyBox = hitBox, downX = x)
        activePointers[pointerId] = session

        if (shouldShowPreview(hitBox)) {
            for (other in activePointers.values) {
                other.ownsPreview = false
            }
            session.ownsPreview = true
            popupOverlay.showPreview(
                anchor = this,
                keyRect = hitBox.drawRect,
                label = resolveDisplayLabel(hitBox.spec),
                theme = theme,
            )
        }

        scheduleLongPress(session)
        invalidate()
    }

    private fun commitRolloverPointers() {
        for (existing in activePointers.values.toList()) {
            if (existing.keyBox.spec.keyType == KeyType.CHARACTER &&
                !existing.inPopupStrip &&
                !existing.longPressConsumed &&
                !existing.committedByRollover
            ) {
                existing.longPressRunnable?.let(::removeCallbacks)
                existing.longPressRunnable = null
                existing.committedByRollover = true
                if (existing.ownsPreview) {
                    existing.ownsPreview = false
                    popupOverlay.dismiss()
                }
                callbacks?.onKeyTap(existing.keyBox.spec, null, SystemClock.uptimeMillis())
            }
        }
    }

    private fun handlePointerMove(event: MotionEvent) {
        val swipeThresholdPx = SPACE_SWIPE_THRESHOLD_DP * density
        for (i in 0 until event.pointerCount) {
            val pointerId = event.getPointerId(i)
            val session = activePointers[pointerId] ?: continue
            if (session.inPopupStrip) {
                val newIndex = popupOverlay.selectedIndexForViewX(event.getX(i))
                if (newIndex != session.selectedPopupIndex) {
                    session.selectedPopupIndex = newIndex
                    popupOverlay.updateSelection(newIndex)
                }
            } else if (session.keyBox.spec.keyType == KeyType.SPACE &&
                !session.spaceSwipeTriggered &&
                !session.longPressConsumed &&
                abs(event.getX(i) - session.downX) >= swipeThresholdPx
            ) {
                session.spaceSwipeTriggered = true
                session.longPressRunnable?.let(::removeCallbacks)
                session.longPressRunnable = null
                performKeyFeedback()
                callbacks?.onSpaceSwipeSwitch()
                invalidate()
            }
        }
    }

    private fun handlePointerUp(event: MotionEvent) {
        val actionIndex = event.actionIndex
        val pointerId = event.getPointerId(actionIndex)
        val session = activePointers.remove(pointerId) ?: return

        session.longPressRunnable?.let(::removeCallbacks)
        session.repeatRunnable?.let(::removeCallbacks)

        when {
            session.inPopupStrip -> {
                val selectedItem = session.popupItems.getOrNull(session.selectedPopupIndex)
                popupOverlay.dismiss()
                callbacks?.onKeyTap(session.keyBox.spec, selectedItem, SystemClock.uptimeMillis())
            }

            session.longPressConsumed || session.spaceSwipeTriggered || session.committedByRollover -> {
                dismissPopupIfOwnedAndIdle(session)
            }

            session.keyBox.spec.repeatable -> {
                if (!session.repeatStarted) {
                    callbacks?.onKeyTap(session.keyBox.spec, null, SystemClock.uptimeMillis())
                }
                dismissPopupIfOwnedAndIdle(session)
            }

            else -> {
                dismissPopupIfOwnedAndIdle(session)
                dispatchTapWithDoubleTapShift(session.keyBox.spec)
            }
        }

        invalidate()
    }

    private fun hasActivePopupStrip(): Boolean =
        activePointers.values.any { it.inPopupStrip }

    private fun dismissPopupIfOwnedAndIdle(releasedSession: PointerSession) {
        if (releasedSession.ownsPreview &&
            activePointers.values.none { it.ownsPreview || it.inPopupStrip }
        ) {
            popupOverlay.dismiss()
        }
    }

    private fun dispatchTapWithDoubleTapShift(spec: KeySpec) {
        val now = SystemClock.uptimeMillis()
        if (spec.code == KeyCodes.SHIFT) {
            if (state.shiftState == ShiftState.SHIFTED &&
                lastShiftTapUptimeMs > 0L &&
                now - lastShiftTapUptimeMs <= SHIFT_DOUBLE_TAP_TIMEOUT_MS
            ) {
                lastShiftTapUptimeMs = 0L
                callbacks?.onShiftDoubleTap()
            } else {
                lastShiftTapUptimeMs = now
                callbacks?.onKeyTap(spec, null, now)
            }
            return
        }
        lastShiftTapUptimeMs = 0L
        callbacks?.onKeyTap(spec, null, now)
    }

    private fun scheduleLongPress(session: PointerSession) {
        val spec = session.keyBox.spec
        val hasLongPressBehavior = spec.repeatable || spec.popupItems.isNotEmpty() || spec.longPressCode != null
        if (!hasLongPressBehavior) return

        val runnable = Runnable {
            if (activePointers[session.pointerId] !== session ||
                session.committedByRollover ||
                session.spaceSwipeTriggered
            ) {
                return@Runnable
            }
            when {
                spec.repeatable -> startRepeatLoop(session)

                spec.popupItems.isNotEmpty() -> {
                    session.ownsPreview = false
                    session.inPopupStrip = true
                    session.popupItems = spec.popupItems
                    session.selectedPopupIndex = 0
                    popupOverlay.showPopupStrip(
                        anchor = this,
                        keyRect = session.keyBox.drawRect,
                        items = spec.popupItems,
                        selectedIndex = 0,
                        theme = theme,
                    )
                    invalidate()
                }

                else -> {
                    val longPress = spec.longPressCode ?: return@Runnable
                    session.longPressConsumed = true
                    dismissPopupIfOwnedAndIdle(session)
                    session.ownsPreview = false
                    performKeyFeedback()
                    callbacks?.onLongPressAction(longPress)
                    invalidate()
                }
            }
        }
        session.longPressRunnable = runnable
        postDelayed(runnable, LONG_PRESS_TIMEOUT_MS)
    }

    private fun startRepeatLoop(session: PointerSession) {
        session.repeatStarted = true
        val repeatTask = object : Runnable {
            override fun run() {
                if (activePointers[session.pointerId] !== session) return
                val spec = session.keyBox.spec
                if (spec.code == KeyCodes.DELETE) {
                    callbacks?.onBackspaceRepeat(
                        state.shiftState == ShiftState.SHIFTED && spec.shiftedCode == KeyCodes.DELETE_WORD,
                    )
                } else {
                    callbacks?.onKeyTap(spec, null, SystemClock.uptimeMillis())
                }
                postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
        session.repeatRunnable = repeatTask
        repeatTask.run()
    }

    private fun shouldShowPreview(box: KeyBox): Boolean {
        if (box.isNumberBarKey) return false
        return box.spec.keyType == KeyType.CHARACTER
    }

    private fun performKeyFeedback() {
        if (hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (soundEnabled) {
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, -1f)
        }
    }

    private fun isKeyPressed(box: KeyBox): Boolean =
        activePointers.values.any { it.keyBox === box }

    private fun findKeyBoxAt(x: Float, y: Float): KeyBox? =
        keyBoxes.firstOrNull { it.hitRect.contains(x, y) }

    private fun recomputeKeyBoxes(viewWidth: Int, viewHeight: Int) {
        keyBoxes.clear()
        val currentLayout = layout ?: return
        if (viewWidth <= 0 || viewHeight <= 0) return

        val outerHPad = OUTER_HORIZONTAL_PADDING_DP * density
        val outerVPad = TOP_BOTTOM_PADDING_DP * density
        val leftEdge = paddingLeft + outerHPad
        val contentWidth = (viewWidth - paddingLeft - paddingRight - outerHPad * 2f).coerceAtLeast(1f)
        val keyGapH = KEY_HORIZONTAL_GAP_DP * density
        val keyGapV = KEY_VERTICAL_GAP_DP * density

        val hasNumberBar = state.numberBarVisible && currentLayout.numberBarDigits.isNotEmpty()
        val preferredNumberBarH = if (hasNumberBar) theme.numberBarHeightDp * density else 0f
        val preferredRowsH = currentLayout.rows.size * theme.rowHeightDp * density
        val preferredTotalH = (preferredNumberBarH + preferredRowsH).coerceAtLeast(1f)
        val availableHeight = (viewHeight - paddingTop - paddingBottom - outerVPad * 2f).coerceAtLeast(1f)
        val heightScale = min(1f, availableHeight / preferredTotalH)

        var currentY = paddingTop + outerVPad

        if (hasNumberBar) {
            val barHeight = preferredNumberBarH * heightScale
            val totalWeight = currentLayout.numberBarDigits.sumOf { it.widthWeight.toDouble() }.toFloat().coerceAtLeast(1f)
            var currentX = leftEdge
            for (digitKey in currentLayout.numberBarDigits) {
                val slotWidth = contentWidth * (digitKey.widthWeight / totalWeight)
                val hitRect = RectF(currentX, currentY, currentX + slotWidth, currentY + barHeight)
                val drawRect = RectF(
                    hitRect.left + keyGapH,
                    hitRect.top + keyGapV * 0.5f,
                    hitRect.right - keyGapH,
                    hitRect.bottom - keyGapV * 0.5f,
                )
                keyBoxes.add(KeyBox(spec = digitKey, hitRect = hitRect, drawRect = drawRect, isNumberBarKey = true))
                currentX += slotWidth
            }
            currentY += barHeight
        }

        val rowHeight = theme.rowHeightDp * density * heightScale
        for (row in currentLayout.rows) {
            var currentX = leftEdge
            for (key in row.keys) {
                if (key.leftGapWeight > 0f) {
                    currentX += contentWidth * (key.leftGapWeight / TOTAL_ROW_WEIGHT)
                }
                val slotWidth = contentWidth * (key.widthWeight / TOTAL_ROW_WEIGHT)
                val hitRect = RectF(currentX, currentY, currentX + slotWidth, currentY + rowHeight)
                val drawRect = RectF(
                    hitRect.left + keyGapH,
                    hitRect.top + keyGapV,
                    hitRect.right - keyGapH,
                    hitRect.bottom - keyGapV,
                )
                keyBoxes.add(KeyBox(spec = key, hitRect = hitRect, drawRect = drawRect))
                currentX += slotWidth
            }
            currentY += rowHeight
        }
    }

    private fun resolveKeyFillColor(spec: KeySpec, isPressed: Boolean): Int {
        if (isPressed) return theme.keyPressedFill
        return when (spec.keyType) {
            KeyType.ENTER -> theme.enterKeyFill
            KeyType.MODIFIER,
            KeyType.BACKSPACE,
            KeyType.ACTION,
            -> theme.modifierKeyFill

            KeyType.CHARACTER,
            KeyType.SPACE,
            -> theme.keyFill
        }
    }

    private fun drawKeyContent(canvas: Canvas, box: KeyBox) {
        val spec = box.spec
        val rect = box.drawRect
        val cx = rect.centerX()
        val cy = rect.centerY()
        val iconSize = min(rect.width(), rect.height()) * 0.44f

        when (spec.code) {
            KeyCodes.SHIFT -> {
                KeyIconPainter.drawShift(canvas, cx, cy, iconSize, state.shiftState, theme.keyText)
                return
            }

            KeyCodes.DELETE -> {
                KeyIconPainter.drawBackspace(canvas, cx, cy, iconSize, theme.keyText)
                return
            }

            KeyCodes.GLOBE -> {
                KeyIconPainter.drawGlobe(canvas, cx, cy, iconSize, theme.keyText)
                return
            }

            KeyCodes.NUM_BAR_EN,
            KeyCodes.NUM_BAR_MY,
            -> {
                KeyIconPainter.drawNumberBarGrid(canvas, cx, cy, iconSize, theme.keyText)
                return
            }

            KeyCodes.ENTER -> {
                KeyIconPainter.drawEnter(canvas, cx, cy, iconSize, editorContext.imeAction, theme.keyText)
                return
            }

            KeyCodes.TAB -> {
                KeyIconPainter.drawTab(canvas, cx, cy, iconSize, theme.keyText)
                return
            }

            KeyCodes.ARROW_LEFT,
            KeyCodes.ARROW_RIGHT,
            KeyCodes.ARROW_UP,
            KeyCodes.ARROW_DOWN,
            -> {
                KeyIconPainter.drawDirectionArrow(canvas, cx, cy, iconSize, spec.code, theme.keyText)
                return
            }

            KeyCodes.VIRAMA -> {
                KeyIconPainter.drawVirama(canvas, cx, cy, iconSize, theme.keyText)
                return
            }
        }

        val displayLabel = resolveDisplayLabel(spec)
        labelPaint.color = if (box.isNumberBarKey) theme.numberBarText else theme.keyText
        val baseTextSize = when {
            box.isNumberBarKey -> 18f * density
            spec.keyType == KeyType.SPACE -> 14f * density
            spec.code == KeyCodes.DOMAIN || (spec.keyType != KeyType.CHARACTER && displayLabel.length >= 2) -> 13.5f * density
            else -> 20f * density
        }
        val maxTextWidth = (rect.width() - 6f * density).coerceAtLeast(1f)
        labelPaint.textSize = baseTextSize
        val measuredWidth = labelPaint.measureText(displayLabel)
        if (measuredWidth > maxTextWidth) {
            labelPaint.textSize = (baseTextSize * (maxTextWidth / measuredWidth)).coerceAtLeast(11f * density)
        }
        val baseline = cy - (labelPaint.descent() + labelPaint.ascent()) * 0.5f
        canvas.drawText(displayLabel, cx, baseline, labelPaint)

        val hint = spec.hintLabel
        if (!hint.isNullOrEmpty() && hint != displayLabel && !box.isNumberBarKey) {
            hintPaint.color = theme.hintText
            hintPaint.textSize = 9.5f * density
            val hintX = rect.right - 4.5f * density
            val hintY = rect.bottom - 4f * density
            canvas.drawText(hint, hintX, hintY, hintPaint)
        }
    }

    private fun resolveDisplayLabel(spec: KeySpec): String {
        if (spec.code == KeyCodes.SPACE) {
            return if (state.layer == KeyboardLayer.ALPHABET) {
                "◄  ${spec.label}  ►"
            } else {
                spec.label
            }
        }
        if (state.shiftState != ShiftState.OFF) {
            spec.shiftedLabel?.let { return it }
            if (spec.label.length == 1 && spec.label[0].isLetter()) {
                return spec.label.uppercase(Locale.ROOT)
            }
        }
        return spec.label
    }

    private companion object {
        const val TOTAL_ROW_WEIGHT = 100f
        const val DEFAULT_ROW_COUNT = 5
        const val TOP_BOTTOM_PADDING_DP = 4f
        const val OUTER_HORIZONTAL_PADDING_DP = 2.5f
        const val KEY_HORIZONTAL_GAP_DP = 2.5f
        const val KEY_VERTICAL_GAP_DP = 3.5f
        const val LONG_PRESS_TIMEOUT_MS = 400L
        const val REPEAT_INTERVAL_MS = 50L
        const val SHIFT_DOUBLE_TAP_TIMEOUT_MS = 400L
        const val SPACE_SWIPE_THRESHOLD_DP = 28f
    }
}
