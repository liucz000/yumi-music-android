package yumi.music.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import yumi.music.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val size: Long,
)

sealed interface UpdateCheck {
    data class Latest(val version: String) : UpdateCheck
    data class Available(val info: UpdateInfo) : UpdateCheck
    data class Failed(val message: String) : UpdateCheck
}

class UpdateManager(private val context: Context) {

    private companion object {
        const val MIN_RANGE_BYTES = 4L * 1024 * 1024
    }

    private val apiUrl =
        "https://api.github.com/repos/z915088581/yumi-music-android/releases/latest"
    private val latestUrl =
        "https://github.com/z915088581/yumi-music-android/releases/latest"

    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        // releases/latest 只返回一次 302，正常情况下比 GitHub API 快很多；
        // API 作为兜底，避免限额或临时错误时卡住更新检查。
        val redirect = runCatching { checkByRedirect() }.getOrNull()
        if (redirect is UpdateCheck.Available || redirect is UpdateCheck.Latest) {
            return@withContext redirect
        }
        val viaApi = runCatching { checkApi() }.getOrNull()
        when (viaApi) {
            is UpdateCheck.Available, is UpdateCheck.Latest -> viaApi
            else -> redirect ?: UpdateCheck.Failed("检查更新失败")
        }
    }

    private fun checkApi(): UpdateCheck {
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "YUMI-MUSIC/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            return try {
                if (conn.responseCode !in 200..299) error("GitHub API ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").removePrefix("v")
                val notes = json.optString("body").trim()
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var size = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url")
                            size = a.optLong("size")
                            break
                        }
                    }
                }
                if (tag.isBlank() || apkUrl.isBlank()) error("最新 Release 里没有 APK")
                if (isNewer(tag, BuildConfig.VERSION_NAME)) {
                    UpdateCheck.Available(UpdateInfo(tag, "v$tag", notes, apkUrl, size))
                } else {
                    UpdateCheck.Latest(tag)
                }
            } finally {
                conn.disconnect()
            }
    }

    private fun checkByRedirect(): UpdateCheck = runCatching {
        val conn = (URL(latestUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            // 不自动跟随：直接读 GitHub 返回的 Location，Android 上比 conn.url 可靠
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "YUMI-MUSIC/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..399) error("GitHub $code")
            val location = conn.getHeaderField("Location") ?: conn.url.toString()
            val tag = Regex("/tag/([^/]+)").find(location)
                ?.groupValues?.get(1)?.removePrefix("v")
                ?: error("无法解析最新版本")
            if (isNewer(tag, BuildConfig.VERSION_NAME)) {
                val apkUrl =
                    "https://github.com/z915088581/yumi-music-android/releases/download/v$tag/YUMI-MUSIC-$tag-android.apk"
                UpdateCheck.Available(UpdateInfo(tag, "v$tag", "", apkUrl, 0))
            } else {
                UpdateCheck.Latest(tag)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrElse { UpdateCheck.Failed(it.message ?: "检查更新失败") }

    suspend fun download(
        info: UpdateInfo,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "YUMI-MUSIC-${info.version}.apk")
        val part = File(dir, "YUMI-MUSIC-${info.version}.part")
        part.delete()

        // GitHub API 给出资产大小时直接乐观分段，省掉一次探测 RTT；
        // 只有 redirect 兜底拿不到大小时才探测。若服务器不支持 Range，分段会失败并自动回退单连接。
        val probe = if (info.size <= 0) {
            runCatching { probeDownload(info) }.getOrNull()
        } else {
            null
        }
        val total = info.size.takeIf { it > 0 } ?: probe?.total?.takeIf { it > 0 } ?: 0L
        val rangedUrl = probe?.url ?: info.apkUrl
        onProgress(if (total > 0) 0f else -1f)
        if (total >= MIN_RANGE_BYTES) {
            val ranged = runCatching {
                downloadRanged(rangedUrl, total, part, onProgress)
            }
            if (ranged.isFailure) {
                part.delete()
                downloadSingle(info, total, part, onProgress)
            }
        } else {
            downloadSingle(info, total, part, onProgress)
        }

        if (!part.exists() || part.length() <= 0) error("下载结果为空")
        if (total > 0 && part.length() != total) {
            error("更新包不完整（${part.length()} / $total 字节）")
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) error("无法保存更新包")
        target
    }

    private data class DownloadProbe(
        val url: String,
        val total: Long,
        val supportsRange: Boolean,
    )

    private fun probeDownload(info: UpdateInfo): DownloadProbe {
        val conn = openConnection(info.apkUrl, "bytes=0-0")
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("探测更新包 HTTP $code")
            val total = totalFrom(conn, info.size)
            DownloadProbe(
                url = conn.url.toString(),
                total = total,
                supportsRange = code == 206
                    && total > 0
                    && conn.getHeaderField("Accept-Ranges")?.contains("bytes", true) == true,
            )
        } finally {
            conn.disconnect()
        }
    }

    /** 4 路 Range 并发；GitHub 单连接经常被限速，分段后通常能快数倍。 */
    private suspend fun downloadRanged(
        url: String,
        total: Long,
        target: File,
        onProgress: (Float) -> Unit,
    ) = coroutineScope {
        val segmentCount = 8
        val segmentSize = (total + segmentCount - 1) / segmentCount
        val done = AtomicLong(0)
        val lastReport = AtomicLong(0)
        val segments = (0 until segmentCount).mapNotNull { i ->
            val start = i * segmentSize
            if (start >= total) return@mapNotNull null
            val end = minOf(total - 1, start + segmentSize - 1)
            Triple(start, end, File("${target.absolutePath}.$i"))
        }
        try {
            segments.map { (start, end, file) ->
                async(Dispatchers.IO) {
                    downloadSegment(url, start, end, file, total, done, lastReport, onProgress)
                }
            }.awaitAll()
            FileOutputStream(target).use { out ->
                segments.forEach { (_, _, file) ->
                    FileInputStream(file).use { input ->
                        val buffer = ByteArray(512 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                out.fd.sync()
            }
        } finally {
            segments.forEach { (_, _, file) -> file.delete() }
        }
    }

    private fun downloadSegment(
        url: String,
        start: Long,
        end: Long,
        target: File,
        total: Long,
        done: AtomicLong,
        lastReport: AtomicLong,
        onProgress: (Float) -> Unit,
    ) {
        val conn = openConnection(url, "bytes=$start-$end")
        try {
            val code = conn.responseCode
            if (code != 206) error("分段 HTTP $code")
            val expected = end - start + 1
            FileOutputStream(target).use { out ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(512 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        report(done.addAndGet(read.toLong()), total, lastReport, onProgress)
                    }
                }
                out.fd.sync()
            }
            if (target.length() != expected) {
                error("分段不完整（${target.length()} / $expected）")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadSingle(
        info: UpdateInfo,
        knownTotal: Long,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        val conn = openConnection(info.apkUrl, null)
        try {
            if (conn.responseCode !in 200..299) error("下载失败 HTTP ${conn.responseCode}")
            val total = totalFrom(conn, knownTotal)
            val done = AtomicLong(0)
            val lastReport = AtomicLong(0)
            onProgress(if (total > 0) 0f else -1f)
            conn.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(512 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        report(done.addAndGet(read.toLong()), total, lastReport, onProgress)
                    }
                    out.fd.sync()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 手动跟随 302：GitHub 的调用地址会跳到签名 CDN，自动跳转有时会丢掉 Range 头，
     * 分段下载就会退化成整包 200 然后失败。这里每一跳都重新设置 Range。
     */
    private fun openConnection(url: String, range: String?): HttpURLConnection {
        var current = URL(url)
        var redirects = 0
        while (true) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "YUMI-MUSIC/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept-Encoding", "identity")
                if (range != null) setRequestProperty("Range", range)
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (!location.isNullOrBlank() && redirects++ < 5) {
                    current = URL(current, location)
                    continue
                }
                error("更新包跳转过多")
            }
            return conn
        }
    }

    private fun totalFrom(conn: HttpURLConnection, fallback: Long): Long {
        val contentRange = conn.getHeaderField("Content-Range").orEmpty()
        val rangeTotal = Regex("/(\\d+)\\s*$").find(contentRange)
            ?.groupValues?.get(1)?.toLongOrNull()
        return rangeTotal
            ?: conn.contentLengthLong.takeIf { it > 0 }
            ?: fallback
    }

    private fun report(
        done: Long,
        total: Long,
        lastReport: AtomicLong,
        onProgress: (Float) -> Unit,
    ) {
        val now = System.currentTimeMillis()
        if (now - lastReport.get() < 120 && (total <= 0 || done < total)) return
        lastReport.set(now)
        onProgress(
            if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f,
        )
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun install(file: File): Result<Unit> = runCatching {
        require(file.exists() && file.length() > 0) { "更新包不存在" }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.update",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val a = latest.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.toIntOrNull() ?: 0 }
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
