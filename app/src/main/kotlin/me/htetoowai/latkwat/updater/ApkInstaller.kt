package me.htetoowai.latkwat.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Abstraction for install-permission checks, cache cleanup, and FileProvider APK installation. */
interface ApkInstallLauncher {
    fun canRequestPackageInstalls(): Boolean
    fun buildUnknownSourcesSettingsIntent(): Intent
    fun launchUnknownSourcesSettings(): Boolean
    fun launchApkInstaller(apkFile: File): Boolean
    fun targetApkFile(): File
    fun cleanStaleUpdateApks()
}

/** Android implementation using `cacheDir/updates/latkwat-update.apk` and `${packageName}.fileprovider`. */
class AndroidApkInstallLauncher(
    context: Context,
) : ApkInstallLauncher {

    private val appContext = context.applicationContext

    override fun canRequestPackageInstalls(): Boolean =
        appContext.packageManager.canRequestPackageInstalls()

    override fun buildUnknownSourcesSettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${appContext.packageName}"),
    )

    override fun launchUnknownSourcesSettings(): Boolean {
        return try {
            val intent = buildUnknownSourcesSettingsIntent()
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    override fun launchApkInstaller(apkFile: File): Boolean {
        if (!apkFile.isFile) return false
        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    override fun targetApkFile(): File {
        val dir = File(appContext.cacheDir, UPDATES_DIR_NAME)
        return File(dir, TARGET_APK_FILE_NAME)
    }

    override fun cleanStaleUpdateApks() {
        val dir = File(appContext.cacheDir, UPDATES_DIR_NAME)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    companion object {
        const val UPDATES_DIR_NAME = "updates"
        const val TARGET_APK_FILE_NAME = "latkwat-update.apk"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
