package me.htetoowai.latkwat.updater

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.handwriting.NetworkConnectivityChecker
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Semantic error categories for localized Compose UI display without requiring Context in controller. */
enum class UpdateErrorKind(val defaultMessage: String) {
    OFFLINE("No internet connection"),
    CHECK_FAILED("Update check failed"),
    INVALID_APK("Invalid or corrupt APK"),
    DOWNLOAD_FAILED("Update download failed"),
    INSTALL_LAUNCH_FAILED("Could not launch package installer"),
}

sealed interface LatestReleaseCheckResult {
    data class UpdateAvailable(val release: AvailableRelease) : LatestReleaseCheckResult
    data object UpToDate : LatestReleaseCheckResult
    data object Offline : LatestReleaseCheckResult
    data class Failed(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.CHECK_FAILED,
    ) : LatestReleaseCheckResult
}

sealed interface ApkDownloadResult {
    data class Success(val apkFile: File) : ApkDownloadResult
    data object Offline : ApkDownloadResult
    data class InvalidApk(val reason: String) : ApkDownloadResult
    data class Failed(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.DOWNLOAD_FAILED,
    ) : ApkDownloadResult
}

interface ReleaseCheckClient {
    suspend fun fetchLatest(currentVersionName: String): LatestReleaseCheckResult
}

interface ApkPackageVerifier {
    fun verify(apkFile: File): Boolean
}

interface ApkUpdateDownloader {
    suspend fun downloadApk(
        release: AvailableRelease,
        destinationFile: File,
        onProgress: (bytesRead: Long, totalBytes: Long?, percent: Int?) -> Unit,
    ): ApkDownloadResult
}

