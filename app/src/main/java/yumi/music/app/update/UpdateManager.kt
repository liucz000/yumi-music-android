package yumi.music.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import yumi.music.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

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

    private val apiUrl =
        "https://api.github.com/repos/z915088581/yumi-music-android/releases/latest"
    private val latestUrl =
        "https://github.com/z915088581/yumi-music-android/releases/latest"

    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        // GitHub API 未登录只有 60 次/小时的 IP 限额；超限时退回 releases/latest 的跳转地址，
        // 用 tag 推导 APK 直链，保证车机上也能稳定检查更新。
        val viaApi = runCatching { checkApi() }.getOrNull()
        when (viaApi) {
            is UpdateCheck.Available, is UpdateCheck.Latest -> viaApi
            else -> checkByRedirect()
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
        val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "YUMI-MUSIC/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode !in 200..299) error("下载失败 HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.size
            conn.inputStream.use { input ->
                FileOutputStream(part).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f)
                    }
                    out.fd.sync()
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) error("无法保存更新包")
            target
        } finally {
            conn.disconnect()
        }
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
