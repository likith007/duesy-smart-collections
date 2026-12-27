package com.example.duewhatsapp.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.example.duewhatsapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

data class AppUpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String = "",
    val assetName: String = "DueReminders-update.apk",
    val sha256: String? = null,
    val sizeBytes: Long? = null,
)

/**
 * Self-update checker/downloader.
 *
 * Security model:
 *  - Only release assets from the canonical repository over HTTPS are accepted (including redirects).
 *  - Downloads are streamed to a .part file, size-limited, and checked against the release digest/size
 *    when available; partial downloads are never returned.
 *  - Before installation the APK's package name, higher version code and signing certificate
 *    (SHA-256, rotation-aware) are verified against the installed app via PackageManager.
 */
object UpdateChecker {
    const val MAX_APK_BYTES = 150L * 1024 * 1024
    const val REPO_OWNER = "likith007"
    const val REPO_NAME = "duesy-smart-collections"
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val RELEASES_DOWNLOAD_PREFIX = "/$REPO_OWNER/$REPO_NAME/releases/download/"
    private val ALLOWED_DOWNLOAD_HOSTS = setOf("github.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com")
    private const val MAX_REDIRECTS = 5

    suspend fun checkForUpdate(): AppUpdateInfo? =
        withContext(Dispatchers.IO) {
            val conn =
                (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Duesy/${BuildConfig.VERSION_NAME}")
                }
            try {
                val code = conn.responseCode
                if (code !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                val latest = normalizeVersion(tag)
                val current = normalizeVersion(BuildConfig.VERSION_NAME)
                if (!isValidVersion(latest) || !isNewerVersion(latest, current)) return@withContext null

                val assets = json.optJSONArray("assets") ?: return@withContext null
                var chosen: JSONObject? = null
                var chosenUrl: String? = null
                var chosenName = ""
                var bestScore = -1
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    if (name.contains("debug", ignoreCase = true)) continue
                    if (!isAllowedDownloadUrl(url)) continue
                    val size = asset.optLong("size", -1L)
                    if (size > MAX_APK_BYTES) continue
                    var score = 0
                    if (name.contains("release", ignoreCase = true)) score += 2
                    if (name.contains("signed", ignoreCase = true)) score += 1
                    if (score > bestScore) {
                        bestScore = score
                        chosen = asset
                        chosenUrl = url
                        chosenName = name
                    }
                }
                val asset = chosen ?: return@withContext null
                val downloadUrl = chosenUrl ?: return@withContext null
                val digestRaw = asset.optString("digest", "")
                val sha =
                    digestRaw
                        .removePrefix("sha256:")
                        .trim()
                        .lowercase()
                        .takeIf { isValidSha256Hex(it) }
                val size = asset.optLong("size", -1L).takeIf { it > 0L }
                AppUpdateInfo(
                    latestVersion = latest,
                    downloadUrl = downloadUrl,
                    releaseNotes = json.optString("body", "").take(500),
                    assetName = chosenName.ifBlank { "Duesy-$tag-release.apk" },
                    sha256 = sha,
                    sizeBytes = size,
                )
            } finally {
                conn.disconnect()
            }
        }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): File =
        withContext(Dispatchers.IO) {
            require(isAllowedDownloadUrl(info.downloadUrl)) { "Update source is not a trusted GitHub release URL." }
            require(info.sha256 == null || isValidSha256Hex(info.sha256)) { "Release SHA-256 metadata is malformed." }
            require(info.sizeBytes == null || info.sizeBytes in 1..MAX_APK_BYTES) { "Release APK size is not acceptable." }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val safeName = info.assetName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Duesy-update.apk" }
            val target = File(updatesDir, safeName)
            val part = File(updatesDir, "$safeName.part")

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            try {
                var currentUrl = URL(info.downloadUrl)
                var redirects = 0
                var connection: HttpURLConnection? = null
                try {
                    while (true) {
                        openTrustedConnection(currentUrl)
                        connection =
                            (currentUrl.openConnection() as HttpURLConnection).apply {
                                requestMethod = "GET"
                                connectTimeout = 20000
                                readTimeout = 60000
                                instanceFollowRedirects = false
                                setRequestProperty("User-Agent", "Duesy/${BuildConfig.VERSION_NAME}")
                            }
                        val code = connection.responseCode
                        if (code in intArrayOf(301, 302, 303, 307, 308)) {
                            val location = connection.getHeaderField("Location") ?: error("Redirect without a target.")
                            connection.disconnect()
                            val next = URL(currentUrl, location).toString()
                            require(isAllowedDownloadUrl(next)) { "Update redirected to an untrusted location." }
                            redirects++
                            require(redirects <= MAX_REDIRECTS) { "Too many redirects while downloading update." }
                            currentUrl = URL(next)
                            continue
                        }
                        if (code !in 200..299) error("Download failed (HTTP $code)")
                        val total = connection.contentLengthLong
                        if (total > MAX_APK_BYTES) error("Update APK is larger than the allowed limit.")
                        if (total > 0 && info.sizeBytes != null && total != info.sizeBytes) {
                            error("Update size does not match release metadata.")
                        }
                        connection.inputStream.use { input ->
                            FileOutputStream(part).use { out ->
                                val buffer = ByteArray(16 * 1024)
                                var lastProgress = -1
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    downloaded += read
                                    if (downloaded > MAX_APK_BYTES) error("Update APK exceeds the allowed size limit.")
                                    if (info.sizeBytes != null &&
                                        downloaded > info.sizeBytes
                                    ) {
                                        error("Update APK exceeds the expected size.")
                                    }
                                    digest.update(buffer, 0, read)
                                    out.write(buffer, 0, read)
                                    val expectedTotal = total.takeIf { it > 0 } ?: info.sizeBytes
                                    if (expectedTotal != null && expectedTotal > 0) {
                                        val p = ((downloaded * 100) / expectedTotal).toInt().coerceIn(0, 100)
                                        if (p != lastProgress) {
                                            lastProgress = p
                                            onProgress(p)
                                        }
                                    }
                                }
                                out.flush()
                            }
                        }
                        break
                    }
                } finally {
                    connection?.disconnect()
                }
                if (downloaded <= 0L) error("Downloaded file is empty.")
                if (info.sizeBytes != null && downloaded != info.sizeBytes) error("Downloaded size does not match release metadata.")
                if (info.sha256 != null) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(info.sha256, ignoreCase = true)) {
                        error("Downloaded APK failed SHA-256 integrity verification.")
                    }
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                onProgress(100)
                target
            } catch (e: Exception) {
                runCatching { if (part.exists()) part.delete() }
                runCatching { if (target.exists()) target.delete() }
                throw e
            }
        }

    private fun openTrustedConnection(url: URL) {
        require(isAllowedDownloadUrl(url.toString())) { "Update source is not a trusted GitHub release URL." }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent =
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * Verifies a downloaded APK before installation:
     *  - file exists and respects the size limit; SHA-256 matches [expectedSha256] when provided
     *  - package name equals this app's package
     *  - version code is strictly newer than the installed app
     *  - signing certificate SHA-256 intersects the installed app's signing lineage (rotation-aware)
     * Returns null when valid, otherwise a user-presentable error string.
     */
    fun verifyDownloadedApk(
        context: Context,
        apkFile: File,
        expectedSha256: String? = null,
    ): String? =
        runCatching {
            validateLocalApkFile(apkFile, expectedSha256)
                ?: validateApkPackage(context, apkFile)
        }.getOrElse { "Could not verify downloaded APK: ${it.message ?: "unknown error"}" }

    private fun validateLocalApkFile(
        apkFile: File,
        expectedSha256: String?,
    ): String? =
        when {
            !apkFile.exists() || apkFile.length() <= 0L -> "Downloaded APK is missing or empty."
            apkFile.length() > MAX_APK_BYTES -> "Downloaded APK exceeds the allowed size."
            expectedSha256 != null && !isValidSha256Hex(expectedSha256) -> "Release SHA-256 metadata is malformed."
            expectedSha256 != null && !sha256Hex(apkFile).equals(expectedSha256, ignoreCase = true) ->
                "Downloaded APK failed SHA-256 verification."
            else -> null
        }

    private fun validateApkPackage(
        context: Context,
        apkFile: File,
    ): String? {
        val pm = context.packageManager
        val archiveFlags = signingFlags()
        val apkPkg =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(archiveFlags.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, archiveFlags)
            }
        val installed =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(archiveFlags.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, archiveFlags)
            }
        return when {
            apkPkg == null -> "Downloaded APK could not be read."
            apkPkg.packageName != context.packageName -> "Downloaded APK package does not match this app."
            versionCodeOf(apkPkg) <= versionCodeOf(installed) -> "Downloaded APK is not newer than the installed version."
            else -> validateApkSigners(apkPkg, installed)
        }
    }

    private fun validateApkSigners(
        apkPkg: PackageInfo,
        installed: PackageInfo,
    ): String? {
        val apkCerts = signerDigests(apkPkg)
        val installedCerts = signerDigests(installed)
        return when {
            apkCerts.isEmpty() || installedCerts.isEmpty() -> "Could not read APK signing certificates."
            apkCerts.intersect(installedCerts).isEmpty() -> "Downloaded APK signature does not match the installed app."
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    fun installApk(
        context: Context,
        apkFile: File,
        expectedSha256: String? = null,
        expectedVersion: String? = null,
    ) {
        val verifyError = verifyDownloadedApk(context, apkFile, expectedSha256)
        if (verifyError != null) error(verifyError)
        expectedVersion?.takeIf { it.isNotBlank() }?.let { version ->
            val archive =
                runCatching {
                    val flags = signingFlags()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageArchiveInfo(
                            apkFile.absolutePath,
                            PackageManager.PackageInfoFlags.of(flags.toLong()),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
                    }
                }.getOrNull()
            if (archive?.versionName != null && archive.versionName != version) {
                error("Downloaded APK version (${archive.versionName}) does not match release metadata ($version).")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(pkg: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkg.longVersionCode else pkg.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signerDigests(pkg: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return signerDigests(pkg.signingInfo)
        }
        return pkg.signatures?.map { sig -> sha256Hex(sig.toByteArray()) }?.toSet() ?: emptySet()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun signerDigests(info: SigningInfo?): Set<String> {
        if (info == null) return emptySet()
        val signatures = mutableListOf<Signature>()
        info.apkContentsSigners?.let { signatures += it }
        info.signingCertificateHistory?.let { signatures += it }
        return signatures.map { sig -> sha256Hex(sig.toByteArray()) }.toSet()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isValidSha256Hex(value: String?): Boolean = value != null && value.matches(Regex("^[0-9a-fA-F]{64}$"))

    /** Only HTTPS downloads from this repository's GitHub release assets (or GitHub's asset CDN) are allowed. */
    fun isAllowedDownloadUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in ALLOWED_DOWNLOAD_HOSTS) return false
        if (host == "github.com") {
            val path = uri.path ?: return false
            return path.startsWith(RELEASES_DOWNLOAD_PREFIX)
        }
        return true
    }

    fun normalizeVersion(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    fun isValidVersion(version: String): Boolean =
        version.isNotBlank() &&
            version.any { it.isDigit() } &&
            version.matches(Regex("^[0-9]+(\\.[0-9]+)*([-+][A-Za-z0-9.]+)?$"))

    fun isNewerVersion(
        latest: String,
        current: String,
    ): Boolean {
        val l = normalizeVersion(latest).split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        val c = normalizeVersion(current).split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        val max = maxOf(l.size, c.size)
        for (i in 0 until max) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }
}
