package xyz.liusui.maser.n2n.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import xyz.liusui.maser.n2n.network.Api
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val MAX_ICON_BYTES = 512 * 1024
private val SAFE_PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
private val SAFE_REL_ICON_RE = Regex("^/api/v1/icons/[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+\\.(png|webp|jpg)$")

fun resolveIconUrl(baseUrl: String, packageName: String, iconUrl: String): String? {
    val cleanBase = baseUrl.trimEnd('/')
    val raw = iconUrl.trim()
    return when {
        raw.isEmpty() -> if (SAFE_PKG_RE.matches(packageName)) "$cleanBase/api/v1/icons/$packageName.png" else null
        SAFE_REL_ICON_RE.matches(raw) -> cleanBase + raw
        raw.startsWith("https://") && raw.length <= 512 -> raw
        else -> null
    }
}

class AppIconCache(context: Context, private val api: Api) {
    private val diskDir = File(context.applicationContext.cacheDir, "app_icons")
    private val memory = LruCache<String, ImageBitmap>(128)
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val missing = ConcurrentHashMap<String, Long>()

    fun peek(packageName: String): ImageBitmap? = memory.get(packageName)

    suspend fun load(packageName: String, iconUrl: String): ImageBitmap? {
        if (!SAFE_PKG_RE.matches(packageName)) return null
        memory.get(packageName)?.let { return it }
        val url = resolveIconUrl(api.baseUrl, packageName, iconUrl) ?: return null
        val lock = locks.computeIfAbsent(packageName) { Mutex() }
        return lock.withLock {
            memory.get(packageName)?.let { return@withLock it }
            val lastMiss = missing[packageName]
            if (lastMiss != null && System.currentTimeMillis() - lastMiss < 30_000L) return@withLock null
            withContext(Dispatchers.IO) {
                val diskFile = File(diskDir, "$packageName.img")
                if (diskFile.exists() && diskFile.length() in 1..MAX_ICON_BYTES.toLong()) {
                    val cached = runCatching { decodeBytes(diskFile.readBytes()) }.getOrNull()
                    if (cached != null) {
                        memory.put(packageName, cached)
                        return@withContext cached
                    }
                    runCatching { diskFile.delete() }
                }
                val fetched = try {
                    val resp = api.client.get(url)
                    if (resp.status != HttpStatusCode.OK) null
                    else {
                        val bytes = resp.readRawBytes()
                        if (bytes.size in 1..MAX_ICON_BYTES) {
                            decodeBytes(bytes)?.also {
                                writeAtomically(diskFile, bytes)
                            }
                        } else null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (fetched != null) {
                    missing.remove(packageName)
                    memory.put(packageName, fetched)
                } else {
                    missing[packageName] = System.currentTimeMillis()
                }
                fetched
            }
        }
    }

    private fun decodeBytes(bytes: ByteArray): ImageBitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

    private fun writeAtomically(target: File, bytes: ByteArray) {
        runCatching {
            if (!diskDir.exists()) diskDir.mkdirs()
            val tmp = File(diskDir, ".${target.name}.${System.nanoTime()}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
