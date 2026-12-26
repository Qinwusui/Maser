package xyz.liusui.maser.n2n.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.util.encoders.Base64
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.network.*
import xyz.liusui.maser.n2n.update.Asset
import xyz.liusui.maser.n2n.update.PatchVerifier
import xyz.liusui.maser.n2n.update.UpdateRepository
import java.io.File
import java.security.SecureRandom

@Serializable internal data class RoomEngine(val engineId: String, val engineProtocol: Int = 1)
@Serializable private class SessionConfig(val engineId: String, val protocol: Int, val config: JsonObject)
@Serializable private class SessionRequest(val deviceId: String, val publicKey: String)
internal class PluginManager(private val context: Context, private val api: Api, private val auth: AuthRepository) {
    private val store = PluginStore(context)
    private val lock = Mutex()
    suspend fun preflight(code: String? = null, invite: String? = null): RoomEngine {
        val path = if (invite != null) {
            require(Regex("[A-Za-z0-9_-]{16,256}").matches(invite)); "/vpn/invite/$invite"
        } else {
            requireNotNull(code); require(Regex("[A-Z2-9]{6}").matches(code)); "/rooms/$code/engine"
        }
        return auth.authorized { api.request(HttpMethod.Get, path, it) }.expect(HttpStatusCode.OK).body()
    }
    private suspend fun lookup(engine: RoomEngine, previousOf: String? = null): EngineAsset {
        require(Regex("[a-z][a-z0-9_-]{0,47}").matches(engine.engineId))
        val asset = auth.authorized { api.request(HttpMethod.Get,"/vpn/plugins/${engine.engineId}",it) {
            parameter("protocol",engine.engineProtocol); parameter("hostApi",1)
            if (previousOf != null) parameter("previousOf",previousOf)
        } }.expect(HttpStatusCode.OK).body<EngineAsset>()
        asset.checkMetadata(engine.engineId,engine.engineProtocol,Build.VERSION.SDK_INT)
        return asset
    }
    suspend fun resolve(engine: RoomEngine): EngineAsset {
        val active = lookup(engine)
        val health = PluginHealth(context)
        if (!health.quarantined(active.sha256)) return active
        val backup = try { lookup(engine, active.sha256) }
        catch (e: ApiFailure) { throw ApiFailure(e.status,"VPN_PLUGIN_QUARANTINED") }
        if (backup.sha256 == active.sha256 || !health.healthy(backup.sha256) || health.quarantined(backup.sha256) ||
            !withContext(Dispatchers.IO) { store.cached(backup) }) throw ApiFailure(0,"VPN_PLUGIN_QUARANTINED")
        return backup
    }
    private fun wifi(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }
    suspend fun prepare(asset: EngineAsset, consent: suspend () -> Boolean, progress: (Int) -> Unit): Boolean = lock.withLock {
        if (withContext(Dispatchers.IO) { store.cached(asset) }) return true
        val wifiOnly = wifi()
        if (!wifiOnly && !consent()) return false
        progress(0)
        withContext(Dispatchers.IO) {
            val part = File(context.cacheDir, "vpn-${asset.sha256}.part")
            val spec = Asset(asset.sha256, asset.downloadUrl, asset.sha256, asset.size, asset.signatureB64, 128L shl 20, plugin = true)
            UpdateRepository(api, PatchVerifier(BuildConfig.VPN_PUBLIC_KEY)).download(spec,part) {
                if (wifiOnly && !wifi()) throw ApiFailure(0,"VPN_NETWORK_CHANGED")
                progress(it)
            }
            try { store.install(asset,part) } finally {
                part.delete(); File(part.parentFile,"${part.name}.etag").delete()
            }
        }
        true
    }
    suspend fun session(room: Room, deviceId: String, headerEncryption: Boolean): String {
        val key = if (room.engineId == "tailcat") X25519PrivateKeyParameters(SecureRandom()) else null
        val pub = key?.generatePublicKey()?.encoded?.let(Base64::toBase64String).orEmpty()
        val body = auth.authorized { api.request(HttpMethod.Post,"/rooms/${room.roomCode}/session",it) {
            contentType(ContentType.Application.Json); setBody(SessionRequest(deviceId,pub))
        } }.expect(HttpStatusCode.OK).body<SessionConfig>()
        require(room.engineId == body.engineId && room.engineProtocol == body.protocol)
        val config = body.config.toMutableMap()
        if (key != null) {
            config["publicKey"] = JsonPrimitive(pub)
            config["privateKey"] = JsonPrimitive(Base64.toBase64String(key.encoded))
        } else if (room.engineId == "n2n" && !headerEncryption) config["headerEnc"] = JsonPrimitive(false)
        return JsonObject(config).toString()
    }
}
