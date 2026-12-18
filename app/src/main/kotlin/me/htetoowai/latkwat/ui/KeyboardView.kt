package me.htetoowai.latkwat.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FlickDirection
import me.htetoowai.latkwat.core.FlickGestureDetector
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyGeometryBox
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardGeometryCalculator
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.NumberBarMode
import me.htetoowai.latkwat.core.NumberBarPolicy
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.core.SymbolKeymaps
import me.htetoowai.latkwat.prefs.CustomThemeSlotsState
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single-surface Canvas keyboard view supporting multi-touch rollover, key previews,
 * 2D anchored slide-to-select long-press popup grids, repeatable Backspace/arrows,
 * double-tap Shift detection, horizontal Spacebar swipe, Row 0 quick actions, and height presets.
 */
class KeyboardView(context: Context) : View(context) {

    interface Callbacks {
        fun onKeyTap(
            key: KeySpec,
            fromPopup: PopupItem? = null,
            eventTimeMs: Long = SystemClock.uptimeMillis(),
        )
        fun onFlickKey(
            key: KeySpec,
            direction: FlickDirection,
            eventTimeMs: Long = SystemClock.uptimeMillis(),
        )
        fun onLongPressAction(code: Int)
        fun onShiftDoubleTap()
        fun onNumberBarDoubleTap()
        fun onBackspaceRepeat(isShifted: Boolean)
        fun onSpaceSwipeSwitch()
    }

    private data class KeyBox(
        val spec: KeySpec,
        val drawRect: RectF,
        val geometry: KeyGeometryBox,
    )

    private data class PointerSession(
        val pointerId: Int,
        val keyBox: KeyBox,
        val downX: Float = 0f,
        val downY: Float = 0f,
        var lastX: Float = downX,
        var lastY: Float = downY,
        var ownsPreview: Boolean = false,
        var inPopupStrip: Boolean = false,
        var flickCrossVisible: Boolean = false,
        var flickDirection: FlickDirection = FlickDirection.CENTER,
        var popupOpenX: Float = 0f,
        var popupOpenY: Float = 0f,
        var popupDragEngaged: Boolean = false,
        var popupItems: List<PopupItem> = emptyList(),
        var selectedPopupIndex: Int = 0,
        var longPressConsumed: Boolean = false,
        var spaceSwipeTriggered: Boolean = false,
        var repeatStarted: Boolean = false,
        var committedByRollover: Boolean = false,
        var longPressRunnable: Runnable? = null,
        var flickHoldRunnable: Runnable? = null,
        var repeatRunnable: Runnable? = null,
    )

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
    private var heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL
    private var keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT
    private var keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL
    private var showKeyBorders: Boolean = true
    private var keyDepthEnabled: Boolean = false
    private var customSpacebarText: String = ""
    private var lastEffectiveRowHeightDp: Float = -1f

