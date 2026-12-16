package me.htetoowai.latkwat.ui

import android.app.Dialog
import android.content.Context
import android.os.IBinder
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.Locale
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.settings.LatKwatSettingsTheme

/** Lightweight descriptor used by [ExternalImeFilter] for unit-testable filtering. */
data class ExternalImeDescriptor(
    val imeId: String,
    val packageName: String,
    val label: String,
)

/** Renderable third-party IME entry in the Change Keyboard dialog. */
data class ExternalImeItem(
    val imeId: String,
    val label: String,
)

/** Internal LatKwat modes shown inside the top section of [ChangeKeyboardDialog]. */
sealed interface ChangeKeyboardModeItem {
    data class LatKwatEngineMode(
        val engineId: String,
        val title: String,
    ) : ChangeKeyboardModeItem

    data object HandwritingMode : ChangeKeyboardModeItem
}

/** Pure-Kotlin + Android helper filtering third-party IMEs out of system enabled list. */
object ExternalImeFilter {
    fun filterAndSort(
        enabledImes: List<ExternalImeDescriptor>,
        ownPackageName: String,
    ): List<ExternalImeItem> = enabledImes
        .asSequence()
        .filter { descriptor ->
            descriptor.imeId.isNotBlank() && descriptor.packageName != ownPackageName
        }
        .distinctBy { it.imeId }
        .map { descriptor ->
            ExternalImeItem(
                imeId = descriptor.imeId,
                label = descriptor.label.trim().ifEmpty { descriptor.imeId },
            )
        }
        .sortedWith(compareBy<ExternalImeItem> { it.label.lowercase(Locale.ROOT) }.thenBy { it.label })
        .toList()

    fun loadOtherKeyboards(context: Context): List<ExternalImeItem> {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return emptyList()
        val pm = context.packageManager
        val descriptors = try {
            imm.enabledInputMethodList.map { info ->
                val resolvedLabel = try {
                    info.loadLabel(pm).toString()
                } catch (_: RuntimeException) {
                    info.id
                }
                ExternalImeDescriptor(
                    imeId = info.id,
                    packageName = info.packageName,
                    label = resolvedLabel,
                )
            }
        } catch (_: RuntimeException) {
            emptyList()
        }
        return filterAndSort(enabledImes = descriptors, ownPackageName = context.packageName)
    }

    /** Formats internal engine titles matching the Stitch Change Keyboard design spec. */
    fun dialogTitleForEngine(engineId: String, fallbackName: String): String = when (engineId) {
        "en" -> "English"
        "my" -> "မြန်မာ (Burmese)"
        "ja" -> "abc → 日本語"
        "ko" -> "한국어 (2-Bulsik)"
        else -> fallbackName
    }
}

/** Minimal Lifecycle + SavedState host enabling [ComposeView] inside an IME-attached [Dialog]. */
private class ImeDialogLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
    }
}

/**
 * Custom Desh-style Material 3 `Change keyboard` dialog anchored to the IME window token,
 * listing LatKwat internal modes and a collapsible `Other keyboards` system-IME section.
 */
