package me.htetoowai.latkwat.updater

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.handwriting.AndroidNetworkConnectivityChecker
import java.io.File

sealed interface ManualCheckStatus {
    data object Idle : ManualCheckStatus
    data object Checking : ManualCheckStatus
    data object UpToDate : ManualCheckStatus
    data class UpdateFound(val tagName: String) : ManualCheckStatus
    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.CHECK_FAILED,
    ) : ManualCheckStatus
}

sealed interface UpdateInstallPhase {
    data object Idle : UpdateInstallPhase
    data class Downloading(
        val percent: Int?,
        val bytesRead: Long,
        val totalBytes: Long?,
    ) : UpdateInstallPhase

    data class NeedsInstallPermission(val apkFile: File) : UpdateInstallPhase
    data class ReadyToInstall(val apkFile: File) : UpdateInstallPhase
    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.DOWNLOAD_FAILED,
    ) : UpdateInstallPhase
}

data class AppUpdateUiState(
    val bannerDismissedForSession: Boolean = false,
    val isCheckingManual: Boolean = false,
    val manualCheckStatus: ManualCheckStatus = ManualCheckStatus.Idle,
    val availableRelease: AvailableRelease? = null,
    val showDialog: Boolean = false,
    val installPhase: UpdateInstallPhase = UpdateInstallPhase.Idle,
) {
    val showBanner: Boolean
        get() = availableRelease != null && !bannerDismissedForSession
}

/**
 * Coordinates 24h throttled launch update checks, manual checks, APK download/verification,
 * and Unknown-Sources permission resumption across Activity configuration changes.
 */
