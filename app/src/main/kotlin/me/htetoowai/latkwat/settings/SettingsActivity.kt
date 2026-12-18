package me.htetoowai.latkwat.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.util.function.Consumer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.clipboard.ClipboardHistoryRegistry
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelManager
import me.htetoowai.latkwat.handwriting.HandwritingModelRegistry
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.languages.LanguagePackManager
import me.htetoowai.latkwat.languages.LanguagePackRegistry
import me.htetoowai.latkwat.prefs.CustomThemeRegistry
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.ui.CrossWindowBlurCompat
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.updater.AppUpdateController
import me.htetoowai.latkwat.updater.AppUpdaterRegistry

/** Tabbed Compose settings host with live IME status, custom theme sync, language packs, and About links. */
class SettingsActivity : ComponentActivity() {

    private lateinit var preferences: SharedPreferencesImePreferences
    private lateinit var controller: SettingsStateController
    private lateinit var handwritingModelManager: HandwritingModelManager
    private lateinit var languagePackManager: LanguagePackManager
    private lateinit var updateController: AppUpdateController
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var imeStatus by mutableStateOf(ImeStatus(isEnabled = false, isSelected = false))
    private var activeLaunchModal by mutableStateOf(LaunchModal.NONE)
    private var handwritingModels by mutableStateOf<Map<HandwritingLanguage, HandwritingModelStatus>>(
        HandwritingLanguage.entries.associateWith { HandwritingModelStatus.Unknown },
    )
    private var observerRegistered = false
    private var crossWindowBlurListener: Consumer<Boolean>? = null

    private val handwritingModelListener: (HandwritingLanguage, HandwritingModelStatus) -> Unit =
        { language, status ->
            handwritingModels = handwritingModels.toMutableMap().apply { put(language, status) }
        }

