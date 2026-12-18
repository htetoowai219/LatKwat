package me.htetoowai.latkwat.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.clipboard.ClipboardSensitivityFilter
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.languages.LanguagePackItem
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedThemePayload
import me.htetoowai.latkwat.prefs.ThemeImportError
import me.htetoowai.latkwat.prefs.ThemeImportResult
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.prefs.ThemeShareCodec
import me.htetoowai.latkwat.ui.NormalizedCropRect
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
    KOREAN,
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
    onKoreanEnabledChanged: (Boolean) -> Unit = {},
    onDoubleSpacePeriodChanged: (Boolean) -> Unit = {},
    onAutoCapitalizeChanged: (Boolean) -> Unit = {},
    onHapticChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onClipboardHistoryChanged: (Boolean) -> Unit = {},
    onQuickSwitchPairChanged: (String, String) -> Unit = { _, _ -> },
    onHandwritingAutoShiftDelaySelected: (HandwritingAutoShiftDelay) -> Unit = {},
    onThemeModeSelected: (ThemeMode) -> Unit,
    onFrostedOpacityChanged: (Int) -> Unit = {},
    onKeyboardHeightSelected: (KeyboardHeightPreset) -> Unit,
    onKeyboardBottomPaddingChanged: (Int) -> Unit = {},
    onKeyFontSizePercentChanged: (Int) -> Unit = {},
    onKeySpacingSelected: (KeySpacingPreset) -> Unit = {},
    onKeyCornerRadiusChanged: (Int) -> Unit = {},
    onKeyDepthEnabledChanged: (Boolean) -> Unit = {},
    onResetLayoutAndSizing: () -> Unit = {},
    onShowKeyBordersChanged: (Boolean) -> Unit = {},
    onSelectCustomThemeSlot: (String) -> Unit = {},
    onCreateCustomThemeSlot: () -> Unit = {},
    onRenameCustomThemeSlot: (String, String) -> Unit = { _, _ -> },
    onDeleteCustomThemeSlot: (String) -> Unit = {},
    onCustomSpacebarTextChanged: (String) -> Unit = {},
    onUpdateCustomColor: (CustomThemeColorSlot, Int) -> Unit = { _, _ -> },
    onImportCustomBackgroundImage: (
        Uri,
        NormalizedCropRect?,
        Int,
        onSucceeded: () -> Unit,
        onFailed: () -> Unit,
    ) -> Unit = { _, _, _, _, _ -> },
    onClearCustomBackgroundImage: () -> Unit = {},
    onCustomBlurChanged: (Boolean) -> Unit = {},
    onCustomImageDimChanged: (Int) -> Unit = {},
    onCustomBlurOpacityChanged: (Int) -> Unit = {},
    onExportSharedTheme: () -> SharedThemePayload = { SharedThemePayload() },
    onImportSharedTheme: (SharedThemePayload) -> Unit = {},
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

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiScope = rememberCoroutineScope()
    val importFailedMsg = stringResource(R.string.custom_theme_bg_import_failed)
    val themeCopiedMsg = stringResource(R.string.custom_theme_code_copied)
    val themeImportedMsg = stringResource(R.string.custom_theme_imported)
    val themeExportedJsonMsg = stringResource(R.string.custom_theme_exported_json)
    val themeImportErrorMsg = stringResource(R.string.custom_theme_import_error_generic)
    val themeExportErrorMsg = stringResource(R.string.custom_theme_export_error)

    var lastCopiedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var dismissedClipboardCode by rememberSaveable { mutableStateOf<String?>(null) }
    var detectedClipboardCode by remember { mutableStateOf<String?>(null) }

    val refreshClipboardDetection: (Boolean) -> String? = { respectDismissal ->
        val rawClipboard = ClipboardSensitivityFilter.readNonSensitivePrimaryClipText(context)
        val validCode = ThemeShareCodec.detectShareCode(rawClipboard)
        detectedClipboardCode = if (
            validCode != null &&
            (!respectDismissal || (validCode != lastCopiedCode && validCode != dismissedClipboardCode))
        ) {
            validCode
        } else {
            null
        }
        validCode
    }

    LaunchedEffect(selectedTab, activeLanguageSubScreen) {
        if (selectedTab == SettingsTab.THEMES && activeLanguageSubScreen == LanguageSubScreen.NONE) {
            refreshClipboardDetection(true)
        }
    }

    DisposableEffect(lifecycleOwner, selectedTab, activeLanguageSubScreen) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                selectedTab == SettingsTab.THEMES &&
                activeLanguageSubScreen == LanguageSubScreen.NONE
            ) {
                refreshClipboardDetection(true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var pendingCropImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var isSavingCroppedImage by remember { mutableStateOf(false) }

    val customBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { pickedUri ->
        if (pickedUri != null) {
            isSavingCroppedImage = false
            pendingCropImageUri = pickedUri
        }
    }

    val themeJsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { outputUri ->
        if (outputUri != null) {
            val payload = onExportSharedTheme()
            uiScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    writeThemeJsonToUri(
                        context = context,
                        uri = outputUri,
                        json = ThemeShareCodec.encodeJson(payload, pretty = true),
                    )
                }
                snackbarHostState.showSnackbar(
                    if (ok) themeExportedJsonMsg else themeExportErrorMsg,
                )
            }
        }
    }

    val themeJsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { inputUri ->
        if (inputUri != null) {
            uiScope.launch {
                val rawText = withContext(Dispatchers.IO) {
                    readBoundedTextFromUri(
                        context = context,
                        uri = inputUri,
                        maxBytes = ThemeShareCodec.MAX_JSON_CHARS * 4,
                    )
                }
                val result = if (rawText == null) {
                    ThemeImportResult.Error(
                        ThemeImportError.PAYLOAD_TOO_LARGE,
                        themeImportErrorMsg,
                    )
                } else {
                    ThemeShareCodec.decodeJson(rawText)
                }
                when (result) {
                    is ThemeImportResult.Success -> {
                        onImportSharedTheme(result.payload)
                        snackbarHostState.showSnackbar(themeImportedMsg)
                    }

                    is ThemeImportResult.Error -> {
                        snackbarHostState.showSnackbar(themeImportErrorMsg)
                    }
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
    val koreanScrollState = rememberScrollState()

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

                LanguageSubScreen.KOREAN -> LanguageSubScreenTopBar(
                    title = stringResource(R.string.korean_settings_title),
                    subtitle = stringResource(R.string.korean_settings_subtitle),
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

                LanguageSubScreen.KOREAN -> KoreanSettingsScreen(
                    koreanEnabled = uiState.koreanEnabled,
                    onKoreanEnabledChanged = onKoreanEnabledChanged,
                    scrollState = koreanScrollState,
                )

                LanguageSubScreen.NONE -> when (selectedTab) {
                    SettingsTab.LANGUAGES -> LanguagesTab(
                        imeStatus = imeStatus,
                        burmeseTypingStyle = uiState.burmeseTypingStyle,
                        japaneseEnabled = uiState.japaneseEnabled,
                        japaneseLayoutId = uiState.japaneseLayoutId,
                        koreanEnabled = uiState.koreanEnabled,
                        languagePacks = languagePacks,
                        handwritingModels = handwritingModels,
                        onEnableIme = onEnableIme,
                        onSelectIme = onSelectIme,
                        onOpenEnglishSettings = { activeLanguageSubScreen = LanguageSubScreen.ENGLISH },
                        onOpenBurmeseSettings = { activeLanguageSubScreen = LanguageSubScreen.BURMESE },
                        onOpenJapaneseSettings = { activeLanguageSubScreen = LanguageSubScreen.JAPANESE },
                        onOpenKoreanSettings = { activeLanguageSubScreen = LanguageSubScreen.KOREAN },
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
                        onKeySpacingSelected = onKeySpacingSelected,
                        onKeyCornerRadiusChanged = onKeyCornerRadiusChanged,
                        onKeyDepthEnabledChanged = onKeyDepthEnabledChanged,
                        onFrostedOpacityChanged = onFrostedOpacityChanged,
                        onResetLayoutAndSizing = onResetLayoutAndSizing,
                        onShowKeyBordersChanged = onShowKeyBordersChanged,
                        onThemeModeSelected = onThemeModeSelected,
                        onSelectCustomThemeSlot = onSelectCustomThemeSlot,
                        onCreateCustomThemeSlot = onCreateCustomThemeSlot,
                        onRenameCustomThemeSlot = onRenameCustomThemeSlot,
                        onDeleteCustomThemeSlot = onDeleteCustomThemeSlot,
                        onCustomSpacebarTextChanged = onCustomSpacebarTextChanged,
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
                        detectedClipboardCode = detectedClipboardCode,
                        onDismissDetectedClipboardCode = {
                            dismissedClipboardCode = detectedClipboardCode
                            detectedClipboardCode = null
                        },
                        onCopyThemeCode = {
                            val code = ThemeShareCodec.encodeShareCode(onExportSharedTheme())
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("LatKwat Theme", code))
                            lastCopiedCode = code
                            detectedClipboardCode = null
                            uiScope.launch {
                                snackbarHostState.showSnackbar(themeCopiedMsg)
                            }
                        },
                        onImportThemeCode = { rawCode ->
                            val result = ThemeShareCodec.decodeShareCode(rawCode)
                            if (result is ThemeImportResult.Success) {
                                onImportSharedTheme(result.payload)
                                dismissedClipboardCode = rawCode.trim()
                                detectedClipboardCode = null
                                uiScope.launch {
                                    snackbarHostState.showSnackbar(themeImportedMsg)
                                }
                            }
                            result
                        },
                        onRefreshClipboardCode = {
                            ThemeShareCodec.detectShareCode(
                                ClipboardSensitivityFilter.readNonSensitivePrimaryClipText(context),
                            )
                        },
                        onExportThemeJson = {
                            themeJsonExportLauncher.launch(DEFAULT_THEME_EXPORT_FILENAME)
                        },
                        onImportThemeJson = {
                            themeJsonImportLauncher.launch(
                                arrayOf(
                                    "application/json",
                                    "text/plain",
                                    "application/octet-stream",
                                ),
                            )
                        },
                        onResetCustomTheme = onResetCustomTheme,
                        scrollState = themesScrollState,
                    )

                    SettingsTab.SETTINGS -> SettingsPreferencesTab(
                        uiState = uiState,
                        onHapticChanged = onHapticChanged,
                        onSoundChanged = onSoundChanged,
                        onClipboardHistoryChanged = onClipboardHistoryChanged,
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

    pendingCropImageUri?.let { sourceUri ->
        BackgroundImageCropDialog(
            sourceUri = sourceUri,
            keyboardHeightPreset = uiState.keyboardHeightPreset,
            keyboardBottomPaddingDp = uiState.keyboardBottomPaddingDp,
            isSaving = isSavingCroppedImage,
            onDismiss = {
                if (!isSavingCroppedImage) {
                    pendingCropImageUri = null
                }
            },
            onLoadFailed = {
                isSavingCroppedImage = false
                pendingCropImageUri = null
                uiScope.launch {
                    snackbarHostState.showSnackbar(importFailedMsg)
                }
            },
            onConfirmCrop = { cropRect, rotationQuarterTurns ->
                isSavingCroppedImage = true
                onImportCustomBackgroundImage(
                    sourceUri,
                    cropRect,
                    rotationQuarterTurns,
                    {
                        isSavingCroppedImage = false
                        pendingCropImageUri = null
                    },
                    {
                        isSavingCroppedImage = false
                        pendingCropImageUri = null
                        uiScope.launch {
                            snackbarHostState.showSnackbar(importFailedMsg)
                        }
                    },
                )
            },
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

private const val DEFAULT_THEME_EXPORT_FILENAME = "latkwat-theme.json"

private fun writeThemeJsonToUri(
    context: Context,
    uri: Uri,
    json: String,
): Boolean {
    return try {
        val stream = context.contentResolver.openOutputStream(uri) ?: return false
        stream.use { output ->
            output.write(json.toByteArray(StandardCharsets.UTF_8))
            output.flush()
        }
        true
    } catch (_: Exception) {
        false
    }
}

private fun readBoundedTextFromUri(
    context: Context,
    uri: Uri,
    maxBytes: Int,
): String? {
    return try {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            val buffer = ByteArray(2048)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            out.toString(StandardCharsets.UTF_8.name())
        }
    } catch (_: Exception) {
        null
    }
}
