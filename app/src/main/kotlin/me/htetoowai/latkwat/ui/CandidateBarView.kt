package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Flat `42dp` horizontally scrollable candidate bar shared between composing input
 * and future handwriting recognition results, with a transient status hint slot.
 */
class CandidateBarView(context: Context) : FrameLayout(context) {

    var onCandidateClicked: ((String) -> Unit)? = null

    private val density: Float = resources.displayMetrics.density
    private var theme: KeyboardTheme = KeyboardTheme.Dark
    private var currentCandidates: List<String> = emptyList()
    private var hintActive: Boolean = false
    private var hintDismissCallback: (() -> Unit)? = null

    private val chipsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val hPad = (8f * density).roundToInt()
        setPadding(hPad, 0, hPad, 0)
    }

    private val scrollView = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(
            chipsRow,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT),
        )
    }

    private val statusHintView = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        val hPad = (16f * density).roundToInt()
        setPadding(hPad, 0, hPad, 0)
        visibility = GONE
    }

    private val dismissHintRunnable = Runnable {
        clearStatusHintInternal(notifyDismissed = true)
    }

    init {
        addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(statusHintView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        applyThemeColors()
    }

    fun setCandidates(candidates: List<String>) {
        if (candidates.isNotEmpty() && hintActive) {
            clearStatusHintInternal(notifyDismissed = false)
        }
        if (candidates == currentCandidates) return
        currentCandidates = candidates
        rebuildChips()
    }

    fun showStatusHint(
        message: String,
        durationMs: Long = DEFAULT_HINT_DURATION_MS,
        onDismissed: (() -> Unit)? = null,
    ) {
        removeCallbacks(dismissHintRunnable)
        hintActive = true
        hintDismissCallback = onDismissed
        statusHintView.text = message
        statusHintView.visibility = VISIBLE
        scrollView.visibility = GONE
        postDelayed(dismissHintRunnable, durationMs)
    }

    fun clearStatusHint() {
        clearStatusHintInternal(notifyDismissed = false)
    }

    fun updateTheme(newTheme: KeyboardTheme) {
        if (theme == newTheme) return
        theme = newTheme
        applyThemeColors()
        if (currentCandidates.isNotEmpty()) {
            rebuildChips()
        }
    }

    override fun onDetachedFromWindow() {
        clearStatusHintInternal(notifyDismissed = false)
        super.onDetachedFromWindow()
    }

    private fun applyThemeColors() {
        setBackgroundColor(theme.background)
        statusHintView.setTextColor(theme.hintText)
    }

    private fun clearStatusHintInternal(notifyDismissed: Boolean) {
        removeCallbacks(dismissHintRunnable)
        val wasActive = hintActive
        val callback = hintDismissCallback
        hintActive = false
        hintDismissCallback = null
        statusHintView.visibility = GONE
        statusHintView.text = ""
        scrollView.visibility = VISIBLE
        if (notifyDismissed && wasActive) {
            callback?.invoke()
        }
    }

    private fun rebuildChips() {
        chipsRow.removeAllViews()
        scrollView.scrollTo(0, 0)
        if (currentCandidates.isEmpty()) return

        val chipPadH = (12f * density).roundToInt()
        val chipPadV = (4f * density).roundToInt()
        val chipMarginV = (5f * density).roundToInt()
        val chipMarginEnd = (6f * density).roundToInt()
        val minChipWidth = (44f * density).roundToInt()

        currentCandidates.forEachIndexed { index, candidate ->
            val chip = TextView(context).apply {
                text = candidate
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                minWidth = minChipWidth
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(theme.candidatePrimaryText)
                typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(chipPadH, chipPadV, chipPadH, chipPadV)
                background = createChipBackground(theme)
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    onCandidateClicked?.invoke(candidate)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT,
            ).apply {
                topMargin = chipMarginV
                bottomMargin = chipMarginV
                marginEnd = if (index < currentCandidates.lastIndex) chipMarginEnd else 0
            }
            chipsRow.addView(chip, lp)
        }
    }

    private fun createChipBackground(currentTheme: KeyboardTheme): StateListDrawable {
        val radius = currentTheme.keyCornerRadiusDp * density
        val pressed = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(currentTheme.keyPressedFill)
        }
        val normal = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(currentTheme.candidateChipFill)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(IntArray(0), normal)
        }
    }

    private companion object {
        const val DEFAULT_HINT_DURATION_MS = 2_000L
    }
}
