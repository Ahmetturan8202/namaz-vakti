package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class UpdateManifestInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String
)

@JsonClass(generateAdapter = true)
internal data class RawUpdateManifestDto(
    val versionCode: Int? = null,
    val versionName: String? = null,
    val apkUrl: String? = null,
    val sha256: String? = null,
    val notes: String? = null
)

object UpdateRepository {

    private const val TAG = "UpdateRepository"

    private val moshi: Moshi by lazy { Moshi.Builder().build() }
    private val manifestAdapter by lazy { moshi.adapter(RawUpdateManifestDto::class.java) }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun isUpdaterConfigured(manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL): Boolean {
        return manifestUrl.isNotBlank()
    }

    fun isUpdateAvailable(
        manifest: UpdateManifestInfo,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        return manifest.versionCode > currentVersionCode
    }

    fun parseManifest(json: String): UpdateManifestInfo? {
        if (json.isBlank()) return null
        return try {
            val dto = manifestAdapter.fromJson(json) ?: return null
            val versionCode = dto.versionCode ?: -1
            val versionName = dto.versionName.orEmpty().trim()
            val apkUrl = dto.apkUrl.orEmpty().trim()
            val sha256 = dto.sha256.orEmpty().trim().lowercase(Locale.US)
            val notes = dto.notes.orEmpty().trim()

            if (versionCode <= 0 || versionName.isBlank() || apkUrl.isBlank()) {
                return null
            }
            if (!apkUrl.startsWith("https://") && !apkUrl.startsWith("http://")) {
                return null
            }

            UpdateManifestInfo(
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                sha256 = sha256,
                notes = notes
            )
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Failed to parse update manifest JSON", e) }
            null
        }
    }

    fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean {
        val normalizedExpected = expectedHex.trim().lowercase(Locale.US)
        if (normalizedExpected.length != 64) return false
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val actualHex = digest.joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                actualHex.toByteArray(Charsets.US_ASCII),
                normalizedExpected.toByteArray(Charsets.US_ASCII)
            )
        } catch (_: Exception) {
            false
        }
    }

    fun verifySha256(input: InputStream, expectedHex: String): Boolean {
        val normalizedExpected = expectedHex.trim().lowercase(Locale.US)
        if (normalizedExpected.length != 64) return false
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                md.update(buffer, 0, read)
            }
            val actualHex = md.digest().joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                actualHex.toByteArray(Charsets.US_ASCII),
                normalizedExpected.toByteArray(Charsets.US_ASCII)
            )
        } catch (_: Exception) {
            false
        }
    }

    fun verifyFileSha256(file: File, expectedHex: String): Boolean {
        if (!file.exists() || !file.isFile) return false
        return try {
            file.inputStream().use { verifySha256(it, expectedHex) }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks UPDATE_MANIFEST_URL using OkHttp (following redirects) and returns [UpdateManifestInfo]
     * only if `versionCode > currentVersionCode`. Returns null silently on network or parse failure.
     */
    suspend fun checkForUpdate(
        context: Context,
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        respectWifiConstraint: Boolean = false
    ): UpdateManifestInfo? = withContext(Dispatchers.IO) {
        if (manifestUrl.isBlank()) return@withContext null
        if (respectWifiConstraint && !isOnUnmeteredOrWifi(context)) {
            return@withContext null
        }

        try {
            val request = Request.Builder()
                .url(manifestUrl)
                .header("Accept", "application/json")
                .build()
            val bodyText = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()
            } ?: return@withContext null

            UpdatePreferences.recordCheckCompleted(context)

            val info = parseManifest(bodyText) ?: return@withContext null
            if (isUpdateAvailable(info, currentVersionCode)) info else null
        } catch (e: Exception) {
            Log.d(TAG, "Update check skipped silently: ${e.message}")
            null
        }
    }

    fun isOnUnmeteredOrWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            !cm.isActiveNetworkMetered
    }

    fun isConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Creator Program-compliant external update handoff using zero-permission ACTION_VIEW Intent.
     * Opens the GitHub Release page / download link in the user's browser without requesting
     * REQUEST_INSTALL_PACKAGES or invoking PackageInstaller inside the app.
     */
    fun buildExternalUpdateIntent(info: UpdateManifestInfo): Intent? {
        val targetUrl = resolveExternalReleaseUrl(info) ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun resolveExternalReleaseUrl(info: UpdateManifestInfo): String? {
        val raw = info.apkUrl.trim()
        if (!raw.startsWith("https://") && !raw.startsWith("http://")) return null
        val githubDownloadRegex = Regex("""^(https://github\.com/[^/]+/[^/]+)/releases/download/([^/]+)/.+$""")
        val match = githubDownloadRegex.matchEntire(raw)
        if (match != null) {
            val repoBase = match.groupValues[1]
            val tag = match.groupValues[2]
            return "$repoBase/releases/tag/$tag"
        }
        return raw
    }

    fun openExternalUpdate(context: Context, info: UpdateManifestInfo): Boolean {
        val intent = buildExternalUpdateIntent(info) ?: return false
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open external update URL", e)
            false
        }
    }
}