object ChangeKeyboardDialog {
    fun show(
        context: Context,
        imeWindowToken: IBinder,
        themeMode: ThemeMode,
        internalModes: List<ChangeKeyboardModeItem>,
        activeEngineId: String,
        isHandwritingActive: Boolean,
        otherKeyboards: List<ExternalImeItem>,
        onSelectEngine: (String) -> Unit,
        onSelectHandwriting: () -> Unit,
        onSelectExternalIme: (String) -> Unit,
        onDismissed: () -> Unit,
        isCrossWindowBlurEnabled: Boolean = true,
    ): Dialog? {
        val resolvedMode = themeMode.resolveForApi()
        val lifecycleOwner = ImeDialogLifecycleOwner()
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                LatKwatSettingsTheme(themeMode = resolvedMode) {
                    val cardSurfaceColor = when (resolvedMode) {
                        ThemeMode.FROSTED_DARK -> Color(
                            if (isCrossWindowBlurEnabled) {
                                KeyboardTheme.FrostedDark.popupBackground
                            } else {
                                KeyboardTheme.FrostedDarkOpaque.popupBackground
                            },
                        )
                        ThemeMode.FROSTED_LIGHT -> Color(
                            if (isCrossWindowBlurEnabled) {
                                KeyboardTheme.FrostedLight.popupBackground
                            } else {
                                KeyboardTheme.FrostedLightOpaque.popupBackground
                            },
                        )
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { dialog.dismiss() },
                            )
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ChangeKeyboardCard(
                            cardSurfaceColor = cardSurfaceColor,
                            internalModes = internalModes,
                            activeEngineId = activeEngineId,
                            isHandwritingActive = isHandwritingActive,
                            otherKeyboards = otherKeyboards,
                            onSelectEngine = { engineId ->
                                dialog.dismiss()
                                onSelectEngine(engineId)
                            },
                            onSelectHandwriting = {
                                dialog.dismiss()
                                onSelectHandwriting()
                            },
                            onSelectExternalIme = { imeId ->
                                dialog.dismiss()
                                onSelectExternalIme(imeId)
                            },
                        )
                    }
                }
            }
        }

        lifecycleOwner.onCreate()
        dialog.setContentView(composeView)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.let { window ->
            window.setBackgroundDrawableResource(android.R.color.transparent)
            val params = window.attributes
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
            params.token = imeWindowToken
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.CENTER
            params.dimAmount = 0.55f
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
            window.attributes = params
            window.addFlags(
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            )
        }
        dialog.setOnShowListener {
            lifecycleOwner.onResume()
        }
        dialog.setOnDismissListener {
            lifecycleOwner.onDestroy()
            onDismissed()
        }
        return try {
            dialog.show()
            dialog
        } catch (_: WindowManager.BadTokenException) {
            lifecycleOwner.onDestroy()
            onDismissed()
            null
        }
    }
}

@Composable
private fun ChangeKeyboardCard(
    cardSurfaceColor: Color,
    internalModes: List<ChangeKeyboardModeItem>,
    activeEngineId: String,
    isHandwritingActive: Boolean,
    otherKeyboards: List<ExternalImeItem>,
    onSelectEngine: (String) -> Unit,
    onSelectHandwriting: () -> Unit,
    onSelectExternalIme: (String) -> Unit,
) {
    var otherExpanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (otherExpanded) 180f else 0f,
        label = "other_keyboards_chevron",
    )

    Surface(
        modifier = Modifier
            .widthIn(max = 358.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        shape = RoundedCornerShape(24.dp),
        color = cardSurfaceColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.change_keyboard_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.change_keyboard_section_latkwat),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )

                internalModes.forEach { mode ->
                    when (mode) {
                        is ChangeKeyboardModeItem.LatKwatEngineMode -> {
                            DialogRadioRow(
                                label = mode.title,
                                selected = !isHandwritingActive && activeEngineId == mode.engineId,
                                onClick = { onSelectEngine(mode.engineId) },
                            )
                        }

                        ChangeKeyboardModeItem.HandwritingMode -> {
                            DialogRadioRow(
                                label = stringResource(R.string.change_keyboard_handwriting),
                                selected = isHandwritingActive,
                                onClick = onSelectHandwriting,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { otherExpanded = !otherExpanded }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.change_keyboard_section_other),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevronRotation),
                    )
                }

                AnimatedVisibility(visible = otherExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (otherKeyboards.isEmpty()) {
                            Text(
                                text = stringResource(R.string.change_keyboard_other_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            )
                        } else {
                            otherKeyboards.forEach { item ->
                                DialogRadioRow(
                                    label = item.label,
                                    selected = false,
                                    onClick = { onSelectExternalIme(item.imeId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.outline,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
