package id.local.librecan.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseEntry(
    val versionTag: String,
    val title: String,
    val publishedAt: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long
)

data class UpdateInfo(
    val versionTag: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val isNewer: Boolean
)

/**
 * Manual, user-triggered GitHub Releases updater modeled after Real-link.
 * Zero background polling, zero telemetry, only contacts api.github.com when user checks.
 */
class GitHubUpdateChecker(private val context: Context) {

    suspend fun fetchReleases(
        repoSlug: String,
        currentVersion: String
    ): Result<Pair<UpdateInfo?, List<ReleaseEntry>>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
            require(cleanSlug.contains("/")) { "Invalid repository format" }

            val conn = (URL("https://api.github.com/repos/$cleanSlug/releases?per_page=10")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LibreCAN-Android/$currentVersion")
                connectTimeout = 10_000
                readTimeout = 10_000
            }

            val code = conn.responseCode
            if (code == 404) error("No releases published yet")
            if (code !in 200..299) error("Could not reach GitHub Releases (HTTP $code)")

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val array = JSONArray(body)
            val entries = mutableListOf<ReleaseEntry>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                if (obj.optBoolean("draft", false)) continue
                val tag = obj.optString("tag_name", "").trim()
                val title = obj.optString("name", tag).ifBlank { tag }
                val published = obj.optString("published_at", "").take(10)
                val notes = obj.optString("body", "").trim()
                val assets = obj.optJSONArray("assets")
                var apkUrl: String? = null
                var apkSize = 0L
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val asset = assets.getJSONObject(j)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }
                entries.add(
                    ReleaseEntry(
                        versionTag = tag,
                        title = title,
                        publishedAt = published,
                        releaseNotes = notes,
                        apkDownloadUrl = apkUrl,
                        apkSizeBytes = apkSize
                    )
                )
            }

            val latest = entries.firstOrNull()
            val updateInfo = latest?.let {
                UpdateInfo(
                    versionTag = it.versionTag,
                    releaseNotes = it.releaseNotes,
                    apkDownloadUrl = it.apkDownloadUrl,
                    apkSizeBytes = it.apkSizeBytes,
                    isNewer = isRemoteVersionNewer(it.versionTag, currentVersion)
                )
            }
            updateInfo to entries
        }
    }

    suspend fun downloadAndTriggerInstall(
        apkUrl: String,
        expectedBytes: Long = 0L,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(dir, "librecan-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            if (conn.responseCode !in 200..299) {
                error("Download failed (HTTP ${conn.responseCode})")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                        read = input.read(buffer)
                    }
                }
            }
            conn.disconnect()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }
    }

    companion object {
        const val DEFAULT_REPO = "binolus/LibreCAN"

        fun isRemoteVersionNewer(remoteTag: String, currentVersion: String): Boolean {
            val remote = parseSemver(remoteTag)
            val current = parseSemver(currentVersion)
            for (i in 0 until 3) {
                if (remote[i] != current[i]) return remote[i] > current[i]
            }
            return false
        }

        private fun parseSemver(raw: String): IntArray {
            val parts = raw.trim().removePrefix("v").removePrefix("V").split(".")
            return IntArray(3) { idx ->
                parts.getOrNull(idx)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
            }
        }
    }
}
