package xyz.liusui.maser.n2n.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.*
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bouncycastle.util.encoders.Hex
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.data.*
import xyz.liusui.maser.n2n.network.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

private const val MAX_APK = 256L * 1024 * 1024
private const val MAX_DELTA = 272L * 1024 * 1024
private val SHA = Regex("[0-9a-f]{64}")
private val UUID_PATTERN = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")

class UpdateRepository(private val api: Api, private val verifier: PatchVerifier) {
    suspend fun check(request: Check): Decision = api.request(HttpMethod.Post, "/updates/check") {
        contentType(ContentType.Application.Json); setBody(request)
    }.expect(HttpStatusCode.OK).body()
    suspend fun report(request: ReportInput) {
        api.request(HttpMethod.Post, "/updates/report") {
            contentType(ContentType.Application.Json); setBody(request)
        }.expect(HttpStatusCode.NoContent)
    }
    internal suspend fun download(spec: Asset, partial: File, progress: suspend (Int) -> Unit): String = withContext(Dispatchers.IO) {
        require(spec.size in 1..spec.maximum && SHA.matches(spec.sha256))
        val url = if (spec.plugin) {
            require(spec.path == "/api/v1/vpn/download/${spec.sha256}" && spec.signature != null)
            api.baseUrl + spec.path
        } else {
            require(spec.path.substringAfterLast('/') == spec.id && UUID_PATTERN.matches(spec.id))
            api.downloadUrl(spec.path)
        }
        val tagFile = File(partial.parentFile, "${partial.name}.etag")
        var offset = partial.length()
        var etag = tagFile.takeIf { it.isFile && it.length() <= 256 }?.readText()?.takeIf { it == "\"${spec.sha256}\"" }
        if (offset !in 1 until spec.size || etag == null) {
            partial.delete(); tagFile.delete(); offset = 0; etag = null
        }
        var signature = ""
        api.client.prepareRequest(url) {
            method = HttpMethod.Get
            timeout { requestTimeoutMillis = 15 * 60 * 1000L }
            header(HttpHeaders.AcceptEncoding, "identity")
            if (offset > 0) { header(HttpHeaders.Range, "bytes=$offset-"); header(HttpHeaders.IfRange, etag!!) }
        }.execute { response ->
            if (response.status == HttpStatusCode.RequestedRangeNotSatisfiable) {
                partial.delete(); tagFile.delete()
                throw IOException("Server rejected saved byte range")
            }
            if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.PartialContent) {
                throw ApiFailure(response.status.value, "DOWNLOAD_HTTP_ERROR")
            }
            val responseTag = response.headers[HttpHeaders.ETag]
            require(responseTag == "\"${spec.sha256}\"" && response.headers["X-Checksum-SHA256"] == spec.sha256)
            signature = requireNotNull(response.headers["X-Signature-Ed25519"])
            require(signature.length == 88 && (spec.signature == null || signature == spec.signature))
            if (spec.plugin) verifier.verifySignature("maser-vpn-v1:${spec.sha256}".toByteArray(), signature)
            else verifier.verifySignature(Hex.decode(spec.sha256), signature)
            val mediaType = if (spec.plugin) "application/octet-stream" else when (spec.maximum) {
                MAX_DELTA -> "application/octet-stream"
                else -> "application/vnd.android.package-archive"
            }
            require(response.headers[HttpHeaders.ContentType]?.substringBefore(';') == mediaType)
            val encoding = response.headers[HttpHeaders.ContentEncoding]
            require(encoding == null || encoding == "identity")
            val append = when (response.status) {
                HttpStatusCode.OK -> { offset = 0; false }
                HttpStatusCode.PartialContent -> {
                    require(offset > 0 && response.headers[HttpHeaders.ContentRange] == "bytes $offset-${spec.size - 1}/${spec.size}"); true
                }
                else -> throw ApiFailure(response.status.value, "DOWNLOAD_HTTP_ERROR")
            }
            response.headers[HttpHeaders.ContentLength]?.let { require(it.toLongOrNull() == spec.size - offset) }
            val channel = response.bodyAsChannel()
            FileOutputStream(partial, append).use { out ->
                tagFile.writeText(responseTag)
                var size = offset
                var last = -1
                val bytes = ByteArray(64 * 1024)
                while (true) {
                    val n = channel.readAvailable(bytes, 0, bytes.size)
                    if (n < 0) break
                    if (size + n > spec.size) { tagFile.delete(); throw IOException("Update exceeds declared size") }
                    out.write(bytes, 0, n); size += n
                    val percent = (size * 100 / spec.size).toInt()
                    if (percent != last && (percent % 5 == 0 || last < 0)) { progress(percent); last = percent }
                }
                require(size == spec.size); out.fd.sync()
            }
        }
        progress(100)
        signature
    }
    internal fun verify(file: File, spec: Asset, signature: String) {
        try { require(file.length() == spec.size); verifier.verifyArtifact(file, spec.sha256, signature) }
        catch (e: Exception) { file.delete(); throw e }
    }
}