/** Checks `${PROXY_BASE_URL}/latest` via [HttpURLConnection] with 15s/15s timeouts. */
internal class ProxyReleaseCheckClient(
    private val proxyBaseUrl: String,
    private val connectivityChecker: NetworkConnectivityChecker,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val allowInsecureLocalhostForTest: Boolean = false,
) : ReleaseCheckClient {

    override suspend fun fetchLatest(currentVersionName: String): LatestReleaseCheckResult =
        withContext(ioDispatcher) {
            if (!connectivityChecker.isOnline()) {
                return@withContext LatestReleaseCheckResult.Offline
            }
            val cleanBase = proxyBaseUrl.trim().trimEnd('/')
            val endpoint = parseAllowedHttpsUrl(
                rawUrl = "$cleanBase/latest",
                allowInsecureLocalhost = allowInsecureLocalhostForTest,
            ) ?: return@withContext LatestReleaseCheckResult.Failed("Invalid proxy URL")

            var connection: HttpURLConnection? = null
            try {
                connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = CHECK_TIMEOUT_MS
                    readTimeout = CHECK_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LatKwat-Android/$currentVersionName")
                }
                val code = connection.responseCode
                when (code) {
                    HttpURLConnection.HTTP_NOT_FOUND -> LatestReleaseCheckResult.UpToDate
                    HttpURLConnection.HTTP_OK -> {
                        val contentLength = connection.contentLengthLong
                        if (contentLength > MAX_LATEST_JSON_BYTES) {
                            return@withContext LatestReleaseCheckResult.Failed("Release metadata exceeds size limit")
                        }
                        val body = connection.inputStream.use { stream ->
                            readBoundedUtf8Text(stream, MAX_LATEST_JSON_BYTES)
                        } ?: return@withContext LatestReleaseCheckResult.Failed("Release metadata exceeds size limit")
                        val parsed = GitHubReleaseParser.parseLatestRelease(body)
                            ?: return@withContext LatestReleaseCheckResult.Failed("Malformed release JSON")
                        val available = GitHubReleaseParser.toAvailableRelease(
                            release = parsed,
                            currentVersionName = currentVersionName,
                            proxyBaseUrl = cleanBase,
                        )
                        if (available != null) {
                            LatestReleaseCheckResult.UpdateAvailable(available)
                        } else {
                            LatestReleaseCheckResult.UpToDate
                        }
                    }
                    else -> LatestReleaseCheckResult.Failed("HTTP $code")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (io: IOException) {
                LatestReleaseCheckResult.Failed(io.message ?: "Network error")
            } finally {
                connection?.disconnect()
            }
        }

    companion object {
        const val CHECK_TIMEOUT_MS = 15_000
        const val MAX_LATEST_JSON_BYTES = 1L * 1024L * 1024L

        private fun readBoundedUtf8Text(input: InputStream, maxBytes: Long): String? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}

/** Verifies ZIP local file header (`PK\x03\x04`) and Android archive package ID match. */
class AndroidApkPackageVerifier(
    context: Context,
    private val expectedPackageName: String = context.packageName,
    private val maxApkBytes: Long = MAX_APK_BYTES,
) : ApkPackageVerifier {

    private val appContext = context.applicationContext

    override fun verify(apkFile: File): Boolean {
        if (!isValidZipSizedFile(apkFile, maxApkBytes)) return false
        val packageManager = appContext.packageManager
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }
        return packageInfo?.packageName == expectedPackageName
    }

    companion object {
        const val MAX_APK_BYTES = 100L * 1024L * 1024L

        fun isValidZipSizedFile(file: File, maxBytes: Long = MAX_APK_BYTES): Boolean {
            if (!file.isFile) return false
            val len = file.length()
            if (len < 4L || len > maxBytes) return false
            return hasZipMagicHeader(file)
        }

        fun hasZipMagicHeader(file: File): Boolean {
            return try {
                val header = ByteArray(4)
                val read = file.inputStream().use { it.read(header) }
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            } catch (_: IOException) {
                false
            }
        }
    }
}

/** Streams release APKs from `${PROXY_BASE_URL}/download/<tag>/<apk>` into `destinationFile`. */
internal class ProxyApkUpdateDownloader(
    private val connectivityChecker: NetworkConnectivityChecker,
    private val verifier: ApkPackageVerifier,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val allowInsecureLocalhostForTest: Boolean = false,
    private val maxApkBytes: Long = AndroidApkPackageVerifier.MAX_APK_BYTES,
) : ApkUpdateDownloader {

    override suspend fun downloadApk(
        release: AvailableRelease,
        destinationFile: File,
        onProgress: (bytesRead: Long, totalBytes: Long?, percent: Int?) -> Unit,
    ): ApkDownloadResult = withContext(ioDispatcher) {
        if (!connectivityChecker.isOnline()) {
            return@withContext ApkDownloadResult.Offline
        }
        val parentDir = destinationFile.parentFile
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            return@withContext ApkDownloadResult.Failed("Could not prepare update cache directory")
        }
        val partFile = File(parentDir, "${destinationFile.name}.part")
        partFile.delete()

        var connection: HttpURLConnection? = null
        var cancelWatcher: Job? = null
        var transferFinished = false
        try {
            val url = parseAllowedHttpsUrl(
                rawUrl = release.downloadUrl,
                allowInsecureLocalhost = allowInsecureLocalhostForTest,
            ) ?: return@withContext ApkDownloadResult.Failed("Invalid APK download URL")

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
            }
            val activeConnection = connection
            cancelWatcher = launch(start = CoroutineStart.ATOMIC) {
                try {
                    awaitCancellation()
                } catch (ce: CancellationException) {
                    if (!transferFinished) {
                        activeConnection.disconnect()
                    }
                    throw ce
                }
            }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext ApkDownloadResult.Failed("HTTP $code")
            }

            val headerTotalBytes = connection.contentLengthLong.takeIf { it > 0L }
            val knownTotalBytes = headerTotalBytes ?: release.apkSizeBytes?.takeIf { it > 0L }
            if (knownTotalBytes != null && knownTotalBytes > maxApkBytes) {
                return@withContext ApkDownloadResult.InvalidApk("APK exceeds 100 MB safety limit")
            }

            var bytesRead = 0L
            var lastReportedBytes = 0L
            var lastReportedPercent = -1
            val buffer = ByteArray(IO_BUFFER_SIZE)

            connection.inputStream.buffered().use { input ->
                partFile.outputStream().buffered().use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        bytesRead += read
                        if (bytesRead > maxApkBytes) {
                            throw IOException("Downloaded APK exceeds maximum allowed size")
                        }
                        output.write(buffer, 0, read)

                        val percent = knownTotalBytes?.let { total ->
                            ((bytesRead * 100L) / total).toInt().coerceIn(0, 100)
                        }
                        val stepReached = (bytesRead - lastReportedBytes) >= PROGRESS_BYTE_STEP
                        val percentChanged = percent != null && percent != lastReportedPercent
                        if (stepReached || percentChanged) {
                            lastReportedBytes = bytesRead
                            if (percent != null) lastReportedPercent = percent
                            onProgress(bytesRead, knownTotalBytes, percent)
                        }
                    }
                    output.flush()
                }
            }

            onProgress(bytesRead, knownTotalBytes ?: bytesRead, 100)

            if (!verifier.verify(partFile)) {
                partFile.delete()
                return@withContext ApkDownloadResult.InvalidApk("Downloaded file failed APK verification")
            }

            if (destinationFile.exists() && !destinationFile.delete()) {
                partFile.delete()
                return@withContext ApkDownloadResult.Failed("Could not replace previous update APK")
            }
            if (!partFile.renameTo(destinationFile)) {
                partFile.copyTo(destinationFile, overwrite = true)
                partFile.delete()
            }
            ApkDownloadResult.Success(destinationFile)
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (io: IOException) {
            partFile.delete()
            coroutineContext.ensureActive()
            ApkDownloadResult.Failed(io.message ?: "Download failed")
        } finally {
            transferFinished = true
            cancelWatcher?.cancel()
            connection?.disconnect()
        }
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 30_000
        const val READ_TIMEOUT_MS = 60_000
        private const val IO_BUFFER_SIZE = 8192
        private const val PROGRESS_BYTE_STEP = 65_536L
    }
}

internal fun parseAllowedHttpsUrl(rawUrl: String, allowInsecureLocalhost: Boolean): URL? {
    val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return null
    val scheme = parsed.protocol.lowercase()
    val host = parsed.host.lowercase()
    val isHttps = scheme == "https"
    val isAllowedLocalhost = allowInsecureLocalhost &&
        scheme == "http" &&
        (host == "127.0.0.1" || host == "localhost")
    return if (isHttps || isAllowedLocalhost) parsed else null
}
