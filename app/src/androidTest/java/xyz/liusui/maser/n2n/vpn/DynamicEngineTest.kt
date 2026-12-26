package xyz.liusui.maser.n2n.vpn

import android.content.*
import android.os.*
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlinx.coroutines.runBlocking
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.network.Api
import xyz.liusui.maser.n2n.update.Asset
import xyz.liusui.maser.n2n.update.PatchVerifier
import xyz.liusui.maser.n2n.update.UpdateRepository
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Run with tools/test-plugins.sh. No VPN permission or connectivity to production required. */
class DynamicEngineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val files = instrumentation.context.assets
    private val store = PluginStore(app)

    private fun install(id: String): EngineAsset {
        val asset = files.open("$id.json").bufferedReader().use { Json.decodeFromString<EngineAsset>(it.readText()) }
        val file = File(app.cacheDir, "$id.mvpn")
        files.open("$id.mvpn").use { src -> file.outputStream().use { src.copyTo(it) } }
        try {
            assertTrue(runCatching { store.install(asset.copy(signatureB64 = "not-a-signature"),file) }.isFailure)
            assertTrue(runCatching { store.install(asset.copy(abi = "x86_64"),file) }.isFailure)
            assertTrue(runCatching { store.install(asset.copy(version = asset.version + 1),file) }.isFailure)
            store.install(asset,file)
            assertTrue(store.cached(asset))
            file.appendText("damaged")
            assertTrue(runCatching { store.install(asset,file) }.isFailure)
            return asset
        } finally { file.delete() }
    }

    private fun probe(asset: EngineAsset, fail: Boolean = false): String {
        val done = CountDownLatch(1)
        val result = AtomicReference("")
        val error = AtomicReference<String?>(null)
        var remote: Messenger? = null
        val reply = Messenger(Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == STATUS && msg.data.getString("phase") == "CONNECTED") {
                result.set(msg.data.getString("ip"))
                remote!!.send(Message.obtain(null, STOP))
            }
            if (msg.what == END) {
                error.set(msg.data.getString("error"))
                remote!!.send(Message.obtain(null, END))
            }
            true
        })
        val link = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                if (done.count == 0L) return
                remote = Messenger(binder)
                binder.linkToDeath({ done.countDown() }, 0)
                remote!!.send(Message.obtain(null, START).apply {
                    replyTo = reply
                    data = Bundle().apply {
                        putBoolean("probe",true); putString("room","Self test"); putString("code","AAAAAA")
                        putString("asset",Json.encodeToString(asset)); putString("config","{}")
                        putStringArrayList("packages",arrayListOf(app.packageName))
                    }
                })
            }
            override fun onServiceDisconnected(name: ComponentName) { done.countDown() }
        }
        assertTrue(app.bindService(Intent(app, MaserVpnService::class.java).setAction(CONTROL), link, Context.BIND_AUTO_CREATE))
        try {
            assertTrue("process termination timed out",done.await(30, TimeUnit.SECONDS))
            if (fail) { assertNotNull(error.get()); assertEquals("",result.get()) }
            else {
                assertNull(error.get())
                assertTrue("native load failed for ${asset.engineId}",result.get().startsWith("probe:${asset.engineId}:${asset.version}:"))
            }
            return result.get().substringAfterLast(':')
        } finally { app.unbindService(link) }
    }

    @Test fun downloadFromLocalRegistry() {
        org.junit.Assume.assumeTrue(files.list("").orEmpty().contains("registry.json"))
        assertTrue(BuildConfig.API_BASE_URL.startsWith("https://10.0.2.2:"))
        val assets = files.open("registry.json").bufferedReader().use { Json.decodeFromString<List<EngineAsset>>(it.readText()) }
        assertEquals(setOf("n2n", "tailcat"), assets.map { it.engineId }.toSet())
        val api = Api()
        val repo = UpdateRepository(api,PatchVerifier(BuildConfig.VPN_PUBLIC_KEY))
        try {
            for (a in assets) {
                val file = File(app.cacheDir,"probe-${a.sha256}.part")
                val spec = Asset(a.sha256,a.downloadUrl,a.sha256,a.size,a.signatureB64,128L shl 20,plugin=true)
                runBlocking { repo.download(spec,file) {} }
                store.install(a,file)
                assertTrue(store.cached(a))
                probe(a)
                file.delete()
            }
        } finally { api.client.close() }
    }

    @Test fun signedPluginsAndProcessReplacement() {
        org.junit.Assume.assumeTrue(files.list("").orEmpty().contains("n2n-2.json"))
        val n = install("n2n-1")
        val tail = install("tailcat-1")
        val newer = install("n2n-2")
        val pids = listOf(probe(n),probe(tail),probe(newer))
        assertEquals(3,pids.distinct().size)
        probe(n.copy(signatureB64 = "bad"), fail = true)
        val jar = File(app.noBackupFilesDir,"vpn-plugins/${n.sha256}/plugin.jar")
        assertFalse(jar.canWrite()); check(jar.delete()); assertFalse(store.cached(n))
        probe(install("n2n-1"))
        probe(install("n2n-missing"),fail=true)
        val health = PluginHealth(app)
        health.success(n.sha256); health.failure(n.sha256)
        assertFalse(health.quarantined(n.sha256)); health.failure(n.sha256)
        assertTrue(health.quarantined(n.sha256)); health.success(n.sha256)
        assertFalse(health.quarantined(n.sha256))
    }
}
