package com.salikkhan.portico.data

import android.content.Context
import android.content.pm.PackageManager
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One downloadable asset attached to a GitHub release. */
data class UpdateAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

/** The newest release published on GitHub. */
data class GitHubReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAsset: UpdateAsset,
    val sha256Asset: UpdateAsset? = null,
) {
    val versionName: String get() = tagName.removePrefix("v").substringBefore('-')
}

/** A block of release notes rendered in the updates screen. */
sealed interface ChangelogBlock {
    data class Heading(val text: String, val level: Int) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
    data class Bullet(val text: String) : ChangelogBlock
    data class Code(val text: String) : ChangelogBlock
}

class UpdateException(message: String) : Exception(message)

/**
 * Checks GitHub releases for a newer Portico build and downloads it.
 *
 * Only the latest full release is considered, so prereleases never prompt an
 * update. Downloads are verified against the release's SHA-256 asset when one
 * is published, and the APK's package and version are checked before install.
 */
class GitHubUpdateClient(
    private val repository: String = "0xSalik/portico",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    suspend fun fetchLatest(): GitHubReleaseInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repository/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Portico-Android")
            .build()
        val response = client.newCall(request).execute()
        response.use { resp ->
            if (!resp.isSuccessful) {
                val remaining = resp.header("X-RateLimit-Remaining")
                if (resp.code == 403 && remaining == "0") {
                    throw UpdateException("GitHub is limiting update checks. Try again later.")
                }
                throw UpdateException("Update check failed (${resp.code}). Try again later.")
            }
            val text = resp.body?.string() ?: throw UpdateException("GitHub returned an empty release.")
            parseRelease(text)
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: GitHubReleaseInfo,
        onProgress: (Float?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val destination = File(directory, info.apkAsset.name)
        val partial = File(directory, info.apkAsset.name + ".part")
        if (partial.exists()) partial.delete()

        val expectedSha = info.sha256Asset?.let { asset ->
            val request = Request.Builder()
                .url(asset.downloadUrl)
                .header("User-Agent", "Portico-Android")
                .build()
            val response = client.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) throw UpdateException("Could not verify the update.")
                parseSha256(resp.body?.string().orEmpty())
            }
        }

        val request = Request.Builder()
            .url(info.apkAsset.downloadUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "Portico-Android")
            .build()
        val response = client.newCall(request).execute()
        response.use { resp ->
            if (!resp.isSuccessful) throw UpdateException("Download failed (${resp.code}). Try again.")
            val body = resp.body ?: throw UpdateException("Download failed. Try again.")
            val total = body.contentLength().takeIf { it > 0 }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (total != null) {
                            val percent = ((downloaded * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        } else {
                            onProgress(null)
                        }
                    }
                }
            }
            if (expectedSha != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha, ignoreCase = true)) {
                    partial.delete()
                    throw UpdateException("Downloaded file did not match the published checksum.")
                }
            }
        }

        verifyPackage(context, partial, info.versionName)?.let { error ->
            partial.delete()
            throw UpdateException(error)
        }
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
        destination
    }

    companion object {
        fun parseRelease(json: String): GitHubReleaseInfo {
            val root = runCatching { JsonParser.parseString(json).asJsonObject }
                .getOrNull() ?: throw UpdateException("GitHub returned an unreadable release.")
            val assets = root.getAsJsonArray("assets") ?: throw UpdateException("This release has no downloads.")
            var apk: UpdateAsset? = null
            var sha: UpdateAsset? = null
            for (element in assets) {
                val asset = element.asJsonObject
                val name = asset.get("name")?.asString.orEmpty()
                val url = asset.get("browser_download_url")?.asString.orEmpty()
                val size = asset.get("size")?.asLong ?: 0L
                if (name.isEmpty() || url.isEmpty()) continue
                val item = UpdateAsset(name, url, size)
                if (name.lowercase(Locale.ROOT).endsWith(".apk")) {
                    if (apk == null || name.contains("android", ignoreCase = true)) apk = item
                } else if (name.lowercase(Locale.ROOT).endsWith(".apk.sha256")) {
                    sha = item
                }
            }
            val apkAsset = apk ?: throw UpdateException("This release has no Android app.")
            return GitHubReleaseInfo(
                tagName = root.get("tag_name")?.asString.orEmpty(),
                name = root.get("name")?.asString.orEmpty(),
                body = root.get("body")?.asString.orEmpty(),
                publishedAt = root.get("published_at")?.asString.orEmpty(),
                htmlUrl = root.get("html_url")?.asString.orEmpty(),
                apkAsset = apkAsset,
                sha256Asset = sha,
            )
        }

        fun parseSha256(text: String): String? =
            Regex("[0-9a-fA-F]{64}").find(text)?.value?.lowercase(Locale.ROOT)

        fun compareVersions(left: String, right: String): Int {
            fun parts(value: String): List<Int> =
                value.removePrefix("v").substringBefore('-').split('.')
                    .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            val a = parts(left)
            val b = parts(right)
            for (index in 0 until maxOf(a.size, b.size)) {
                val diff = (a.getOrElse(index) { 0 } - b.getOrElse(index) { 0 })
                if (diff != 0) return diff
            }
            return 0
        }

        fun isNewer(tag: String, currentVersionName: String): Boolean =
            compareVersions(tag, currentVersionName) > 0

        fun parseChangelog(markdown: String): List<ChangelogBlock> {
            val blocks = mutableListOf<ChangelogBlock>()
            var inCode = false
            val code = StringBuilder()
            fun inline(value: String): String {
                var text = value
                text = Regex("""\[([^\]]+)\]\([^)]*\)""").replace(text) { it.groupValues[1] }
                text = text.replace("**", "").replace("__", "").replace("`", "")
                return text.trim()
            }
            for (rawLine in markdown.replace("\r\n", "\n").split("\n")) {
                val line = rawLine.trimEnd()
                if (line.trim().startsWith("```")) {
                    if (inCode) {
                        blocks += ChangelogBlock.Code(code.toString().trim())
                        code.clear()
                        inCode = false
                    } else {
                        inCode = true
                    }
                    continue
                }
                if (inCode) {
                    code.appendLine(line)
                    continue
                }
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val heading = Regex("^(#{1,6})\\s+(.*)$").find(trimmed)
                when {
                    heading != null -> blocks += ChangelogBlock.Heading(inline(heading.groupValues[2]), heading.groupValues[1].length)
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") ->
                        blocks += ChangelogBlock.Bullet(inline(trimmed.drop(2)))
                    Regex("^\\d+[.)]\\s+.*$").matches(trimmed) ->
                        blocks += ChangelogBlock.Bullet(inline(trimmed.substringAfter(' ')))
                    trimmed.startsWith(">") -> blocks += ChangelogBlock.Paragraph(inline(trimmed.trimStart('>', ' ')))
                    else -> blocks += ChangelogBlock.Paragraph(inline(trimmed))
                }
                if (blocks.size >= 160) break
            }
            return blocks
        }

        fun verifyPackage(context: Context, file: File, expectedVersionName: String): String? {
            val info = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.packageManager.getPackageArchiveInfo(
                        file.absolutePath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_META_DATA)
                }
            }.getOrNull() ?: return "The downloaded file is not a valid Android app."
            if (info.packageName != context.packageName) {
                return "The downloaded file does not belong to Portico."
            }
            val version = info.versionName.orEmpty()
            if (version.isNotEmpty() && compareVersions(version, expectedVersionName) < 0) {
                return "The downloaded file is older than this release."
            }
            return null
        }
    }
}

