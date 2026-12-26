package xyz.liusui.maser.n2n.vpn

import android.content.Context
import android.os.Build
import dalvik.system.DexClassLoader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.update.PatchVerifier
import xyz.liusui.maser.vpn.VpnEngine
import xyz.liusui.maser.vpn.VpnHost
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipFile

@Serializable data class EngineAsset(
    val engineId: String, val version: Long, val protocol: Int, val hostApi: Int,
    val abi: String, val minSdk: Int, val size: Long, val sha256: String,
    val downloadUrl: String, val signatureB64: String,
) {
    fun checkMetadata(engine: String, expectedProtocol: Int, sdk: Int) {
        require(engineId == engine && engineId.matches(Regex("[a-z][a-z0-9_-]{0,47}")))
        require(hostApi == VpnEngine.API_VERSION && protocol == expectedProtocol && protocol > 0)
        require(version > 0 && minSdk in 24..sdk && abi == "arm64-v8a")
        require(size in 1L..(128L shl 20) && sha256.matches(Regex("[0-9a-f]{64}")))
        require(downloadUrl == "/api/v1/vpn/download/$sha256")
    }
}

@Serializable private data class PluginManifest(
    val engineId: String, val version: Long, val protocol: Int, val hostApi: Int,
    val abi: String, val minSdk: Int, val entryClass: String, val files: Map<String, String>, val development: Boolean = false,
)

/** Only the main process installs. The service independently validates the immutable version it loads. */
internal class PluginStore(private val root: File, pin: String, private val sdk: Int) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "vpn-plugins"), BuildConfig.VPN_PUBLIC_KEY, Build.VERSION.SDK_INT)
    private val verifier = PatchVerifier(pin)
    private fun directory(a: EngineAsset) = File(root, a.sha256)
    private fun checkSignature(a: EngineAsset) {
        a.checkMetadata(a.engineId, a.protocol, sdk)
        verifier.verifySignature("maser-vpn-v1:${a.sha256}".toByteArray(), a.signatureB64)
    }
    private fun verifiedManifest(a: EngineAsset, archive: File): PluginManifest {
        checkSignature(a)
        require(archive.length() == a.size && PatchVerifier.hex(PatchVerifier.sha256(archive)) == a.sha256)
        return ZipFile(archive).use { zip ->
            val entries = zip.entries().asSequence().toList()
            require(entries.size in 3..34 && entries.map { it.name }.distinct().size == entries.size)
            val meta = requireNotNull(zip.getEntry("manifest.json"))
            require(meta.size in 1..65536)
            val m = Json.decodeFromString<PluginManifest>(zip.getInputStream(meta).bufferedReader().use { it.readText() })
            require(!m.development || BuildConfig.DEBUG)
            require(m.engineId == a.engineId && m.protocol == a.protocol && m.version == a.version)
            require(m.abi == a.abi && m.hostApi == a.hostApi && m.minSdk == a.minSdk)
            require(m.entryClass.matches(Regex("[A-Za-z_][\\w]*(\\.[A-Za-z_][\\w]*)+")))
            require(entries.map { it.name }.toSet() == m.files.keys + "manifest.json" && "plugin.jar" in m.files)
            require(m.files.keys.all { it == "plugin.jar" || it.matches(Regex("lib/arm64-v8a/lib[a-zA-Z0-9_+.-]+\\.so")) })
            require(entries.all { it.size in 1..(128L shl 20) } && entries.sumOf { it.size } <= 256L shl 20)
            m
        }
    }
    private fun verify(a: EngineAsset, dir: File): PluginManifest {
        val expected = File(root.canonicalFile,dir.name)
        require(dir.canonicalFile == expected) { "Plugin directory mismatch" }
        val m = verifiedManifest(a, File(dir,"bundle.mvpn"))
        for ((name, digest) in m.files) {
            val file = File(dir, name)
            require(file.isFile && file.canonicalFile == File(expected,name)) { "Unexpected plugin path: $name" }
            require(!file.canWrite()) { "Plugin entry not read-only: $name" }
            require(PatchVerifier.hex(PatchVerifier.sha256(file)) == digest)
            if (name.endsWith(".so")) validateArm64Image(file)
        }
        val libraries = File(dir, "lib/${m.abi}").listFiles().orEmpty()
        require(libraries.size == m.files.size - 1)
        return m
    }
    fun cached(a: EngineAsset) = runCatching { verify(a, directory(a)) }.isSuccess
    fun install(a: EngineAsset, source: File) {
        val manifest = verifiedManifest(a, source)
        val temp = File(root, ".stage-${UUID.randomUUID()}")
        check(temp.mkdirs())
        try {
            val archive = File(temp,"bundle.mvpn")
            source.copyTo(archive); check(archive.setReadOnly())
            ZipFile(archive).use { zip ->
                for (name in manifest.files.keys) {
                    val dest = File(temp, name)
                    dest.parentFile!!.mkdirs()
                    val entry = requireNotNull(zip.getEntry(name))
                    FileOutputStream(dest).use { out ->
                        // Android 14+: make immutable BEFORE writing through the already open fd.
                        check(dest.setReadOnly())
                        zip.getInputStream(entry).use { input ->
                            val buf = ByteArray(65536)
                            var written = 0L
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                written += n; require(written <= entry.size); out.write(buf, 0, n)
                            }
                            require(written == entry.size)
                        }
                        out.fd.sync()
                    }
                }
            }
            verify(a,temp)
            val dest = directory(a)
            if (dest.exists()) {
                if (cached(a)) return
                check(dest.deleteRecursively())
            }
            check(temp.renameTo(dest))
            // Prune only old versions of this engine. Never evict an active mapping.
            val active = VpnStateController.state.value
            if (active.phase == VpnPhase.IDLE || active.phase == VpnPhase.FAILED) {
                val old = root.listFiles().orEmpty().filter { entry ->
                    entry != dest && entry.name.matches(Regex("[0-9a-f]{64}")) && entry.canonicalFile == File(root.canonicalFile,entry.name) &&
                        runCatching { ZipFile(File(entry,"bundle.mvpn")).use { zip ->
                            val meta = zip.getEntry("manifest.json") ?: return@use false
                            require(meta.size in 1..65536)
                            val m = Json.decodeFromString<PluginManifest>(zip.getInputStream(meta).bufferedReader().use { it.readText() })
                            m.engineId == a.engineId && m.protocol == a.protocol
                        } }.getOrDefault(false)
                }.sortedByDescending { it.lastModified() }
                old.drop(1).forEach { it.deleteRecursively() }
            }
        } finally { temp.deleteRecursively() }
    }
    fun load(a: EngineAsset, codeCache: File): VpnEngine {
        val dir = directory(a)
        val manifest = verify(a, dir)
        val dexOpt = File(codeCache, "vpn/${a.sha256}").apply { mkdirs() }
        // Never accidentally resolve a plugin's Ktor/Kotlin runtime from the application's class path.
        val api = VpnEngine::class.java
        val parent = object : ClassLoader(api.classLoader!!.parent) {
            override fun findClass(name: String): Class<*> = when (name) {
                api.name -> api
                VpnHost::class.java.name -> VpnHost::class.java
                else -> throw ClassNotFoundException(name)
            }
        }
        val loader = DexClassLoader(File(dir,"plugin.jar").path, dexOpt.path, File(dir,"lib/${a.abi}").path, parent)
        val clazz = loader.loadClass(manifest.entryClass).asSubclass(api)
        check(clazz.classLoader === loader)
        return clazz.getConstructor().newInstance().also { check(it.selfTest() == a.engineId) }
    }
}
