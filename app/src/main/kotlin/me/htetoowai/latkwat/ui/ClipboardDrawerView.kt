package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.clipboard.ClipboardClip
import me.htetoowai.latkwat.clipboard.ClipboardHistoryBounds
import me.htetoowai.latkwat.clipboard.ClipboardSnapshot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Flat theme-matched in-IME clipboard drawer rendered inside [ImeContainerView] at keyboard height.
 * Splits stored clips into persistent **Pinned** and 1-hour **Recent** sections with zero
 * gradients, zero blurry shadows, zero emojis, and zero RecyclerView dependency.
 */
class ClipboardDrawerView(context: Context) : FrameLayout(context) {

    interface Callbacks {
        fun onPasteClip(clip: ClipboardClip)
        fun onTogglePin(clip: ClipboardClip)
        fun onDeleteClip(clip: ClipboardClip)
        fun onClearUnpinned()
        fun onCloseClick()
    }

    var callbacks: Callbacks? = null

    private val density: Float = resources.displayMetrics.density
    private var preferredHeightPx: Int = 0
    private var currentTheme: KeyboardTheme = KeyboardTheme.Dark
    private var currentSnapshot: ClipboardSnapshot = ClipboardSnapshot()
    private var currentHistoryEnabled: Boolean = true
    private var lastRenderedEpochMs: Long = 0L

