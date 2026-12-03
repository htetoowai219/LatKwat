package me.htetoowai.latkwat.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelErrorKind
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import kotlin.math.roundToInt

/**
 * Inline opt-in download prompt shown inside [ImeContainerView] when the active language's
 * offline handwriting model has not been downloaded yet.
 */
class HandwritingDownloadPromptView(context: Context) : FrameLayout(context) {

    interface Callbacks {
        fun onDownloadClick()
        fun onBackToKeyboardClick()
    }

    var callbacks: Callbacks? = null

    private val density: Float = resources.displayMetrics.density
    private var preferredHeightPx: Int = 0
    private var currentTheme: KeyboardTheme = KeyboardTheme.Dark
    private var currentLanguage: HandwritingLanguage = HandwritingLanguage.ENGLISH
    private var currentStatus: HandwritingModelStatus = HandwritingModelStatus.NotInstalled

    private val titleView = TextView(context).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
    }

    private val subtitleView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    private val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        isIndeterminate = true
        visibility = GONE
    }

    private val backButton = TextView(context).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        text = context.getString(R.string.handwriting_action_back_to_keyboard)
        isClickable = true
        isFocusable = true
        setOnClickListener { callbacks?.onBackToKeyboardClick() }
    }

    private val downloadButton = TextView(context).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        isClickable = true
        isFocusable = true
        setOnClickListener { callbacks?.onDownloadClick() }
    }

    init {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val hPad = (24f * density).roundToInt()
            val vPad = (16f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
        }

        container.addView(
            titleView,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        container.addView(
            subtitleView,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6f * density).roundToInt()
            },
        )
        container.addView(
            progressBar,
            LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                (6f * density).roundToInt(),
            ).apply {
                topMargin = (12f * density).roundToInt()
            },
        )

        val buttonRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val btnHPad = (16f * density).roundToInt()
        val btnVPad = (10f * density).roundToInt()
        val btnHeight = (42f * density).roundToInt()
        backButton.setPadding(btnHPad, btnVPad, btnHPad, btnVPad)
        downloadButton.setPadding(btnHPad, btnVPad, btnHPad, btnVPad)

        buttonRow.addView(
            backButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, btnHeight).apply {
                marginEnd = (12f * density).roundToInt()
            },
        )
        buttonRow.addView(
            downloadButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, btnHeight),
        )

        container.addView(
            buttonRow,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (16f * density).roundToInt()
            },
        )

        addView(
            container,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )
        applyTheme()
        renderContent()
    }

    fun setPreferredHeightPx(heightPx: Int) {
        if (heightPx > 0 && preferredHeightPx != heightPx) {
            preferredHeightPx = heightPx
            requestLayout()
        }
    }

    fun updateState(
        language: HandwritingLanguage,
        status: HandwritingModelStatus,
        theme: KeyboardTheme,
    ) {
        if (currentLanguage == language && currentStatus == status && currentTheme == theme) {
            return
        }
        val themeChanged = currentTheme != theme
        currentLanguage = language
        currentStatus = status
        currentTheme = theme
        if (themeChanged) {
            applyTheme()
        }
        renderContent()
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
        setBackgroundColor(currentTheme.background)
        titleView.setTextColor(currentTheme.keyText)
        subtitleView.setTextColor(currentTheme.hintText)
        progressBar.indeterminateTintList = ColorStateList.valueOf(currentTheme.keyText)
        backButton.setTextColor(currentTheme.keyText)
        backButton.background = createButtonBackground(
            normalColor = currentTheme.modifierKeyFill,
            pressedColor = currentTheme.keyPressedFill,
        )
        downloadButton.setTextColor(currentTheme.keyText)
        downloadButton.background = createButtonBackground(
            normalColor = currentTheme.enterKeyFill,
            pressedColor = currentTheme.keyPressedFill,
        )
    }

    private fun renderContent() {
        val langName = context.getString(currentLanguage.displayNameRes)
        titleView.text = context.getString(R.string.handwriting_prompt_title, langName)

        val status = currentStatus
        when (status) {
            is HandwritingModelStatus.Downloading -> {
                val baseText = context.getString(
                    R.string.handwriting_downloading_progress,
                    langName,
                    status.elapsedSeconds,
                )
                subtitleView.text = if (status.isSlowConnection) {
                    "$baseText\n${context.getString(R.string.handwriting_downloading_slow)}"
                } else {
                    baseText
                }
                progressBar.visibility = VISIBLE
                downloadButton.text = context.getString(R.string.handwriting_action_download)
                downloadButton.isEnabled = false
                downloadButton.alpha = 0.45f
            }

            is HandwritingModelStatus.Error -> {
                subtitleView.text = when (status.kind) {
                    HandwritingModelErrorKind.OFFLINE -> context.getString(R.string.handwriting_status_offline)
                    HandwritingModelErrorKind.TIMEOUT -> context.getString(R.string.handwriting_status_timeout)
                    else -> context.getString(R.string.handwriting_prompt_error)
                }
                progressBar.visibility = GONE
                downloadButton.text = context.getString(R.string.handwriting_action_retry)
                downloadButton.isEnabled = true
                downloadButton.alpha = 1f
            }

            else -> {
                subtitleView.text = context.getString(R.string.handwriting_prompt_subtitle)
                progressBar.visibility = GONE
                downloadButton.text = context.getString(R.string.handwriting_action_download)
                downloadButton.isEnabled = true
                downloadButton.alpha = 1f
            }
        }
    }

    private fun createButtonBackground(normalColor: Int, pressedColor: Int): StateListDrawable {
        val radius = currentTheme.keyCornerRadiusDp * density
        val pressed = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(pressedColor)
        }
        val normal = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(normalColor)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(IntArray(0), normal)
        }
    }
}
