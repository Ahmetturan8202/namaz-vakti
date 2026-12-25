package com.example.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface UpdateFlowState {
    data object Idle : UpdateFlowState
    data class Available(val info: UpdateManifestInfo) : UpdateFlowState
    data class WifiRequired(val info: UpdateManifestInfo) : UpdateFlowState
    data class NeedsUnknownSourcesPermission(val info: UpdateManifestInfo) : UpdateFlowState
    data class Downloading(
        val info: UpdateManifestInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateFlowState
    data class Verifying(val info: UpdateManifestInfo) : UpdateFlowState
    data class Installing(val info: UpdateManifestInfo) : UpdateFlowState
    data class ErrorFallback(val info: UpdateManifestInfo, val message: String) : UpdateFlowState
}

object UpdateInstaller {

    private const val TAG = "UpdateInstaller"
    private const val UPDATES_SUBDIR = "updates"
    const val ACTION_INSTALL_RESULT = "com.example.data.update.ACTION_INSTALL_RESULT"
    const val EXTRA_VERSION_CODE = "extra_version_code"
    const val EXTRA_VERSION_NAME = "extra_version_name"
    const val EXTRA_APK_URL = "extra_apk_url"
    const val EXTRA_SHA256 = "extra_sha256"
    const val EXTRA_NOTES = "extra_notes"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadLock = Any()
    @Volatile
    private var downloadJob: Job? = null
    @Volatile
    private var activeCall: Call? = null

    private val _flowState = MutableStateFlow<UpdateFlowState>(UpdateFlowState.Idle)
    val flowState: StateFlow<UpdateFlowState> = _flowState.asStateFlow()

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun showAvailableDialog(info: UpdateManifestInfo) {
        if (_flowState.value is UpdateFlowState.Downloading ||
            _flowState.value is UpdateFlowState.Verifying ||
            _flowState.value is UpdateFlowState.Installing
        ) {
            return
        }
        _flowState.value = UpdateFlowState.Available(info)
    }

    fun dismiss() {
        cancelActiveDownload()
        _flowState.value = UpdateFlowState.Idle
    }

    private fun cancelActiveDownload() {
        synchronized(downloadLock) {
            activeCall?.cancel()
            activeCall = null
            downloadJob?.cancel()
            downloadJob = null
        }
    }

    internal fun hasSufficientStorage(
        usableBytes: Long,
        contentLength: Long,
        minBufferBytes: Long = 16L * 1024L * 1024L
    ): Boolean {
        if (usableBytes <= 0L) return false
        val requiredBytes = if (contentLength > 0L) {
            contentLength + minBufferBytes
        } else {
            minBufferBytes
        }
        return usableBytes >= requiredBytes
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun startDownloadAndInstall(
        context: Context,
        info: UpdateManifestInfo,
        bypassWifiCheck: Boolean = false
    ) {
        val appContext = context.applicationContext

        if (!bypassWifiCheck &&
            UpdatePreferences.isWifiOnlyEnabled(appContext) &&
            !UpdateRepository.isOnUnmeteredOrWifi(appContext)
        ) {
            _flowState.value = UpdateFlowState.WifiRequired(info)
            return
        }

        if (!canInstallPackages(appContext)) {
            _flowState.value = UpdateFlowState.NeedsUnknownSourcesPermission(info)
            return
        }

        synchronized(downloadLock) {
            activeCall?.cancel()
            activeCall = null
            downloadJob?.cancel()
            downloadJob = scope.launch {
                try {
                    cleanupOldApks(appContext)
                    _flowState.value = UpdateFlowState.Downloading(info, 0f, 0L, -1L)

                    val apkFile = downloadApk(appContext, info)
                    if (apkFile == null) {
                        _flowState.value = UpdateFlowState.ErrorFallback(
                            info = info,
                            message = "APK indirilemedi. Tarayıcı üzerinden indirme açılıyor."
                        )
                        openBrowserFallback(appContext, info)
                        return@launch
                    }

                    _flowState.value = UpdateFlowState.Verifying(info)
                    val shaValid = verifyDownloadedApkOrDelete(apkFile, info.sha256)
                    if (!shaValid) {
                        _flowState.value = UpdateFlowState.ErrorFallback(
                            info = info,
                            message = "Dosya doğrulaması (SHA-256) başarısız oldu. İndirilen dosya silindi."
                        )
                        openBrowserFallback(appContext, info)
                        return@launch
                    }

                    _flowState.value = UpdateFlowState.Installing(info)
                    installWithPackageInstaller(appContext, apkFile, info)
                } catch (_: CancellationException) {
                    cleanupOldApks(appContext)
                    _flowState.value = UpdateFlowState.Idle
                } catch (e: Exception) {
                    Log.w(TAG, "Update download/install failed, falling back to browser", e)
                    cleanupOldApks(appContext)
                    _flowState.value = UpdateFlowState.ErrorFallback(
                        info = info,
                        message = "Kurulum başlatılamadı. Tarayıcı üzerinden indiriliyor."
                    )
                    openBrowserFallback(appContext, info)
                }
            }
        }
    }

    private suspend fun downloadApk(context: Context, info: UpdateManifestInfo): File? {
        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
        val partFile = File(updatesDir, "namaz-vakti-${info.versionCode}.apk.part")
        val finalFile = File(updatesDir, "namaz-vakti-${info.versionCode}.apk")
        if (partFile.exists()) partFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val request = Request.Builder()
            .url(info.apkUrl)
            .build()

        val call = downloadClient.newCall(request)
        synchronized(downloadLock) {
            activeCall = call
        }
        var expectedLength = -1L
        var downloadedBytes = 0L
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return null
                }
                val body = response.body ?: return null
                expectedLength = body.contentLength()
                if (!hasSufficientStorage(updatesDir.usableSpace, expectedLength)) {
                    Log.w(TAG, "Insufficient storage for APK download (usable=${updatesDir.usableSpace}, contentLength=$expectedLength)")
                    return null
                }

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        var lastReportTime = 0L
                        while (input.read(buffer).also { read = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportTime >= 120L || (expectedLength > 0 && downloadedBytes >= expectedLength)) {
                                lastReportTime = now
                                val progress = if (expectedLength > 0L) {
                                    (downloadedBytes.toFloat() / expectedLength.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                _flowState.value = UpdateFlowState.Downloading(
                                    info = info,
                                    progress = progress,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = expectedLength
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }
        } catch (e: CancellationException) {
            if (partFile.exists()) partFile.delete()
            throw e
        } catch (e: Exception) {
            if (partFile.exists()) partFile.delete()
            throw e
        } finally {
            synchronized(downloadLock) {
                if (activeCall === call) {
                    activeCall = null
                }
            }
        }

        if (!partFile.exists() || partFile.length() <= 0L) {
            partFile.delete()
            return null
        }

        if (expectedLength > 0L && downloadedBytes < expectedLength) {
            Log.w(TAG, "Truncated APK download ($downloadedBytes / $expectedLength bytes)")
            partFile.delete()
            return null
        }

        return if (partFile.renameTo(finalFile)) {
            finalFile
        } else {
            try {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
                finalFile
            } catch (e: Exception) {
                if (finalFile.exists()) finalFile.delete()
                if (partFile.exists()) partFile.delete()
                throw e
            }
        }
    }

    @VisibleForTesting
    fun verifyDownloadedApkOrDelete(file: File, expectedSha256: String): Boolean {
        val ok = UpdateRepository.verifyFileSha256(file, expectedSha256)
        if (!ok && file.exists()) {
            file.delete()
        }
        return ok
    }

    private fun installWithPackageInstaller(
        context: Context,
        apkFile: File,
        info: UpdateManifestInfo
    ) {
        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = packageInstaller.createSession(params)
        try {
            packageInstaller.openSession(sessionId).use { session ->
                val apkSize = apkFile.length()
                session.openWrite("base.apk", 0L, apkSize).use { out ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                    session.fsync(out)
                }

                val resultIntent = Intent(context, UpdateInstallResultReceiver::class.java).apply {
                    action = ACTION_INSTALL_RESULT
                    putExtra(EXTRA_VERSION_CODE, info.versionCode)
                    putExtra(EXTRA_VERSION_NAME, info.versionName)
                    putExtra(EXTRA_APK_URL, info.apkUrl)
                    putExtra(EXTRA_SHA256, info.sha256)
                    putExtra(EXTRA_NOTES, info.notes)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val statusPendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    resultIntent,
                    flags
                )
                session.commit(statusPendingIntent.intentSender)
            }
        } catch (e: Exception) {
            runCatching { packageInstaller.abandonSession(sessionId) }
            throw e
        }
    }

    fun cleanupOldApks(context: Context) {
        runCatching {
            val updatesDir = File(context.cacheDir, UPDATES_SUBDIR)
            if (!updatesDir.exists() || !updatesDir.isDirectory) return
            updatesDir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }
    }

    fun openBrowserFallback(context: Context, info: UpdateManifestInfo): Boolean {
        val apkIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(apkIntent)
            true
        } catch (_: Exception) {
            UpdateRepository.openExternalUpdate(context, info)
        }
    }

    internal fun onInstallSucceeded(context: Context) {
        cleanupOldApks(context)
        _flowState.value = UpdateFlowState.Idle
    }

    internal fun onInstallFailed(
        context: Context,
        info: UpdateManifestInfo?,
        status: Int
    ) {
        cleanupOldApks(context)
        when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                UpdateNotifier.showConflictReinstallNotification(context, info)
            }
            else -> {
                if (info != null) {
                    UpdateNotifier.showManualUpdateLinkNotification(context, info)
                }
            }
        }
        _flowState.value = UpdateFlowState.Idle
    }

    @VisibleForTesting
    internal fun setFlowStateForTest(state: UpdateFlowState) {
        _flowState.value = state
    }
}