    private val rootColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val hPad = (12f * density).roundToInt()
        val vPad = (6f * density).roundToInt()
        setPadding(hPad, vPad, hPad, vPad)
    }

    private val headerDivider = View(context)

    private val titleView = TextView(context).apply {
        text = context.getString(R.string.clipboard_drawer_title)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        maxLines = 1
    }

    private val clearUnpinnedButton = TextView(context).apply {
        text = context.getString(R.string.clipboard_action_clear_unpinned)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        gravity = Gravity.CENTER
        maxLines = 1
        val hPad = (10f * density).roundToInt()
        val vPad = (6f * density).roundToInt()
        setPadding(hPad, vPad, hPad, vPad)
        isClickable = true
        isFocusable = true
        setOnClickListener { callbacks?.onClearUnpinned() }
    }

    private val closeIconButton = VectorIconButton(context) { canvas, cx, cy, size, color ->
        KeyIconPainter.drawCloseX(canvas, cx, cy, size, color)
    }.apply {
        contentDescription = context.getString(R.string.clipboard_action_close)
        setOnClickListener { callbacks?.onCloseClick() }
    }

    private val contentFrame = FrameLayout(context)

    private val listContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (10f * density).roundToInt()
        setPadding(pad, (8f * density).roundToInt(), pad, pad)
    }

    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = true
        overScrollMode = OVER_SCROLL_NEVER
        isFillViewport = false
        addView(
            listContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
    }

    private val emptyStateContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val hPad = (24f * density).roundToInt()
        setPadding(hPad, hPad, hPad, hPad)
        visibility = GONE
    }

    private val emptyTitleView = TextView(context).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    }

    private val emptySubtitleView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    init {
        headerRow.addView(
            titleView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val btnHeight = (34f * density).roundToInt()
        headerRow.addView(
            clearUnpinnedButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, btnHeight).apply {
                marginEnd = (8f * density).roundToInt()
            },
        )
        headerRow.addView(
            closeIconButton,
            LinearLayout.LayoutParams(btnHeight, btnHeight),
        )

        rootColumn.addView(
            headerRow,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (46f * density).roundToInt()),
        )
        val dividerPx = (1f * density).roundToInt().coerceAtLeast(1)
        rootColumn.addView(
            headerDivider,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dividerPx),
        )

        emptyStateContainer.addView(
            emptyTitleView,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        emptyStateContainer.addView(
            emptySubtitleView,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6f * density).roundToInt()
            },
        )

        contentFrame.addView(
            scrollView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        contentFrame.addView(
            emptyStateContainer,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        rootColumn.addView(
            contentFrame,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f),
        )

        addView(
            rootColumn,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        applyTheme()
        renderContent(nowEpochMs = System.currentTimeMillis())
    }

    fun setPreferredHeightPx(heightPx: Int) {
        if (heightPx > 0 && preferredHeightPx != heightPx) {
            preferredHeightPx = heightPx
            requestLayout()
        }
    }

    fun scrollToTop() {
        scrollView.scrollTo(0, 0)
    }

    fun updateTheme(theme: KeyboardTheme) {
        updateState(
            snapshot = currentSnapshot,
            historyEnabled = currentHistoryEnabled,
            theme = theme,
        )
    }

    fun updateState(
        snapshot: ClipboardSnapshot,
        historyEnabled: Boolean,
        theme: KeyboardTheme,
        nowEpochMs: Long = System.currentTimeMillis(),
        forceRefresh: Boolean = false,
    ) {
        val themeChanged = currentTheme != theme
        val dataChanged = currentSnapshot != snapshot || currentHistoryEnabled != historyEnabled
        val minuteChanged = (nowEpochMs / 60_000L) != (lastRenderedEpochMs / 60_000L)
        if (!themeChanged && !dataChanged && !minuteChanged && !forceRefresh) return

        currentTheme = theme
        currentSnapshot = snapshot
        currentHistoryEnabled = historyEnabled
        if (themeChanged) {
            applyTheme()
        }
        renderContent(nowEpochMs)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val targetHeightSpec = if (preferredHeightPx > 0) {
            MeasureSpec.makeMeasureSpec(resolveSize(preferredHeightPx, heightMeasureSpec), MeasureSpec.EXACTLY)
        } else {
            heightMeasureSpec
        }
        super.onMeasure(widthMeasureSpec, targetHeightSpec)
    }

    private fun applyTheme() {
        titleView.setTextColor(currentTheme.keyText)
        headerDivider.setBackgroundColor(currentTheme.stripDivider)
        clearUnpinnedButton.setTextColor(currentTheme.keyText)
        clearUnpinnedButton.background = createFlatButtonBackground(
            normalColor = currentTheme.modifierKeyFill,
            pressedColor = currentTheme.keyPressedFill,
            borderColor = currentTheme.keyBorder,
        )
        closeIconButton.iconColor = currentTheme.keyText
        closeIconButton.background = createFlatButtonBackground(
            normalColor = currentTheme.modifierKeyFill,
            pressedColor = currentTheme.keyPressedFill,
            borderColor = currentTheme.keyBorder,
        )
        emptyTitleView.setTextColor(currentTheme.keyText)
        emptySubtitleView.setTextColor(currentTheme.hintText)
    }

    private fun renderContent(nowEpochMs: Long) {
        lastRenderedEpochMs = nowEpochMs
        listContainer.removeAllViews()

        if (!currentHistoryEnabled) {
            clearUnpinnedButton.visibility = GONE
            scrollView.visibility = GONE
            emptyStateContainer.visibility = VISIBLE
            emptyTitleView.text = context.getString(R.string.clipboard_paused_title)
            emptySubtitleView.text = context.getString(R.string.clipboard_paused_subtitle)
            return
        }

        clearUnpinnedButton.visibility = VISIBLE
        val hasRecent = currentSnapshot.recent.isNotEmpty()
        clearUnpinnedButton.isEnabled = hasRecent
        clearUnpinnedButton.alpha = if (hasRecent) 1f else 0.42f

        val hasPinned = currentSnapshot.pinned.isNotEmpty()
        if (!hasPinned && !hasRecent) {
            scrollView.visibility = GONE
            emptyStateContainer.visibility = VISIBLE
            emptyTitleView.text = context.getString(R.string.clipboard_empty_title)
            emptySubtitleView.text = context.getString(R.string.clipboard_empty_subtitle)
            return
        }

        emptyStateContainer.visibility = GONE
        scrollView.visibility = VISIBLE

        if (hasPinned) {
            addSectionHeader(context.getString(R.string.clipboard_section_pinned))
            for (clip in currentSnapshot.pinned) {
                listContainer.addView(buildClipCard(clip, nowEpochMs), clipCardLayoutParams())
            }
        }
        if (hasRecent) {
            addSectionHeader(
                text = context.getString(R.string.clipboard_section_recent),
                topSpacingDp = if (hasPinned) 6 else 0,
            )
            for (clip in currentSnapshot.recent) {
                listContainer.addView(buildClipCard(clip, nowEpochMs), clipCardLayoutParams())
            }
        }
    }

    private fun addSectionHeader(text: String, topSpacingDp: Int = 0) {
        val label = TextView(context).apply {
            this.text = text.uppercase()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(currentTheme.hintText)
            setPadding(
                (2f * density).roundToInt(),
                (topSpacingDp * density).roundToInt(),
                (2f * density).roundToInt(),
                (4f * density).roundToInt(),
            )
        }
        listContainer.addView(
            label,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
    }

    private fun clipCardLayoutParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = (6f * density).roundToInt()
        }
    }

    private fun buildClipCard(clip: ClipboardClip, nowEpochMs: Long): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hPad = (10f * density).roundToInt()
            val vPad = (8f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = createFlatButtonBackground(
                normalColor = currentTheme.candidateChipFill,
                pressedColor = currentTheme.keyPressedFill,
                borderColor = currentTheme.keyBorder,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { callbacks?.onPasteClip(clip) }
        }

        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val previewText = TextView(context).apply {
            text = clip.text.take(PREVIEW_MAX_CHARS).replace(LINE_BREAK_REGEX, " ").trim()
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(currentTheme.keyText)
        }

        val metaText = TextView(context).apply {
            text = ClipboardHistoryBounds.formatClipMeta(clip, nowEpochMs)
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = if (clip.pinned) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(if (clip.pinned) currentTheme.keyText else currentTheme.hintText)
        }

        textColumn.addView(
            previewText,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        textColumn.addView(
            metaText,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (2f * density).roundToInt()
            },
        )

        card.addView(
            textColumn,
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8f * density).roundToInt()
            },
        )

        val pinButtonSize = (34f * density).roundToInt()
        val pinButton = VectorIconButton(context) { canvas, cx, cy, size, color ->
            KeyIconPainter.drawPin(canvas, cx, cy, size, filled = clip.pinned, color = color)
        }.apply {
            iconColor = currentTheme.keyText
            contentDescription = context.getString(
                if (clip.pinned) R.string.clipboard_action_unpin else R.string.clipboard_action_pin,
            )
            background = createFlatButtonBackground(
                normalColor = currentTheme.modifierKeyFill,
                pressedColor = currentTheme.keyPressedFill,
                borderColor = if (clip.pinned) currentTheme.keyText else currentTheme.keyBorder,
            )
            setOnClickListener { callbacks?.onTogglePin(clip) }
        }

        val deleteButton = TextView(context).apply {
            text = context.getString(R.string.clipboard_action_delete)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(currentTheme.hintText)
            gravity = Gravity.CENTER
            maxLines = 1
            val padH = (8f * density).roundToInt()
            setPadding(padH, 0, padH, 0)
            background = createFlatButtonBackground(
                normalColor = currentTheme.modifierKeyFill,
                pressedColor = currentTheme.keyPressedFill,
                borderColor = currentTheme.keyBorder,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { callbacks?.onDeleteClip(clip) }
        }

        card.addView(
            pinButton,
            LinearLayout.LayoutParams(pinButtonSize, pinButtonSize).apply {
                marginEnd = (6f * density).roundToInt()
            },
        )
        card.addView(
            deleteButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, pinButtonSize),
        )

        return card
    }

    private fun createFlatButtonBackground(
        normalColor: Int,
        pressedColor: Int,
        borderColor: Int,
    ): StateListDrawable {
        val radius = currentTheme.keyCornerRadiusDp * density
        val borderPx = (1f * density).roundToInt().coerceAtLeast(1)
        val pressed = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(pressedColor)
            setStroke(borderPx, borderColor)
        }
        val normal = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(normalColor)
            setStroke(borderPx, borderColor)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(IntArray(0), normal)
        }
    }

    private class VectorIconButton(
        context: Context,
        private val painter: (Canvas, Float, Float, Float, Int) -> Unit,
    ) : View(context) {
        var iconColor: Int = Color.WHITE
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        init {
            isClickable = true
            isFocusable = true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = min(width, height) * 0.56f
            painter(canvas, width * 0.5f, height * 0.5f, size, iconColor)
        }
    }

    private companion object {
        const val PREVIEW_MAX_CHARS = 240
        val LINE_BREAK_REGEX = Regex("[\\r\\n]+")
    }
}
