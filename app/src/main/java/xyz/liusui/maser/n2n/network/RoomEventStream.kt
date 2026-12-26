package xyz.liusui.maser.n2n.network

import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import xyz.liusui.maser.n2n.vpn.VpnPhase
import xyz.liusui.maser.n2n.vpn.VpnStateController
import xyz.liusui.maser.n2n.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

internal fun parseSseEvent(eventName: String, data: String): ServerEvent? = runCatching {
    when (eventName) {
        "connected" -> ServerEvent.Connected
        "room_closed" -> wire.decodeFromString<RoomClosedPayload>(data).let { ServerEvent.RoomClosed(it.roomCode, it.reason) }
        "member_kicked" -> wire.decodeFromString<MemberKickedPayload>(data).let { ServerEvent.MemberKicked(it.roomCode, it.banned, it.reason) }
        "room_updated" -> wire.decodeFromString<RoomUpdatedPayload>(data).let { ServerEvent.RoomUpdated(it.roomCode) }
        "session_revoked" -> wire.decodeFromString<SessionRevokedPayload>(data).let { ServerEvent.SessionRevoked(it.reason) }
        else -> null
    }
}.getOrNull()

class RoomEventStream(
    private val auth: AuthRepository,
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS) // Server sends ': ping' every 20s.
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(false)
        .build()
    private val foreground = MutableStateFlow(false)
    private val mutableEvents = MutableSharedFlow<ServerEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ServerEvent> = mutableEvents.asSharedFlow()
    private var job: Job? = null

    init {
        scope.launch {
            combine(
                auth.sessions.map { it?.user?.id to it?.generation }.distinctUntilChanged(),
                foreground,
                VpnStateController.state.map { it.phase !in setOf(VpnPhase.IDLE, VpnPhase.FAILED) }.distinctUntilChanged(),
            ) { (uid, gen), fg, vpnActive ->
                Triple(uid, gen, fg || vpnActive)
            }.distinctUntilChanged().collect { (uid, _, shouldRun) ->
                if (uid != null && shouldRun) startLoop() else stopLoop()
            }
        }
    }

    fun setForeground(active: Boolean) {
        foreground.value = active
    }

    private fun startLoop() {
        if (job?.isActive == true) return
        job = scope.launch {
            var backoffMs = 1_000L
            var connectedOnce = false
            while (isActive) {
                val session = auth.currentSession() ?: break
                val req = Request.Builder()
                    .url("$baseUrl/api/v1/events")
                    .header("Accept", "text/event-stream")
                    .header("Cache-Control", "no-cache")
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .build()
                var resp: Response? = null
                try {
                    resp = client.newCall(req).execute()
                    if (resp.code == 401) {
                        resp.close()
                        val refreshed = auth.refreshAfterUnauthorized(session)
                        if (refreshed == null) break
                        backoffMs = 500L
                        continue
                    }
                    if (!resp.isSuccessful) {
                        Log.w("MaserSSE", "SSE HTTP status=${resp.code}")
                        resp.close()
                        delay(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
                        continue
                    }
                    val body = resp.body
                    Log.d("MaserSSE", "connected")
                    backoffMs = 1_000L
                    if (connectedOnce) mutableEvents.tryEmit(ServerEvent.Reconnected)
                    connectedOnce = true
                    BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                        var currentEvent = ""
                        val dataBuf = StringBuilder()
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            when {
                                line.startsWith(":") -> Unit // heartbeat
                                line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                                line.startsWith("data:") -> {
                                    if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                                    dataBuf.append(line.removePrefix("data:").trim())
                                }
                                line.isEmpty() -> {
                                    if (currentEvent.isNotEmpty() && dataBuf.isNotEmpty()) {
                                        parseSseEvent(currentEvent, dataBuf.toString())?.let { mutableEvents.tryEmit(it) }
                                    }
                                    currentEvent = ""
                                    dataBuf.setLength(0)
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("MaserSSE", "disconnected: ${e.javaClass.simpleName}")
                } finally {
                    runCatching { resp?.close() }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    private fun stopLoop() {
        job?.cancel()
        job = null
    }
}
