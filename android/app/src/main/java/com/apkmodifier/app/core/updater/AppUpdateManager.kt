package com.apkmodifier.app.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.local.prefs.UserPreferences
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.impl.ApkArchiveInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class AvailableAppUpdate(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val downloadUrl: String?,
    val expectedSha256: String?,
    val sizeBytes: Long?,
    val releaseNotes: String?,
    val forceRequired: Boolean
)

sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object Checking : AppUpdateStatus
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val checkedAtEpochMs: Long
    ) : AppUpdateStatus

    data class UpdateAvailable(val update: AvailableAppUpdate) : AppUpdateStatus
    data class Downloading(
        val update: AvailableAppUpdate,
        val progress: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateStatus

    data class ReadyToInstall(
        val update: AvailableAppUpdate,
        val apkFile: File,
        val verifiedSha256: String
    ) : AppUpdateStatus

    data class Error(
        val message: String,
        val retryableUpdate: AvailableAppUpdate? = null
    ) : AppUpdateStatus
}

sealed interface InstallLaunchResult {
    data object LaunchedInstaller : InstallLaunchResult
    data object NeedsInstallPermission : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

class AppUpdateManager(
    private val context: Context,
    private val safeFileHandler: SafeFileHandler,
    private val okHttpClient: OkHttpClient,
    private val preferencesProvider: suspend () -> UserPreferences,
    private val isConnectedProvider: () -> Boolean,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val currentVersionName: String = BuildConfig.VERSION_NAME
) {
    constructor(
        context: Context,
        prefsRepository: UserPreferencesRepository,
        networkMonitor: NetworkMonitor,
        safeFileHandler: SafeFileHandler,
        okHttpClient: OkHttpClient,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ) : this(
        context = context,
        safeFileHandler = safeFileHandler,
        okHttpClient = okHttpClient,
        preferencesProvider = { prefsRepository.preferencesFlow.first() },
        isConnectedProvider = { networkMonitor.isConnected.value },
        currentVersionCode = currentVersionCode,
        currentVersionName = currentVersionName
    )

    private val _status = MutableStateFlow<AppUpdateStatus>(AppUpdateStatus.Idle)
    val status: StateFlow<AppUpdateStatus> = _status.asStateFlow()

    suspend fun checkForUpdates(manual: Boolean = false) {
        val current = _status.value
        if (current is AppUpdateStatus.Downloading) return

        val prefs = preferencesProvider()
        if (prefs.offlineModeForced || !isConnectedProvider()) {
            if (manual) {
                _status.value = AppUpdateStatus.Error("Offline mode is active or network is unavailable.")
            }
            return
        }

        _status.value = AppUpdateStatus.Checking

        runCatching {
            val api = NetworkClientFactory.createCatalogApi(prefs.apiBaseUrl, okHttpClient)
            val response = api.checkUpdates(
                appVersionCode = currentVersionCode,
                catalogVersion = prefs.catalogVersion
            )
            if (!response.success || response.data == null) {
                error(response.error?.message ?: "Failed to check for updates.")
            }

            val dto = response.data
            if (dto.appUpdateAvailable && dto.latestAppVersionCode > currentVersionCode) {
                val info = AvailableAppUpdate(
                    latestVersionCode = dto.latestAppVersionCode,
                    latestVersionName = dto.latestAppVersionName,
                    downloadUrl = dto.apkDownloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) },
                    expectedSha256 = dto.apkSha256?.takeIf { it.matches(SHA256_REGEX) },
                    sizeBytes = dto.apkSizeBytes?.takeIf { it > 0L },
                    releaseNotes = dto.releaseNotes?.takeIf { it.isNotBlank() },
                    forceRequired = dto.forceUpdateRequired
                )
                val cachedApk = findVerifiedCachedApk(info)
                if (cachedApk != null) {
                    val hash = ApkArchiveInspector.computeSha256(cachedApk).orEmpty()
                    _status.value = AppUpdateStatus.ReadyToInstall(info, cachedApk, hash)
                } else {
                    _status.value = AppUpdateStatus.UpdateAvailable(info)
                }
            } else {
                _status.value = AppUpdateStatus.UpToDate(
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        }.onFailure { ex ->
            if (manual) {
                _status.value = AppUpdateStatus.Error(ex.message ?: "Update check failed.")
            } else {
                _status.value = AppUpdateStatus.Idle
            }
        }
    }

    suspend fun downloadUpdate(target: AvailableAppUpdate? = null) {
        val info = target ?: when (val curr = _status.value) {
            is AppUpdateStatus.UpdateAvailable -> curr.update
            is AppUpdateStatus.Error -> curr.retryableUpdate
            is AppUpdateStatus.ReadyToInstall -> {
                if (curr.apkFile.exists()) return
                curr.update
            }
            else -> null
        } ?: return

        val url = info.downloadUrl
        if (url.isNullOrBlank() || !url.startsWith("https://", ignoreCase = true)) {
            _status.value = AppUpdateStatus.Error(
                message = "No valid HTTPS APK download URL is configured for v${info.latestVersionName}.",
                retryableUpdate = info
            )
            return
        }

        val prefs = preferencesProvider()
        if (prefs.offlineModeForced || !isConnectedProvider()) {
            _status.value = AppUpdateStatus.Error(
                message = "Cannot download update while offline.",
                retryableUpdate = info
            )
            return
        }

        _status.value = AppUpdateStatus.Downloading(
            update = info,
            progress = 0f,
            bytesDownloaded = 0L,
            totalBytes = info.sizeBytes ?: -1L
        )

        withContext(Dispatchers.IO) {
            val destFile = targetApkFile(info.latestVersionCode)
            val partFile = File(safeFileHandler.updatesDir, "${destFile.name}.part")
            safeFileHandler.clearDirectoryContents(safeFileHandler.updatesDir)

            runCatching {
                val request = Request.Builder().url(url).build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code} while downloading update package.")
                    }
                    val body = resp.body ?: error("Empty update download response body.")
                    val total = body.contentLength().takeIf { it > 0L } ?: info.sizeBytes ?: -1L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 2)
                            var downloaded = 0L
                            var lastEmitBytes = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (downloaded - lastEmitBytes >= 131_072L || read < buffer.size) {
                                    lastEmitBytes = downloaded
                                    val progress = if (total > 0L) {
                                        (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _status.value = AppUpdateStatus.Downloading(
                                        update = info,
                                        progress = progress,
                                        bytesDownloaded = downloaded,
                                        totalBytes = total
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                val verifiedHash = verifyAndCommitApk(partFile, destFile, info)
                _status.value = AppUpdateStatus.ReadyToInstall(
                    update = info,
                    apkFile = destFile,
                    verifiedSha256 = verifiedHash
                )
            }.onFailure { ex ->
                runCatching { partFile.delete() }
                runCatching { destFile.delete() }
                _status.value = AppUpdateStatus.Error(
                    message = ex.message ?: "Failed to download update.",
                    retryableUpdate = info
                )
            }
        }
    }

    internal fun verifyAndCommitApk(
        partFile: File,
        destFile: File,
        info: AvailableAppUpdate
    ): String {
        if (!partFile.exists() || partFile.length() == 0L) {
            error("Downloaded update file is empty.")
        }

        val summary = ApkArchiveInspector.inspect(partFile)
        if (!summary.isValidZip || !summary.hasAndroidManifest || summary.fileSha256 == null) {
            error("Downloaded file is not a valid Android APK package.")
        }

        if (!info.expectedSha256.isNullOrBlank() &&
            !summary.fileSha256.equals(info.expectedSha256, ignoreCase = true)
        ) {
            error("Update checksum mismatch (expected SHA-256 verification failed).")
        }

        val archivePkg = readPackageNameIfAvailable(partFile)
        if (!archivePkg.isNullOrBlank() && archivePkg != context.packageName) {
            error("Downloaded APK package '$archivePkg' does not match '${context.packageName}'.")
        }

        if (destFile.exists()) destFile.delete()
        if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
        }
        return summary.fileSha256
    }

    fun launchInstaller(activityContext: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return InstallLaunchResult.Failed("Update APK file was removed. Please download again.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activityContext.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activityContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { activityContext.startActivity(permIntent) }
            return InstallLaunchResult.NeedsInstallPermission
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                activityContext,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(installIntent)
            InstallLaunchResult.LaunchedInstaller
        }.getOrElse { ex ->
            InstallLaunchResult.Failed(ex.message ?: "Unable to launch package installer.")
        }
    }

    private fun findVerifiedCachedApk(info: AvailableAppUpdate): File? {
        val candidate = targetApkFile(info.latestVersionCode)
        if (!candidate.exists() || !candidate.isFile) return null
        val summary = ApkArchiveInspector.inspect(candidate)
        if (!summary.isValidZip || !summary.hasAndroidManifest || summary.fileSha256 == null) {
            candidate.delete()
            return null
        }
        if (!info.expectedSha256.isNullOrBlank() &&
            !summary.fileSha256.equals(info.expectedSha256, ignoreCase = true)
        ) {
            candidate.delete()
            return null
        }
        return candidate
    }

    @Suppress("DEPRECATION")
    private fun readPackageNameIfAvailable(apkFile: File): String? {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.packageName
        }.getOrNull()
    }

    private fun targetApkFile(versionCode: Int): File {
        return File(safeFileHandler.updatesDir, "apk_modifier_v$versionCode.apk")
    }

    companion object {
        private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")
    }
}
