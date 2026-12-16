package com.example.update

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.util.LocaleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val publishedAt: String
) {
    val preferredOpenUrl: String
        get() = releasePageUrl.takeIf { it.isNotBlank() } ?: apkDownloadUrl.orEmpty()
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data object MissingRepo : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdateChecker {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000
    private val VALID_SLUG_SEGMENT = Regex("^[A-Za-z0-9._-]+$")
    private val ALLOWED_UPDATE_HOSTS = setOf(
        "github.com",
        "www.github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
            .trim('/')
        if (trimmed.contains('?') || trimmed.contains('#') || trimmed.contains("..")) {
            return ""
        }
        val parts = trimmed.split('/').filter { it.isNotBlank() }
        if (parts.size != 2) return ""
        return if (parts.all { VALID_SLUG_SEGMENT.matches(it) && it != "." && it != ".." }) {
            "${parts[0]}/${parts[1]}"
        } else {
            ""
        }
    }

    fun isTrustedGitHubUrl(rawUrl: String?): Boolean {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isBlank()) return false
        return runCatching {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            scheme == "https" &&
                uri.userInfo.isNullOrEmpty() &&
                host in ALLOWED_UPDATE_HOSTS
        }.getOrDefault(false)
    }

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        context: Context? = null,
        appLanguage: String = "de"
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = normalizeRepoSlug(repoSlug)
        if (cleanRepo.isBlank()) {
            return@withContext UpdateCheckResult.MissingRepo
        }

        val endpoint = "https://api.github.com/repos/$cleanRepo/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Lernstein-Android/$currentVersionName")
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code == 404) {
                val msg = context?.let {
                    LocaleHelper.getString(it, appLanguage, R.string.update_err_not_found, cleanRepo)
                } ?: "No GitHub release found for \"$cleanRepo\"."
                return@withContext UpdateCheckResult.Error(msg)
            }
            if (code !in 200..299) {
                val apiMsg = runCatching { JSONObject(body).optString("message") }.getOrNull()
                val detail = apiMsg?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                val msg = context?.let {
                    LocaleHelper.getString(it, appLanguage, R.string.update_err_http, detail)
                } ?: "Update check failed ($detail)."
                return@withContext UpdateCheckResult.Error(msg)
            }

            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val releaseName = json.optString("name", tagName).trim().ifBlank { tagName }
            val releaseNotes = json.optString("body", "").trim()
            val rawHtmlUrl = json.optString("html_url", "").trim()
            val fallbackReleaseUrl = "https://github.com/$cleanRepo/releases"
            val htmlUrl = if (isTrustedGitHubUrl(rawHtmlUrl)) rawHtmlUrl else fallbackReleaseUrl
            val publishedAt = json.optString("published_at", "").trim()

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (assetName.endsWith(".apk", ignoreCase = true) && isTrustedGitHubUrl(downloadUrl)) {
                        apkUrl = downloadUrl
                        break
                    }
                }
            }

            if (isRemoteNewer(tagName, currentVersionName, currentVersionCode)) {
                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersion = tagName.ifBlank { releaseName },
                        releaseTitle = releaseName,
                        releaseNotes = releaseNotes,
                        apkDownloadUrl = apkUrl,
                        releasePageUrl = htmlUrl,
                        publishedAt = publishedAt
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        } catch (e: Exception) {
            val fallback = context?.let {
                LocaleHelper.getString(it, appLanguage, R.string.update_err_network)
            } ?: "Could not connect to GitHub."
            UpdateCheckResult.Error(e.localizedMessage ?: fallback)
        } finally {
            connection?.disconnect()
        }
    }

    internal fun isRemoteNewer(
        remoteTag: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val cleanTag = remoteTag.trim().removePrefix("v").removePrefix("V")
        if (cleanTag.isBlank()) return false

        // Support legacy CI tag format: build-<run_number>-<attempt>
        val legacyMatch = Regex("^build-(\\d+)(?:-\\d+)?$", RegexOption.IGNORE_CASE).find(cleanTag)
        if (legacyMatch != null) {
            val remoteBuild = legacyMatch.groupValues[1].toIntOrNull() ?: return false
            return remoteBuild > currentVersionCode
        }

        val remoteParts = parseVersionParts(cleanTag)
        val localParts = parseVersionParts(currentVersionName)
        if (remoteParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val core = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return core.split('.')
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }
}