    private val imeSettingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshImeStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        preferences = SharedPreferencesImePreferences(this)
        controller = SettingsStateController(
            preferences = preferences,
            customThemeRepository = CustomThemeRegistry.get(this),
            blurEnabledProvider = ::currentCrossWindowBlurEnabled,
            onClipboardHistoryChanged = { enabled ->
                ClipboardHistoryRegistry.get(applicationContext).setHistoryEnabled(enabled)
            },
        )
        registerCrossWindowBlurTracking()
        handwritingModelManager = HandwritingModelRegistry.get(this)
        handwritingModels = HandwritingLanguage.entries.associateWith { handwritingModelManager.getCachedStatus(it) }
        handwritingModelManager.addListener(handwritingModelListener)
        languagePackManager = LanguagePackRegistry.get(this)
        updateController = AppUpdaterRegistry.get(this)
        updateController.onAppLaunch()
        refreshImeStatus()
        activeLaunchModal = if (savedInstanceState == null) {
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = preferences,
                currentVersion = BuildConfig.VERSION_NAME,
                imeReady = imeStatus.isReady,
            )
        } else {
            savedInstanceState.getString(KEY_ACTIVE_LAUNCH_MODAL)
                ?.let { name -> LaunchModal.entries.firstOrNull { it.name == name } }
                ?: LaunchModal.NONE
        }

        setContent {
            LatKwatSettingsTheme(themeMode = controller.uiState.themeMode) { isDarkTheme ->
                DisposableEffect(isDarkTheme) {
                    updateSystemBarStyles(isDarkTheme)
                    onDispose {}
                }

                var testText by rememberSaveable { mutableStateOf("") }
                val languagePacks by languagePackManager.items.collectAsState()
                val updateUiState by updateController.uiState.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val uiScope = rememberCoroutineScope()

                SettingsScreen(
                    uiState = controller.uiState,
                    imeStatus = imeStatus,
                    testText = testText,
                    onTestTextChange = { testText = it },
                    onEnableIme = ::openInputMethodSettings,
                    onSelectIme = ::showInputMethodPicker,
                    onTypingStyleSelected = controller::setBurmeseTypingStyle,
                    onDoubleTapChanged = controller::setDoubleTapEnabled,
                    onJapaneseEnabledChanged = controller::setJapaneseEnabled,
                    onJapaneseLayoutSelected = controller::setJapaneseLayoutId,
                    onKoreanEnabledChanged = controller::setKoreanEnabled,
                    onDoubleSpacePeriodChanged = controller::setDoubleSpacePeriodEnabled,
                    onAutoCapitalizeChanged = controller::setAutoCapitalizeEnabled,
                    onHapticChanged = controller::setHapticEnabled,
                    onSoundChanged = controller::setSoundEnabled,
                    onClipboardHistoryChanged = controller::setClipboardHistoryEnabled,
                    onQuickSwitchPairChanged = controller::setQuickSwitchPair,
                    onHandwritingAutoShiftDelaySelected = controller::setHandwritingAutoShiftDelay,
                    onThemeModeSelected = controller::setThemeMode,
                    onFrostedOpacityChanged = controller::setFrostedOpacityPercent,
                    onKeyboardHeightSelected = controller::setKeyboardHeightPreset,
                    onKeyboardBottomPaddingChanged = controller::setKeyboardBottomPaddingDp,
                    onKeyFontSizePercentChanged = controller::setKeyFontSizePercent,
                    onKeySpacingSelected = controller::setKeySpacingPreset,
                    onKeyCornerRadiusChanged = controller::setKeyCornerRadiusDp,
                    onKeyDepthEnabledChanged = controller::setKeyDepthEnabled,
                    onResetLayoutAndSizing = controller::resetLayoutAndSizing,
                    onShowKeyBordersChanged = controller::setShowKeyBorders,
                    onSelectCustomThemeSlot = controller::selectCustomThemeSlot,
                    onCreateCustomThemeSlot = controller::createCustomThemeSlot,
                    onRenameCustomThemeSlot = controller::renameCustomThemeSlot,
                    onDeleteCustomThemeSlot = { slotId ->
                        controller.deleteCustomThemeSlot(
                            slotId = slotId,
                            deleteImageFile = CustomBackgroundImageStore::deleteImageFile,
                        )
                    },
                    onCustomSpacebarTextChanged = controller::setCustomSpacebarText,
                    onUpdateCustomColor = controller::updateCustomColor,
                    onImportCustomBackgroundImage = { pickedUri, cropRect, rotationQuarterTurns, onSucceeded, onFailed ->
                        val appContext = applicationContext
                        controller.importCustomBackgroundImage(
                            importTask = {
                                CustomBackgroundImageStore.importFromUri(
                                    context = appContext,
                                    uri = pickedUri,
                                    cropRect = cropRect,
                                    rotationQuarterTurns = rotationQuarterTurns,
                                )
                            },
                            cleanupOtherImages = { keepPaths ->
                                CustomBackgroundImageStore.cleanupOtherImages(appContext, keepPaths)
                            },
                            deleteImageFile = CustomBackgroundImageStore::deleteImageFile,
                            onSucceeded = onSucceeded,
                            onFailed = onFailed,
                        )
                    },
                    onClearCustomBackgroundImage = {
                        controller.clearCustomBackgroundImage(
                            deleteImageFile = CustomBackgroundImageStore::deleteImageFile,
                        )
                    },
                    onCustomBlurChanged = controller::setCustomBlurEnabled,
                    onCustomImageDimChanged = controller::setCustomImageDimPercent,
                    onCustomBlurOpacityChanged = controller::setCustomBlurOpacityPercent,
                    onExportSharedTheme = controller::exportSharedThemePayload,
                    onImportSharedTheme = controller::importSharedTheme,
                    onResetCustomTheme = {
                        controller.resetCustomTheme(
                            deleteImageFile = CustomBackgroundImageStore::deleteImageFile,
                        )
                    },
                    languagePacks = languagePacks,
                    onDownloadLanguagePack = languagePackManager::download,
                    onDeleteLanguagePack = languagePackManager::delete,
                    handwritingModels = handwritingModels,
                    onDownloadHandwritingModel = { handwritingModelManager.download(it) },
                    onDeleteHandwritingModel = { handwritingModelManager.delete(it) },
                    onOpenUrl = { url -> openExternalUrl(url, snackbarHostState, uiScope) },
                    onSendFeedback = { category, message ->
                        sendFeedbackEmail(category, message, snackbarHostState, uiScope)
                    },
                    updateUiState = updateUiState,
                    onCheckForUpdates = updateController::checkForUpdatesNow,
                    onDismissUpdateBanner = updateController::dismissBannerForSession,
                    onOpenUpdateDialog = updateController::openUpdateDialog,
                    onDismissUpdateDialog = updateController::dismissUpdateDialog,
                    onDownloadAndInstallUpdate = updateController::startDownloadAndInstall,
                    onCancelUpdateDownload = updateController::cancelDownload,
                    onGrantInstallPermission = updateController::requestInstallPermission,
                    onLaunchReadyUpdateInstall = updateController::launchReadyApkInstall,
                    activeLaunchModal = activeLaunchModal,
                    onDismissOnboarding = {
                        LaunchModalPolicy.markVersionSeen(preferences, BuildConfig.VERSION_NAME)
                        activeLaunchModal = LaunchModal.NONE
                    },
                    onDismissWhatsNew = {
                        LaunchModalPolicy.markVersionSeen(preferences, BuildConfig.VERSION_NAME)
                        activeLaunchModal = LaunchModal.NONE
                    },
                    onOpenWhatsNew = {
                        if (ReleaseNotes.forVersion(BuildConfig.VERSION_NAME) != null) {
                            activeLaunchModal = LaunchModal.WHATS_NEW
                        }
                    },
                    snackbarHostState = snackbarHostState,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_ACTIVE_LAUNCH_MODAL, activeLaunchModal.name)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        if (observerRegistered) return
        var registeredAny = false
        for (key in listOf(
            Settings.Secure.DEFAULT_INPUT_METHOD,
            Settings.Secure.ENABLED_INPUT_METHODS,
        )) {
            val uri = Settings.Secure.getUriFor(key) ?: continue
            try {
                contentResolver.registerContentObserver(uri, false, imeSettingsObserver)
                registeredAny = true
            } catch (_: SecurityException) {
                // Ignore if device restricts observing secure input method settings.
            }
        }
        observerRegistered = registeredAny
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
        refreshHandwritingModels()
        if (::controller.isInitialized) {
            controller.setCrossWindowBlurEnabled(currentCrossWindowBlurEnabled())
        }
        if (::languagePackManager.isInitialized) {
            activityScope.launch { languagePackManager.refresh() }
        }
        if (::updateController.isInitialized) {
            updateController.onReturnFromInstallPermission()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshImeStatus()
        }
    }

    override fun onStop() {
        if (observerRegistered) {
            contentResolver.unregisterContentObserver(imeSettingsObserver)
            observerRegistered = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        unregisterCrossWindowBlurTracking()
        activityScope.cancel()
        if (::handwritingModelManager.isInitialized) {
            handwritingModelManager.removeListener(handwritingModelListener)
        }
        if (::controller.isInitialized) {
            controller.dispose()
        }
        super.onDestroy()
    }

    private fun refreshImeStatus() {
        imeStatus = ImeStatusChecker.check(this)
    }

    private fun refreshHandwritingModels() {
        for (language in HandwritingLanguage.entries) {
            handwritingModelManager.checkStatus(language)
        }
    }

    private fun updateSystemBarStyles(isDarkTheme: Boolean) {
        val barStyle = if (isDarkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    private fun openInputMethodSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // Ignore if device has no settings handler available.
            }
        }
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun openExternalUrl(
        url: String,
        snackbarHostState: SnackbarHostState,
        uiScope: CoroutineScope,
    ) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            uiScope.launch {
                snackbarHostState.showSnackbar(
                    message = getString(R.string.error_no_browser_app),
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    private fun sendFeedbackEmail(
        category: FeedbackCategory,
        message: String,
        snackbarHostState: SnackbarHostState,
        uiScope: CoroutineScope,
    ) {
        val payload = FeedbackPayloadBuilder.build(
            category = category,
            message = message,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            androidRelease = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString(),
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
        )
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse(FeedbackPayloadBuilder.buildMailtoUriString(payload))
            putExtra(Intent.EXTRA_SUBJECT, payload.subject)
            putExtra(Intent.EXTRA_TEXT, payload.body)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            uiScope.launch {
                snackbarHostState.showSnackbar(
                    message = getString(R.string.error_no_email_app),
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    private fun currentCrossWindowBlurEnabled(): Boolean =
        CrossWindowBlurCompat.isBlurEnabled(this)

    private fun registerCrossWindowBlurTracking() {
        val listener = Consumer<Boolean> { enabled ->
            if (::controller.isInitialized) {
                controller.setCrossWindowBlurEnabled(enabled)
            }
        }
        crossWindowBlurListener = CrossWindowBlurCompat.registerListener(this, listener)
    }

    private fun unregisterCrossWindowBlurTracking() {
        CrossWindowBlurCompat.unregisterListener(this, crossWindowBlurListener)
        crossWindowBlurListener = null
    }

    private companion object {
        const val KEY_ACTIVE_LAUNCH_MODAL = "active_launch_modal"
    }
}
