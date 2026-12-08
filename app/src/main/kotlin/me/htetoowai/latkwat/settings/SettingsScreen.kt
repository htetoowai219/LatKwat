package me.htetoowai.latkwat.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.languages.LanguagePackItem
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.KeyButtonSizePreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.updater.AppUpdateDialog
import me.htetoowai.latkwat.updater.AppUpdateUiState
import me.htetoowai.latkwat.updater.UpdateAvailableBanner

/** Root 3-tab destinations for the LatKwat Companion App. */
enum class SettingsTab(
    val labelRes: Int,
    val iconRes: Int,
) {
    LANGUAGES(R.string.tab_languages, R.drawable.ic_translate),
    THEMES(R.string.tab_themes, R.drawable.ic_tab_theme),
    SETTINGS(R.string.tab_settings, R.drawable.ic_tab_settings),
}

private enum class LanguageSubScreen {
    NONE,
    ENGLISH,
    BURMESE,
    JAPANESE,
}

/** 3-tab LatKwat companion host with contextual language sub-screens and Test Keyboard sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    imeStatus: ImeStatus,
    testText: String,
    onTestTextChange: (String) -> Unit,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onTypingStyleSelected: (BurmeseTypingStyle) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    onJapaneseEnabledChanged: (Boolean) -> Unit = {},
    onJapaneseLayoutSelected: (String) -> Unit = {},
    onDoubleSpacePeriodChanged: (Boolean) -> Unit = {},
    onAutoCapitalizeChanged: (Boolean) -> Unit = {},
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onQuickSwitchPairChanged: (String, String) -> Unit = { _, _ -> },
    onHandwritingAutoShiftDelaySelected: (HandwritingAutoShiftDelay) -> Unit = {},
    onThemeModeSelected: (ThemeMode) -> Unit,
    onFrostedOpacityChanged: (Int) -> Unit = {},
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onKeyboardBottomPaddingChanged: (Int) -> Unit = {},
    onKeyFontSizePercentChanged: (Int) -> Unit = {},
    onKeyButtonSizeSelected: (KeyButtonSizePreset) -> Unit = {},
    onResetLayoutAndSizing: () -> Unit = {},
    onShowKeyBordersChanged: (Boolean) -> Unit = {},
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit = { _, _ -> },
    onImportCustomBackgroundImage: (Uri, onFailed: () -> Unit) -> Unit = { _, _ -> },
    onClearCustomBackgroundImage: () -> Unit = {},
    onCustomBlurChanged: (Boolean) -> Unit = {},
    onCustomImageDimChanged: (Int) -> Unit = {},
    onCustomBlurOpacityChanged: (Int) -> Unit = {},
    onResetCustomTheme: () -> Unit = {},
    languagePacks: List<LanguagePackItem> = emptyList(),
    onDownloadLanguagePack: (String) -> Unit = {},
    onDeleteLanguagePack: (String) -> Unit = {},
    handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus> = emptyMap(),
    onDownloadHandwritingModel: (HandwritingLanguage) -> Unit = {},
    onDeleteHandwritingModel: (HandwritingLanguage) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onSendFeedback: (FeedbackCategory, String) -> Unit = { _, _ -> },
    updateUiState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onDismissUpdateDialog: () -> Unit = {},
    onDownloadAndInstallUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onGrantInstallPermission: () -> Unit = {},
    onLaunchReadyUpdateInstall: () -> Unit = {},
    activeLaunchModal: LaunchModal = LaunchModal.NONE,
    onDismissOnboarding: () -> Unit = {},
    onDismissWhatsNew: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.LANGUAGES) }
    var activeLanguageSubScreen by rememberSaveable { mutableStateOf(LanguageSubScreen.NONE) }
    var showTestSheet by rememberSaveable { mutableStateOf(false) }

    val uiScope = rememberCoroutineScope()
    val importFailedMsg = stringResource(R.string.custom_theme_bg_import_failed)
    val customBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { pickedUri ->
        if (pickedUri != null) {
            onImportCustomBackgroundImage(pickedUri) {
                uiScope.launch {
                    snackbarHostState.showSnackbar(importFailedMsg)
                }
            }
        }
    }

    val languagesScrollState = rememberScrollState()
    val themesScrollState = rememberScrollState()
    val settingsScrollState = rememberScrollState()
    val englishScrollState = rememberScrollState()
    val burmeseScrollState = rememberScrollState()
    val japaneseScrollState = rememberScrollState()

    BackHandler(enabled = activeLanguageSubScreen != LanguageSubScreen.NONE) {
        activeLanguageSubScreen = LanguageSubScreen.NONE
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            when (activeLanguageSubScreen) {
                LanguageSubScreen.ENGLISH -> LanguageSubScreenTopBar(
                    title = stringResource(R.string.english_settings_title),
                    subtitle = stringResource(R.string.english_settings_subtitle),
                    onBack = { activeLanguageSubScreen = LanguageSubScreen.NONE },
                    onOpenTestSheet = { showTestSheet = true },
                )

                LanguageSubScreen.BURMESE -> LanguageSubScreenTopBar(
                    title = stringResource(R.string.burmese_settings_title),
                    subtitle = stringResource(R.string.burmese_settings_subtitle),
                    onBack = { activeLanguageSubScreen = LanguageSubScreen.NONE },
                    onOpenTestSheet = { showTestSheet = true },
                )

                LanguageSubScreen.JAPANESE -> LanguageSubScreenTopBar(
                    title = stringResource(R.string.japanese_settings_title),
                    subtitle = stringResource(R.string.japanese_settings_subtitle),
                    onBack = { activeLanguageSubScreen = LanguageSubScreen.NONE },
                    onOpenTestSheet = { showTestSheet = true },
                )

                LanguageSubScreen.NONE -> RootTopBar(
                    onOpenTestSheet = { showTestSheet = true },
                )
            }
        },
        bottomBar = {
            if (activeLanguageSubScreen == LanguageSubScreen.NONE) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = stringResource(tab.labelRes),
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (activeLanguageSubScreen == LanguageSubScreen.NONE && updateUiState.showBanner) {
                val bannerRelease = updateUiState.availableRelease
                if (bannerRelease != null) {
                    UpdateAvailableBanner(
                        release = bannerRelease,
                        onUpdateClick = onOpenUpdateDialog,
                        onDismissClick = onDismissUpdateBanner,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (activeLanguageSubScreen) {
                LanguageSubScreen.ENGLISH -> EnglishSettingsScreen(
                    doubleSpacePeriodEnabled = uiState.doubleSpacePeriodEnabled,
                    autoCapitalizeEnabled = uiState.autoCapitalizeEnabled,
                    onDoubleSpacePeriodChanged = onDoubleSpacePeriodChanged,
                    onAutoCapitalizeChanged = onAutoCapitalizeChanged,
                    scrollState = englishScrollState,
                )

                LanguageSubScreen.BURMESE -> BurmeseSettingsScreen(
                    typingStyle = uiState.burmeseTypingStyle,
                    doubleTapEnabled = uiState.doubleTapEnabled,
                    onTypingStyleSelected = onTypingStyleSelected,
                    onDoubleTapChanged = onDoubleTapChanged,
                    scrollState = burmeseScrollState,
                )

                LanguageSubScreen.JAPANESE -> JapaneseSettingsScreen(
                    japaneseEnabled = uiState.japaneseEnabled,
                    japaneseLayoutId = uiState.japaneseLayoutId,
                    kanjiPackItem = findJapaneseKanjiPack(languagePacks),
                    onJapaneseEnabledChanged = onJapaneseEnabledChanged,
                    onJapaneseLayoutSelected = onJapaneseLayoutSelected,
                    onDownloadKanjiPack = { onDownloadLanguagePack("ja") },
                    onDeleteKanjiPack = { onDeleteLanguagePack("ja") },
                    scrollState = japaneseScrollState,
                )

                LanguageSubScreen.NONE -> when (selectedTab) {
                    SettingsTab.LANGUAGES -> LanguagesTab(
                        imeStatus = imeStatus,
                        burmeseTypingStyle = uiState.burmeseTypingStyle,
                        japaneseEnabled = uiState.japaneseEnabled,
                        japaneseLayoutId = uiState.japaneseLayoutId,
                        languagePacks = languagePacks,
                        handwritingModels = handwritingModels,
                        onEnableIme = onEnableIme,
                        onSelectIme = onSelectIme,
                        onOpenEnglishSettings = { activeLanguageSubScreen = LanguageSubScreen.ENGLISH },
                        onOpenBurmeseSettings = { activeLanguageSubScreen = LanguageSubScreen.BURMESE },
                        onOpenJapaneseSettings = { activeLanguageSubScreen = LanguageSubScreen.JAPANESE },
                        onDownloadLanguagePack = onDownloadLanguagePack,
                        onDeleteLanguagePack = onDeleteLanguagePack,
                        onDownloadHandwritingModel = onDownloadHandwritingModel,
                        onDeleteHandwritingModel = onDeleteHandwritingModel,
                        scrollState = languagesScrollState,
                    )

                    SettingsTab.THEMES -> ThemeTab(
                        uiState = uiState,
                        onKeyboardHeightSelected = onKeyboardHeightSelected,
                        onKeyboardBottomPaddingChanged = onKeyboardBottomPaddingChanged,
                        onKeyFontSizePercentChanged = onKeyFontSizePercentChanged,
                        onKeyButtonSizeSelected = onKeyButtonSizeSelected,
                        onFrostedOpacityChanged = onFrostedOpacityChanged,
                        onResetLayoutAndSizing = onResetLayoutAndSizing,
                        onShowKeyBordersChanged = onShowKeyBordersChanged,
                        onThemeModeSelected = onThemeModeSelected,
                        onUpdateCustomColor = onUpdateCustomColor,
                        onPickCustomBackgroundImage = {
                            customBgPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onClearCustomBackgroundImage = onClearCustomBackgroundImage,
                        onCustomBlurChanged = onCustomBlurChanged,
                        onCustomImageDimChanged = onCustomImageDimChanged,
                        onCustomBlurOpacityChanged = onCustomBlurOpacityChanged,
                        onResetCustomTheme = onResetCustomTheme,
                        scrollState = themesScrollState,
                    )

                    SettingsTab.SETTINGS -> SettingsPreferencesTab(
                        uiState = uiState,
                        onHapticChanged = onHapticChanged,
                        onSoundChanged = onSoundChanged,
                        onQuickSwitchPairChanged = onQuickSwitchPairChanged,
                        onHandwritingAutoShiftDelaySelected = onHandwritingAutoShiftDelaySelected,
                        onOpenUrl = onOpenUrl,
                        onSendFeedback = onSendFeedback,
                        scrollState = settingsScrollState,
                        manualCheckStatus = updateUiState.manualCheckStatus,
                        onCheckForUpdates = onCheckForUpdates,
                        onOpenWhatsNew = onOpenWhatsNew,
                    )
                }
            }
        }
        }
    }

    val dialogRelease = updateUiState.availableRelease
    if (updateUiState.showDialog && dialogRelease != null) {
        AppUpdateDialog(
            currentVersionName = BuildConfig.VERSION_NAME,
            release = dialogRelease,
            installPhase = updateUiState.installPhase,
            onDownloadAndInstall = onDownloadAndInstallUpdate,
            onCancelDownload = onCancelUpdateDownload,
            onGrantPermission = onGrantInstallPermission,
            onLaunchInstall = onLaunchReadyUpdateInstall,
            onDismiss = onDismissUpdateDialog,
        )
    }

    when (activeLaunchModal) {
        LaunchModal.ONBOARDING -> OnboardingDialog(
            imeStatus = imeStatus,
            onEnableIme = onEnableIme,
            onSelectIme = onSelectIme,
            onDismiss = onDismissOnboarding,
        )

        LaunchModal.WHATS_NEW -> ReleaseNotes.forVersion(BuildConfig.VERSION_NAME)?.let { note ->
            WhatsNewDialog(
                releaseNote = note,
                onDismiss = onDismissWhatsNew,
            )
        }

        LaunchModal.NONE -> Unit
    }

    if (showTestSheet) {
        TestKeyboardBottomSheet(
            testText = testText,
            onTestTextChange = onTestTextChange,
            onDismiss = { showTestSheet = false },
        )
    }
}

@Composable
private fun RootTopBar(
    onOpenTestSheet: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TestPillButton(onClick = onOpenTestSheet)
        }
    }
}

@Composable
private fun LanguageSubScreenTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onOpenTestSheet: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = subtitle,
                            style = LatKwatMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TestPillButton(onClick = onOpenTestSheet)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun TestPillButton(
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tab_keyboard),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.action_test),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestKeyboardBottomSheet(
    testText: String,
    onTestTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.test_sheet_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.test_sheet_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            OutlinedTextField(
                value = testText,
                onValueChange = onTestTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                minLines = 1,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.test_input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = if (testText.isNotEmpty()) {
                    {
                        IconButton(onClick = { onTestTextChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.test_input_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }
}

@Composable
internal fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        content()
    }
}

@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    borderColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.outlineVariant,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SwitchSettingRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!description.isNullOrEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}