/** Small on-device record of update prompts the user has dismissed. */
class UpdatePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("portico.updates", Context.MODE_PRIVATE)

    var neverShow: Boolean
        get() = preferences.getBoolean(KEY_NEVER, false)
        set(value) {
            preferences.edit().putBoolean(KEY_NEVER, value).commit()
        }

    var dismissedTag: String?
        get() = preferences.getString(KEY_DISMISSED, null)
        set(value) {
            preferences.edit().putString(KEY_DISMISSED, value).commit()
        }

    var lastCheckAt: Long
        get() = preferences.getLong(KEY_LAST_CHECK, 0L)
        set(value) {
            preferences.edit().putLong(KEY_LAST_CHECK, value).commit()
        }

    companion object {
        private const val KEY_NEVER = "never_show"
        private const val KEY_DISMISSED = "dismissed_tag"
        private const val KEY_LAST_CHECK = "last_check_at"

        /** Whether a newly found update may interrupt the next launch. */
        fun shouldPrompt(tag: String, dismissedTag: String?, neverShow: Boolean, dismissedThisRun: Boolean): Boolean =
            !neverShow && !dismissedThisRun && dismissedTag != tag
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val latestTag: String) : UpdateUiState
    data class Available(val info: GitHubReleaseInfo) : UpdateUiState
    data class Downloading(val info: GitHubReleaseInfo, val fraction: Float?) : UpdateUiState
    data class ReadyToInstall(val info: GitHubReleaseInfo, val file: File) : UpdateUiState
    data class Error(val message: String, val info: GitHubReleaseInfo? = null) : UpdateUiState
}