internal data class Asset(val id: String, val path: String, val sha256: String, val size: Long, val signature: String? = null, val maximum: Long, val plugin: Boolean = false)
class UpdateTelemetry(private val dao: CacheDao, private val prefs: Preferences, private val context: Context) {
    suspend fun enqueue(id: String, version: Long, status: ReportStatus, errorCode: String? = null) {
        val report = ReportInput(id, prefs.deviceId(), version, status, errorCode)
        dao.queue(TelemetryEventEntity(json = wire.encodeToString(report)))
        Workers.flush(context)
    }
}

class UpdateEngine(
    private val context: Context,
    private val repository: UpdateRepository,
    private val prefs: Preferences,
    private val dao: CacheDao,
    private val telemetry: UpdateTelemetry,
) {
    private val mutex = Mutex()
    private val updates get() = File(context.filesDir, "updates").apply { mkdirs() }
    private val installRoot get() = File(updates, "install").apply { mkdirs() }
    private val downloads get() = File(updates, "downloads").apply { mkdirs() }
    private val base get() = File(context.applicationInfo.sourceDir)
    val latest = dao.latestUpdate()

    suspend fun runCheck() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val hash = PatchVerifier.hex(PatchVerifier.sha256(base))
            val decision = repository.check(Check(BuildConfig.VERSION_CODE.toLong(), BuildConfig.VERSION_NAME, hash,
                "arm64-v8a", Build.VERSION.SDK_INT, prefs.deviceId()))
            process(decision, hash)
        }
    }
    private suspend fun process(decision: Decision, baseHash: String) {
        if (decision.action == Action.NONE) {
            val last = dao.latestUpdate().first()
            if (last == null || last.status != "READY") {
                dao.saveUpdate(UpdateArtifactEntity("check-result", "NONE", "", "CURRENT", null))
            }
            return
        }
        val a = requireNotNull(decision.artifact)
        require(a.tier == decision.action && UUID_PATTERN.matches(a.id))
        val old = dao.update(a.id)
        if (old?.status == "READY" && old.localPath?.let { File(it).isFile } == true) {
            dao.saveUpdate(old.copy(changedAt = System.currentTimeMillis())); return
        }
        try {
            when (decision.action) {
                Action.FULL_APK -> full(a, asset(a, MAX_APK))
                Action.BSDIFF_APK -> {
                    try { delta(a, baseHash) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Throwable) {
                        if (e !is Exception && e !is LinkageError) throw e
                        failed(a, "DELTA_FAILED")
                        val fallback = fallback(a) ?: throw e
                        try { full(fallback.first, fallback.second) }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (failure: Exception) { failed(fallback.first, "APK_FAILED"); throw failure }
                    }
                }
                else -> error("Invalid decision")
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (a.tier != Action.BSDIFF_APK) failed(a, "UPDATE_FAILED")
            throw e
        }
    }
    private fun asset(a: Download, limit: Long) = Asset(a.id, a.downloadUrl, a.sha256, a.size, a.signatureB64, limit)
    private fun fallback(a: Download): Pair<Download, Asset>? {
        val path = a.fullFallbackUrl ?: return null
        val id = path.substringAfterLast('/'); require(UUID_PATTERN.matches(id) && id != a.id)
        val size = requireNotNull(a.fullFallbackSize); val hash = requireNotNull(a.fullFallbackSha256)
        return a.copy(id = id, tier = Action.FULL_APK, size = size, sha256 = hash, signatureB64 = "", downloadUrl = path,
            fullFallbackUrl = null, fullFallbackSize = null, fullFallbackSha256 = null, baseApkSha256 = "") to Asset(id, path, hash, size, maximum = MAX_APK)
    }
    private suspend fun fetch(a: Download, spec: Asset): File {
        val part = File(downloads, "${spec.id}.part")
        save(a, "DOWNLOADING", progress = 0)
        val signature = repository.download(spec, part) { save(a, "DOWNLOADING", progress = it) }
        telemetry.enqueue(a.id, a.versionCode, ReportStatus.DOWNLOADED)
        repository.verify(part, spec, signature)
        File(downloads, "${spec.id}.part.etag").delete()
        telemetry.enqueue(a.id, a.versionCode, ReportStatus.VERIFIED)
        return part
    }
    private suspend fun delta(a: Download, baseHash: String) {
        require(a.baseApkSha256.equals(baseHash, ignoreCase = true))
        val downloaded = fetch(a, asset(a, MAX_DELTA))
        val output = File(installRoot, "${a.id}.${UUID.randomUUID()}.apk")
        try {
            BsdiffPatcher.apply(base, downloaded, output)
            val actualHash = PatchVerifier.hex(PatchVerifier.sha256(output))
            a.fullFallbackSha256?.let { require(SHA.matches(it) && it == actualHash) }
            verifyApk(output, a.versionCode)
            save(a, "READY", output.path, installedHash = actualHash)
        } catch (e: Exception) { output.delete(); throw e }
        finally { downloaded.delete() }
    }
    private suspend fun full(a: Download, spec: Asset) {
        val file = fetch(a, spec)
        try {
            verifyApk(file, a.versionCode)
            val output = File(installRoot, "${a.id}.apk")
            check(file.renameTo(output))
            save(a, "READY", output.path, installedHash = spec.sha256)
        } catch (e: Exception) { file.delete(); throw e }
    }
    suspend fun fallbackAfterInstallError(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val row = dao.update(id) ?: return@withLock
            val a = wire.decodeFromString<Download>(row.metadata)
            if (a.tier != Action.BSDIFF_APK) return@withLock
            failed(a, "DELTA_INSTALL_FAILED")
            val f = fallback(a) ?: return@withLock
            full(f.first, f.second)
        }
    }
    private suspend fun failed(a: Download, code: String) {
        save(a, "FAILED")
        telemetry.enqueue(a.id, a.versionCode, ReportStatus.FAILED, code)
    }
    private suspend fun save(a: Download, status: String, path: String? = null, progress: Int = 100, installedHash: String? = null) {
        dao.saveUpdate(UpdateArtifactEntity(a.id, a.tier.name, wire.encodeToString(a), status, path, installedHash, progress))
    }
    @Suppress("DEPRECATION")
    private fun verifyApk(apk: File, version: Long) {
        require(version > BuildConfig.VERSION_CODE && apk.isFile && apk.length() in 1..MAX_APK)
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val expected = pm.getPackageInfo(context.packageName, flags)
        val received = requireNotNull(pm.getPackageArchiveInfo(apk.path, flags))
        require(received.packageName == context.packageName)
        require((if (Build.VERSION.SDK_INT >= 28) received.longVersionCode else received.versionCode.toLong()) == version)
        val (currentCerts, newCerts) = if (Build.VERSION.SDK_INT >= 28) expected.signingInfo?.apkContentsSigners to received.signingInfo?.apkContentsSigners
            else expected.signatures to received.signatures
        require(!currentCerts.isNullOrEmpty() && !newCerts.isNullOrEmpty() && currentCerts.toSet() == newCerts.toSet())
    }
    suspend fun reportInstalledApk() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val candidates = dao.readyUpdates().mapNotNull { row ->
                val metadata = runCatching { wire.decodeFromString<Download>(row.metadata) }.getOrNull()
                metadata?.takeIf { it.versionCode <= BuildConfig.VERSION_CODE }?.let { row to it }
            }
            if (candidates.isEmpty()) return@withLock
            val hash = PatchVerifier.hex(PatchVerifier.sha256(base))
            candidates.forEach { (row, meta) ->
                val applied = meta.versionCode == BuildConfig.VERSION_CODE.toLong() && row.localApkSha256 == hash
                if (applied) telemetry.enqueue(meta.id, meta.versionCode, ReportStatus.APPLIED)
                row.localPath?.let { path -> File(path).canonicalFile.takeIf { it.parentFile == installRoot.canonicalFile }?.delete() }
                dao.saveUpdate(row.copy(status = if (applied) "APPLIED" else "SUPERSEDED", localPath = null))
            }
        }
    }
    suspend fun installIntent(row: UpdateArtifactEntity): Intent = withContext(Dispatchers.IO) {
        check(row.status == "READY")
        val meta = wire.decodeFromString<Download>(row.metadata)
        val file = File(requireNotNull(row.localPath)).canonicalFile
        require(file.parentFile == installRoot.canonicalFile)
        val hash = requireNotNull(row.localApkSha256)
        require(PatchVerifier.hex(PatchVerifier.sha256(file)) == hash)
        verifyApk(file, meta.versionCode)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        @Suppress("DEPRECATION")
        Intent(Intent.ACTION_INSTALL_PACKAGE, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_RETURN_RESULT, true)
    }
}
