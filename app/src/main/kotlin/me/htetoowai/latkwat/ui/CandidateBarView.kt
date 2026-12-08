package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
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

        val itemPadH = (12f * density).roundToInt()
        val itemPadV = (4f * density).roundToInt()
        val separatorPadH = (2f * density).roundToInt()
        val minItemWidth = (44f * density).roundToInt()

        currentCandidates.forEachIndexed { index, candidate ->
            if (index > 0) {
                val separator = TextView(context).apply {
                    text = "|"
                    gravity = Gravity.CENTER
                    maxLines = 1
                    isSingleLine = true
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(theme.hintText)
                    setPadding(separatorPadH, 0, separatorPadH, 0)
                    isClickable = false
                    isFocusable = false
                }
                chipsRow.addView(
                    separator,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
            val item = TextView(context).apply {
                text = candidate
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                minWidth = minItemWidth
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(theme.candidatePrimaryText)
                typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(itemPadH, itemPadV, itemPadH, itemPadV)
                background = createBorderlessHighlight(theme)
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    onCandidateClicked?.invoke(candidate)
                }
            }
            chipsRow.addView(
                item,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }

    private fun createBorderlessHighlight(currentTheme: KeyboardTheme): StateListDrawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(currentTheme.keyPressedFill))
            addState(IntArray(0), ColorDrawable(Color.TRANSPARENT))
        }

    private companion object {
        const val DEFAULT_HINT_DURATION_MS = 2_000L
    }
}