    private val keyBoxes = mutableListOf<KeyBox>()
    private val geometryBoxes = mutableListOf<KeyGeometryBox>()
    private val activePointers = linkedMapOf<Int, PointerSession>()
    private var lastShiftTapUptimeMs: Long = 0L
    private var lastNumberBarTapUptimeMs: Long = 0L

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bevelRect = RectF()
    private val bevelClipPath = Path()
    private val faceRect = RectF()
    private val borderRect = RectF()
    private val textBounds = Rect()
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val ellipsizePaint = TextPaint()
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.DEFAULT
    }

    fun setCustomSpacebarText(text: String) {
        val sanitized = CustomThemeSlotsState.sanitizeSpacebarText(text)
        if (customSpacebarText != sanitized) {
            customSpacebarText = sanitized
            invalidate()
        }
    }

    fun updateState(
        layout: KeyboardLayout,
        state: KeyboardState,
        editorContext: EditorContext,
        theme: KeyboardTheme,
        heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
        keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
        keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
        showKeyBorders: Boolean = true,
        keyDepthEnabled: Boolean = false,
        customSpacebarText: String = this.customSpacebarText,
    ) {
        val layoutChanged = this.layout != layout
        val rowCountChanged = this.layout?.rows?.size != layout.rows.size
        val spacingChanged = this.keySpacingPreset != keySpacingPreset
        val effectiveRowHeightDp = currentEffectiveRowHeightDp(heightPreset)
        val rowHeightChanged = effectiveRowHeightDp != lastEffectiveRowHeightDp

        this.layout = layout
        this.state = state
        this.editorContext = editorContext
        this.theme = theme
        this.heightPreset = heightPreset
        this.customSpacebarText = CustomThemeSlotsState.sanitizeSpacebarText(customSpacebarText)
        this.keyFontSizePercent = KeyFontSize.migrateAndClampPercent(keyFontSizePercent)
        this.keySpacingPreset = keySpacingPreset
        this.showKeyBorders = showKeyBorders
        this.keyDepthEnabled = keyDepthEnabled
        this.lastEffectiveRowHeightDp = effectiveRowHeightDp

        if (rowCountChanged || rowHeightChanged) {
            requestLayout()
        }
        if (layoutChanged || rowCountChanged || rowHeightChanged || spacingChanged || keyBoxes.isEmpty()) {
            recomputeKeyBoxes(width, height)
        }
        invalidate()
    }

    fun resetNumberBarTapState() {
        lastNumberBarTapUptimeMs = 0L
    }

    fun cancelTransientInteractions() {
        val sessions = activePointers.values.toList()
        for (session in sessions) {
            session.longPressRunnable?.let(::removeCallbacks)
            session.flickHoldRunnable?.let(::removeCallbacks)
            session.repeatRunnable?.let(::removeCallbacks)
        }
        activePointers.clear()
        lastShiftTapUptimeMs = 0L
        lastNumberBarTapUptimeMs = 0L
        popupOverlay.dismiss()
        invalidate()
    }

    fun computePreferredHeightPx(
        layout: KeyboardLayout? = this.layout,
        heightPreset: KeyboardHeightPreset = this.heightPreset,
    ): Int {
        val rowCount = layout?.rows?.size ?: DEFAULT_ROW_COUNT
        val effectiveRowHeightDp = currentEffectiveRowHeightDp(heightPreset)
        val rowsPx = rowCount * effectiveRowHeightDp * density
        val verticalPadPx = TOP_BOTTOM_PADDING_DP * 2f * density
        return (rowsPx + verticalPadPx).roundToInt() + paddingTop + paddingBottom
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desiredHeight = computePreferredHeightPx(layout, heightPreset)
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

        val corner = theme.keyCornerRadiusDp * density
        val ledgePx = if (keyDepthEnabled) KEY_DEPTH_LEDGE_DP * density else 0f
        val pressShiftMaxPx = if (keyDepthEnabled) KEY_DEPTH_PRESS_SHIFT_DP * density else 0f

        for (box in keyBoxes) {
            val isEnabled = box.spec.enabled
            val isPressed = isEnabled && isKeyPressed(box)
            val alphaFactor = effectiveVisualAlpha(box.spec)

            if (keyDepthEnabled) {
                val baseFillColor = resolveKeyFillColor(box.spec, isPressed = false)
                val bevelColor = KeyboardTheme.deriveKeyBevelColor(baseFillColor)
                val shiftPx = if (isPressed) pressShiftMaxPx else 0f
                faceRect.set(
                    box.drawRect.left + shiftPx,
                    box.drawRect.top + shiftPx,
                    box.drawRect.right - ledgePx + shiftPx,
                    box.drawRect.bottom - ledgePx + shiftPx,
                )
                bevelRect.set(
                    box.drawRect.left + ledgePx,
                    box.drawRect.top + ledgePx,
                    box.drawRect.right,
                    box.drawRect.bottom,
                )
                fillPaint.color = scaleColorAlpha(bevelColor, alphaFactor)
                if (Color.alpha(baseFillColor) < 255 || alphaFactor < 0.999f) {
                    bevelClipPath.reset()
                    bevelClipPath.addRoundRect(faceRect, corner, corner, Path.Direction.CW)
                    canvas.save()
                    canvas.clipOutPath(bevelClipPath)
                    canvas.drawRoundRect(bevelRect, corner, corner, fillPaint)
                    canvas.restore()
                } else {
                    canvas.drawRoundRect(bevelRect, corner, corner, fillPaint)
                }
            } else {
                faceRect.set(box.drawRect)
            }

            fillPaint.color = scaleColorAlpha(resolveKeyFillColor(box.spec, isPressed), alphaFactor)
            canvas.drawRoundRect(faceRect, corner, corner, fillPaint)
            if (showKeyBorders) {
                val strokePx = 1f * density
                val halfStroke = strokePx * 0.5f
                borderPaint.color = scaleColorAlpha(theme.keyBorder, alphaFactor)
                borderPaint.strokeWidth = strokePx
                borderRect.set(
                    faceRect.left + halfStroke,
                    faceRect.top + halfStroke,
                    faceRect.right - halfStroke,
                    faceRect.bottom - halfStroke,
                )
                val borderCorner = (corner - halfStroke).coerceAtLeast(0f)
                canvas.drawRoundRect(borderRect, borderCorner, borderCorner, borderPaint)
            }

            drawKeyContent(canvas, box.spec, faceRect)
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

    private fun currentEffectiveRowHeightDp(preset: KeyboardHeightPreset): Float {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return resolveEffectiveRowHeightDp(preset = preset, isLandscape = isLandscape)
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

        val session = PointerSession(
            pointerId = pointerId,
            keyBox = hitBox,
            downX = x,
            downY = y,
            lastX = x,
            lastY = y,
        )
        activePointers[pointerId] = session

        if (hitBox.spec.flickSpec != null) {
            scheduleFlickCrossHold(session)
        } else {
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
        }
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
                existing.flickHoldRunnable?.let(::removeCallbacks)
                existing.flickHoldRunnable = null
                existing.committedByRollover = true
                if (existing.ownsPreview || existing.flickCrossVisible) {
                    existing.ownsPreview = false
                    existing.flickCrossVisible = false
                    popupOverlay.dismiss()
                }
                val now = SystemClock.uptimeMillis()
                if (existing.keyBox.spec.flickSpec != null) {
                    callbacks?.onFlickKey(existing.keyBox.spec, existing.flickDirection, now)
                } else {
                    callbacks?.onKeyTap(existing.keyBox.spec, null, now)
                }
            }
        }
    }

    private fun handlePointerMove(event: MotionEvent) {
        val swipeThresholdPx = SPACE_SWIPE_THRESHOLD_DP * density
        val popupSlopPx = POPUP_DRAG_SLOP_DP * density
        for (i in 0 until event.pointerCount) {
            val pointerId = event.getPointerId(i)
            val session = activePointers[pointerId] ?: continue
            val x = event.getX(i)
            val y = event.getY(i)
            session.lastX = x
            session.lastY = y

            if (session.keyBox.spec.flickSpec != null) {
                val resolved = FlickGestureDetector.resolveDirection(
                    dxPx = x - session.downX,
                    dyPx = y - session.downY,
                    density = density,
                )
                if (resolved != FlickDirection.CENTER && !session.flickCrossVisible) {
                    openFlickCross(session, resolved)
                }
                if (resolved != session.flickDirection) {
                    session.flickDirection = resolved
                    if (session.flickCrossVisible) {
                        popupOverlay.updateFlickDirection(resolved)
                    }
                }
                continue
            }

            if (session.inPopupStrip) {
                if (!session.popupDragEngaged) {
                    if (hypot(x - session.popupOpenX, y - session.popupOpenY) < popupSlopPx) {
                        continue
                    }
                    session.popupDragEngaged = true
                }
                val newIndex = popupOverlay.selectedIndexForViewPoint(x, y)
                if (newIndex != session.selectedPopupIndex) {
                    session.selectedPopupIndex = newIndex
                    popupOverlay.updateSelection(newIndex)
                }
            } else if (session.keyBox.spec.keyType == KeyType.SPACE &&
                !session.spaceSwipeTriggered &&
                !session.longPressConsumed &&
                abs(x - session.downX) >= swipeThresholdPx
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
        session.flickHoldRunnable?.let(::removeCallbacks)
        session.repeatRunnable?.let(::removeCallbacks)

        when {
            session.keyBox.spec.flickSpec != null -> {
                dismissPopupIfOwnedAndIdle(session)
                if (!session.committedByRollover) {
                    callbacks?.onFlickKey(session.keyBox.spec, session.flickDirection, SystemClock.uptimeMillis())
                }
            }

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
            lastNumberBarTapUptimeMs = 0L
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
        if (NumberBarPolicy.isToggleKey(spec.code)) {
            lastShiftTapUptimeMs = 0L
            if (state.numberBarMode == NumberBarMode.SINGLE &&
                lastNumberBarTapUptimeMs > 0L &&
                now - lastNumberBarTapUptimeMs <= SHIFT_DOUBLE_TAP_TIMEOUT_MS
            ) {
                lastNumberBarTapUptimeMs = 0L
                callbacks?.onNumberBarDoubleTap()
            } else {
                lastNumberBarTapUptimeMs = now
                callbacks?.onKeyTap(spec, null, now)
            }
            return
        }
        lastShiftTapUptimeMs = 0L
        lastNumberBarTapUptimeMs = 0L
        callbacks?.onKeyTap(spec, null, now)
    }

    private fun scheduleFlickCrossHold(session: PointerSession) {
        val runnable = Runnable {
            if (activePointers[session.pointerId] !== session || session.committedByRollover) {
                return@Runnable
            }
            if (!session.flickCrossVisible) {
                openFlickCross(session, session.flickDirection)
            }
        }
        session.flickHoldRunnable = runnable
        postDelayed(runnable, FLICK_CROSS_HOLD_DELAY_MS)
    }

    private fun openFlickCross(session: PointerSession, direction: FlickDirection) {
        val flickSpec = session.keyBox.spec.flickSpec ?: return
        session.flickHoldRunnable?.let(::removeCallbacks)
        session.flickHoldRunnable = null
        for (other in activePointers.values) {
            other.ownsPreview = false
            other.flickCrossVisible = false
        }
        session.ownsPreview = true
        session.flickCrossVisible = true
        session.flickDirection = direction
        popupOverlay.showFlickCross(
            anchor = this,
            keyRect = session.keyBox.drawRect,
            flickSpec = flickSpec,
            selectedDirection = direction,
            theme = theme,
        )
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
                    session.popupOpenX = session.lastX
                    session.popupOpenY = session.lastY
                    session.popupDragEngaged = false
                    popupOverlay.showPopupGrid(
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

    private fun shouldShowPreview(box: KeyBox): Boolean =
        box.spec.keyType == KeyType.CHARACTER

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

    private fun findKeyBoxAt(x: Float, y: Float): KeyBox? {
        val hit = KeyboardGeometryCalculator.findKeyAt(geometryBoxes, x, y) ?: return null
        return keyBoxes.firstOrNull { it.geometry === hit && it.spec.enabled }
    }

    private fun recomputeKeyBoxes(viewWidth: Int, viewHeight: Int) {
        keyBoxes.clear()
        geometryBoxes.clear()
        val currentLayout = layout ?: return
        if (viewWidth <= 0 || viewHeight <= 0 || currentLayout.rows.isEmpty()) return

        val outerHPad = OUTER_HORIZONTAL_PADDING_DP * density
        val outerVPad = TOP_BOTTOM_PADDING_DP * density
        val keyGapH = keySpacingPreset.horizontalGapDp * density
        val keyGapV = keySpacingPreset.verticalGapDp * density

        val effectiveRowHeightDp = currentEffectiveRowHeightDp(heightPreset)
        val preferredRowsH = (currentLayout.rows.size * effectiveRowHeightDp * density).coerceAtLeast(1f)
        val availableHeight = (viewHeight - paddingTop - paddingBottom - outerVPad * 2f).coerceAtLeast(1f)
        val heightScale = min(1f, availableHeight / preferredRowsH)
        val rowHeight = effectiveRowHeightDp * density * heightScale

        val computed = KeyboardGeometryCalculator.compute(
            layout = currentLayout,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            rowHeightPx = rowHeight,
            topBottomPadPx = outerVPad,
            outerHorizontalPadPx = outerHPad,
            keyGapHPx = keyGapH,
            keyGapVPx = keyGapV,
            paddingLeft = paddingLeft,
            paddingTop = paddingTop,
            paddingRight = paddingRight,
        )
        for (box in computed) {
            geometryBoxes.add(box)
            keyBoxes.add(
                KeyBox(
                    spec = box.spec,
                    drawRect = RectF(box.drawBounds.left, box.drawBounds.top, box.drawBounds.right, box.drawBounds.bottom),
                    geometry = box,
                ),
            )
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

    private fun drawKeyContent(canvas: Canvas, spec: KeySpec, rect: RectF) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val iconSize = min(rect.width(), rect.height()) * 0.44f
        val alphaFactor = effectiveVisualAlpha(spec)
        val iconColor = scaleColorAlpha(theme.keyText, alphaFactor)

        when (spec.code) {
            KeyCodes.OPEN_SETTINGS -> {
                KeyIconPainter.drawSettings(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.HANDWRITING_TOGGLE -> {
                KeyIconPainter.drawHandwriting(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.CLIPBOARD,
            KeyCodes.PASTE,
            -> {
                KeyIconPainter.drawPaste(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.SHIFT -> {
                KeyIconPainter.drawShift(canvas, cx, cy, iconSize, state.shiftState, iconColor)
                return
            }

            KeyCodes.DELETE -> {
                KeyIconPainter.drawBackspace(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.GLOBE -> {
                KeyIconPainter.drawGlobe(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.NUM_BAR_EN,
            KeyCodes.NUM_BAR_MY,
            KeyCodes.NUM_BAR_JA,
            KeyCodes.NUM_BAR_KO,
            -> {
                KeyIconPainter.drawNumberBarGrid(
                    canvas = canvas,
                    cx = cx,
                    cy = cy,
                    size = iconSize,
                    color = iconColor,
                    numberBarMode = state.numberBarMode,
                )
                return
            }

            KeyCodes.ENTER -> {
                if (spec.label.isEmpty() || spec.label == "Enter") {
                    KeyIconPainter.drawEnter(canvas, cx, cy, iconSize, editorContext.imeAction, iconColor)
                    return
                }
            }

            KeyCodes.UNDO -> {
                KeyIconPainter.drawUndo(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.TAB -> {
                KeyIconPainter.drawTab(canvas, cx, cy, iconSize, iconColor)
                return
            }

            KeyCodes.ARROW_LEFT,
            KeyCodes.ARROW_RIGHT,
            KeyCodes.ARROW_UP,
            KeyCodes.ARROW_DOWN,
            -> {
                KeyIconPainter.drawDirectionArrow(canvas, cx, cy, iconSize, spec.code, iconColor)
                return
            }

            KeyCodes.VIRAMA -> {
                KeyIconPainter.drawVirama(canvas, cx, cy, iconSize, iconColor)
                return
            }
        }

        val displayLabel = resolveDisplayLabel(spec)
        if (displayLabel.isEmpty()) return
        labelPaint.color = iconColor
        val fontScale = KeyFontSize.toScale(keyFontSizePercent)
        val baseTextSize = when {
            spec.code == KeyCodes.SWITCH_LAYOUT -> 12f * density
            spec.keyType == KeyType.SPACE -> 14f * density
            spec.code == KeyCodes.DOMAIN || (spec.keyType != KeyType.CHARACTER && displayLabel.length >= 2) -> 13.5f * density
            else -> 20f * density
        } * fontScale
        val maxTextWidth = (rect.width() - 6f * density).coerceAtLeast(1f)
        val maxTextHeight = (rect.height() - 6f * density).coerceAtLeast(1f)
        labelPaint.textSize = baseTextSize
        val measuredWidth = labelPaint.measureText(displayLabel)
        labelPaint.getTextBounds(displayLabel, 0, displayLabel.length, textBounds)
        val measuredLineHeight = max(
            labelPaint.descent() - labelPaint.ascent(),
            textBounds.height().toFloat(),
        )
        labelPaint.textSize = clampTextSizeForBounds(
            targetSize = baseTextSize,
            measuredWidth = measuredWidth,
            maxWidth = maxTextWidth,
            measuredLineHeight = measuredLineHeight,
            maxHeight = maxTextHeight,
            minSize = if (spec.code == KeyCodes.SWITCH_LAYOUT) 9f * density else 11f * density,
        )
        val baseline = cy - (labelPaint.descent() + labelPaint.ascent()) * 0.5f
        if (labelPaint.measureText(displayLabel) > maxTextWidth) {
            ellipsizePaint.set(labelPaint)
            val ellipsized = TextUtils.ellipsize(
                displayLabel,
                ellipsizePaint,
                maxTextWidth,
                TextUtils.TruncateAt.END,
            ).toString()
            canvas.save()
            canvas.clipRect(rect)
            canvas.drawText(ellipsized, cx, baseline, labelPaint)
            canvas.restore()
        } else {
            canvas.drawText(displayLabel, cx, baseline, labelPaint)
        }

        val hint = spec.hintLabel
        if (!hint.isNullOrEmpty() && hint != displayLabel) {
            hintPaint.color = scaleColorAlpha(theme.hintText, alphaFactor)
            hintPaint.textSize = (9.5f * density * fontScale)
                .coerceAtMost((rect.height() * 0.34f).coerceAtLeast(7f * density))
            val hintX = rect.right - 4.5f * density
            val hintY = rect.bottom - 4f * density
            canvas.drawText(hint, hintX, hintY, hintPaint)
        }
    }

    private fun resolveDisplayLabel(spec: KeySpec): String {
        if (spec.code == KeyCodes.SPACE) {
            return resolveSpacebarDisplayLabel(spec, customSpacebarText)
        }
        if (state.shiftState != ShiftState.OFF) {
            spec.shiftedLabel?.let { return it }
            if (spec.label.length == 1 && spec.label[0].isLetter()) {
                return spec.label.uppercase(Locale.ROOT)
            }
        }
        return spec.label
    }

    internal companion object {
        const val TOTAL_ROW_WEIGHT = 100f
        const val DEFAULT_ROW_COUNT = 5
        const val TOP_BOTTOM_PADDING_DP = 4f
        const val OUTER_HORIZONTAL_PADDING_DP = 2.5f
        const val KEY_HORIZONTAL_GAP_DP = 2.5f
        const val KEY_VERTICAL_GAP_DP = 2.25f
        const val LANDSCAPE_HEIGHT_SCALE = 0.78f
        const val MIN_LANDSCAPE_ROW_HEIGHT_DP = 40f
        const val POPUP_DRAG_SLOP_DP = 8f
        const val FLICK_CROSS_HOLD_DELAY_MS = 150L
        const val LONG_PRESS_TIMEOUT_MS = 400L
        const val REPEAT_INTERVAL_MS = 50L
        const val SHIFT_DOUBLE_TAP_TIMEOUT_MS = 400L
        const val SPACE_SWIPE_THRESHOLD_DP = 28f
        const val DISABLED_KEY_ALPHA = 0.38f
        const val KEY_DEPTH_LEDGE_DP = 2.0f
        const val KEY_DEPTH_PRESS_SHIFT_DP = 1.5f

        internal fun effectiveVisualAlpha(spec: KeySpec): Float =
            if (spec.enabled || spec.code == KeyCodes.SWITCH_LAYOUT) 1f else DISABLED_KEY_ALPHA

        internal fun resolveSpacebarDisplayLabel(
            spec: KeySpec,
            customSpacebarText: String,
        ): String {
            if (spec.code == KeyCodes.SPACE &&
                spec.label == SymbolKeymaps.SPACEBAR_BRAND_LABEL &&
                customSpacebarText.isNotBlank()
            ) {
                return customSpacebarText
            }
            return spec.label
        }

        internal fun scaleColorAlpha(color: Int, factor: Float): Int {
            if (factor >= 0.999f) return color
            val scaledAlpha = (Color.alpha(color) * factor).roundToInt().coerceIn(0, 255)
            return Color.argb(scaledAlpha, Color.red(color), Color.green(color), Color.blue(color))
        }

        internal fun resolveEffectiveRowHeightDp(
            preset: KeyboardHeightPreset,
            isLandscape: Boolean,
        ): Float = if (isLandscape) {
            max(MIN_LANDSCAPE_ROW_HEIGHT_DP, preset.portraitRowHeightDp * LANDSCAPE_HEIGHT_SCALE)
        } else {
            preset.portraitRowHeightDp
        }

        internal fun clampTextSizeForBounds(
            targetSize: Float,
            measuredWidth: Float,
            maxWidth: Float,
            measuredLineHeight: Float,
            maxHeight: Float,
            minSize: Float,
        ): Float {
            var resolved = targetSize
            if (measuredWidth > maxWidth && measuredWidth > 0f && maxWidth > 0f) {
                resolved = min(resolved, targetSize * (maxWidth / measuredWidth))
            }
            if (measuredLineHeight > maxHeight && measuredLineHeight > 0f && maxHeight > 0f) {
                resolved = min(resolved, targetSize * (maxHeight / measuredLineHeight))
            }
            return resolved.coerceAtLeast(min(minSize, maxHeight))
        }
    }
}