class AppUpdateController(
    private val currentVersionName: String,
    private val releaseCheckClient: ReleaseCheckClient,
    private val throttleStore: UpdateThrottleStore,
    private val apkDownloader: ApkUpdateDownloader,
    private val apkInstaller: ApkInstallLauncher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val controllerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {

    private val _uiState = MutableStateFlow(AppUpdateUiState())
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()
    private var launchInitialized = false
    private var autoCheckJob: Job? = null
    private var activeCheckJob: Job? = null
    private var activeDownloadJob: Job? = null

    fun onAppLaunch() {
        if (autoCheckJob?.isActive == true) return
        autoCheckJob = controllerScope.launch {
            cleanStaleApksOnce()
            checkForUpdatesIfDue()
        }
    }

    suspend fun cleanStaleApksOnce() {
        if (launchInitialized) return
        val phase = _uiState.value.installPhase
        if (phase is UpdateInstallPhase.Downloading ||
            phase is UpdateInstallPhase.NeedsInstallPermission ||
            phase is UpdateInstallPhase.ReadyToInstall
        ) {
            launchInitialized = true
            return
        }
        launchInitialized = true
        kotlinx.coroutines.withContext(ioDispatcher) {
            apkInstaller.cleanStaleUpdateApks()
        }
    }

    suspend fun checkForUpdatesIfDue() {
        if (activeCheckJob?.isActive == true || _uiState.value.isCheckingManual) return
        checkMutex.withLock {
            if (!throttleStore.isCheckDue()) return
            when (val result = releaseCheckClient.fetchLatest(currentVersionName)) {
                is LatestReleaseCheckResult.UpdateAvailable -> {
                    throttleStore.recordCheckCompleted()
                    _uiState.update { state ->
                        state.copy(
                            availableRelease = result.release,
                            installPhase = resolveInstallPhaseForRelease(state, result.release.tagName),
                        )
                    }
                }
                LatestReleaseCheckResult.UpToDate -> {
                    throttleStore.recordCheckCompleted()
                    _uiState.update { state ->
                        if (state.installPhase is UpdateInstallPhase.Downloading) {
                            state
                        } else {
                            state.copy(availableRelease = null)
                        }
                    }
                }
                LatestReleaseCheckResult.Offline,
                is LatestReleaseCheckResult.Failed,
                -> Unit
            }
        }
    }

    fun checkForUpdatesNow() {
        if (activeCheckJob?.isActive == true) return
        activeCheckJob = controllerScope.launch {
            runManualCheck()
        }
    }

    suspend fun runManualCheck() {
        checkMutex.withLock {
            _uiState.update {
                it.copy(
                    isCheckingManual = true,
                    manualCheckStatus = ManualCheckStatus.Checking,
                )
            }
            when (val result = releaseCheckClient.fetchLatest(currentVersionName)) {
                is LatestReleaseCheckResult.UpdateAvailable -> {
                    throttleStore.recordCheckCompleted()
                    _uiState.update { state ->
                        state.copy(
                            isCheckingManual = false,
                            manualCheckStatus = ManualCheckStatus.UpdateFound(result.release.tagName),
                            availableRelease = result.release,
                            installPhase = resolveInstallPhaseForRelease(state, result.release.tagName),
                            bannerDismissedForSession = false,
                            showDialog = true,
                        )
                    }
                }
                LatestReleaseCheckResult.UpToDate -> {
                    throttleStore.recordCheckCompleted()
                    _uiState.update {
                        it.copy(
                            isCheckingManual = false,
                            manualCheckStatus = ManualCheckStatus.UpToDate,
                            availableRelease = null,
                        )
                    }
                }
                LatestReleaseCheckResult.Offline -> {
                    _uiState.update {
                        it.copy(
                            isCheckingManual = false,
                            manualCheckStatus = ManualCheckStatus.Error(
                                message = UpdateErrorKind.OFFLINE.defaultMessage,
                                kind = UpdateErrorKind.OFFLINE,
                            ),
                        )
                    }
                }
                is LatestReleaseCheckResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isCheckingManual = false,
                            manualCheckStatus = ManualCheckStatus.Error(
                                message = result.message,
                                kind = result.kind,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun dismissBannerForSession() {
        _uiState.update { it.copy(bannerDismissedForSession = true) }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableRelease == null) return
        _uiState.update { it.copy(showDialog = true) }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showDialog = false) }
    }

    fun startDownloadAndInstall() {
        val release = _uiState.value.availableRelease ?: return
        if (activeDownloadJob?.isActive == true) return
        activeDownloadJob = controllerScope.launch {
            runDownloadAndInstall(release)
        }
    }

    suspend fun runDownloadAndInstall(release: AvailableRelease) {
        downloadMutex.withLock {
            val targetApk = apkInstaller.targetApkFile()
            _uiState.update {
                it.copy(
                    installPhase = UpdateInstallPhase.Downloading(
                        percent = null,
                        bytesRead = 0L,
                        totalBytes = release.apkSizeBytes,
                    ),
                )
            }
            try {
                val result = apkDownloader.downloadApk(
                    release = release,
                    destinationFile = targetApk,
                ) { bytesRead, totalBytes, percent ->
                    _uiState.update { state ->
                        if (state.installPhase is UpdateInstallPhase.Downloading) {
                            state.copy(
                                installPhase = UpdateInstallPhase.Downloading(
                                    percent = percent,
                                    bytesRead = bytesRead,
                                    totalBytes = totalBytes,
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }

                when (result) {
                    is ApkDownloadResult.Success -> proceedToInstall(result.apkFile, launchSettingsIfDenied = true)
                    ApkDownloadResult.Offline -> {
                        _uiState.update {
                            it.copy(
                                installPhase = UpdateInstallPhase.Error(
                                    message = UpdateErrorKind.OFFLINE.defaultMessage,
                                    kind = UpdateErrorKind.OFFLINE,
                                ),
                            )
                        }
                    }
                    is ApkDownloadResult.InvalidApk -> {
                        _uiState.update {
                            it.copy(
                                installPhase = UpdateInstallPhase.Error(
                                    message = result.reason,
                                    kind = UpdateErrorKind.INVALID_APK,
                                ),
                            )
                        }
                    }
                    is ApkDownloadResult.Failed -> {
                        _uiState.update {
                            it.copy(
                                installPhase = UpdateInstallPhase.Error(
                                    message = result.message,
                                    kind = result.kind,
                                ),
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                withContext(NonCancellable + ioDispatcher) {
                    apkInstaller.cleanStaleUpdateApks()
                }
                throw ce
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _uiState.update { it.copy(installPhase = UpdateInstallPhase.Idle) }
    }

    private fun resolveInstallPhaseForRelease(
        state: AppUpdateUiState,
        newTagName: String,
    ): UpdateInstallPhase {
        val isNewerOrDifferentTag = state.availableRelease?.tagName != newTagName
        return if (isNewerOrDifferentTag && state.installPhase !is UpdateInstallPhase.Downloading) {
            UpdateInstallPhase.Idle
        } else {
            state.installPhase
        }
    }

    fun requestInstallPermission(): Boolean {
        val phase = _uiState.value.installPhase
        val apkFile = when (phase) {
            is UpdateInstallPhase.NeedsInstallPermission -> phase.apkFile
            is UpdateInstallPhase.ReadyToInstall -> phase.apkFile
            else -> return false
        }
        if (apkInstaller.canRequestPackageInstalls()) {
            proceedToInstall(apkFile, launchSettingsIfDenied = false)
            return true
        }
        apkInstaller.launchUnknownSourcesSettings()
        return false
    }

    fun launchReadyApkInstall() {
        val apkFile = when (val phase = _uiState.value.installPhase) {
            is UpdateInstallPhase.ReadyToInstall -> phase.apkFile
            is UpdateInstallPhase.NeedsInstallPermission -> phase.apkFile
            else -> return
        }
        proceedToInstall(apkFile, launchSettingsIfDenied = true)
    }

    fun onReturnFromInstallPermission() {
        val phase = _uiState.value.installPhase as? UpdateInstallPhase.NeedsInstallPermission ?: return
        if (!apkInstaller.canRequestPackageInstalls()) return
        if (!phase.apkFile.isFile) {
            _uiState.update {
                it.copy(
                    installPhase = UpdateInstallPhase.Error(
                        message = UpdateErrorKind.INVALID_APK.defaultMessage,
                        kind = UpdateErrorKind.INVALID_APK,
                    ),
                )
            }
            return
        }
        proceedToInstall(phase.apkFile, launchSettingsIfDenied = false)
    }

    private fun proceedToInstall(apkFile: File, launchSettingsIfDenied: Boolean) {
        if (!apkInstaller.canRequestPackageInstalls()) {
            _uiState.update {
                it.copy(installPhase = UpdateInstallPhase.NeedsInstallPermission(apkFile))
            }
            if (launchSettingsIfDenied) {
                apkInstaller.launchUnknownSourcesSettings()
            }
            return
        }

        _uiState.update {
            it.copy(installPhase = UpdateInstallPhase.ReadyToInstall(apkFile))
        }
        if (!apkInstaller.launchApkInstaller(apkFile)) {
            _uiState.update {
                it.copy(
                    installPhase = UpdateInstallPhase.Error(
                        message = UpdateErrorKind.INSTALL_LAUNCH_FAILED.defaultMessage,
                        kind = UpdateErrorKind.INSTALL_LAUNCH_FAILED,
                    ),
                )
            }
        }
    }
}

/** Process-scoped singleton registry so active update downloads and state survive rotation. */
object AppUpdaterRegistry {
    @Volatile
    private var instance: AppUpdateController? = null

    fun get(context: Context): AppUpdateController {
        return instance ?: synchronized(this) {
            instance ?: createDefault(context.applicationContext).also { instance = it }
        }
    }

    private fun createDefault(appContext: Context): AppUpdateController {
        val connectivityChecker = AndroidNetworkConnectivityChecker(appContext)
        val proxyBaseUrl = BuildConfig.PROXY_BASE_URL.trim().trimEnd('/')
        val verifier = AndroidApkPackageVerifier(appContext)
        val downloader = ProxyApkUpdateDownloader(
            connectivityChecker = connectivityChecker,
            verifier = verifier,
        )
        val releaseCheckClient = ProxyReleaseCheckClient(
            proxyBaseUrl = proxyBaseUrl,
            connectivityChecker = connectivityChecker,
        )
        val throttleStore = DataStoreUpdateThrottleStore.fromContext(appContext)
        val installer = AndroidApkInstallLauncher(appContext)
        return AppUpdateController(
            currentVersionName = BuildConfig.VERSION_NAME,
            releaseCheckClient = releaseCheckClient,
            throttleStore = throttleStore,
            apkDownloader = downloader,
            apkInstaller = installer,
        )
    }
}
