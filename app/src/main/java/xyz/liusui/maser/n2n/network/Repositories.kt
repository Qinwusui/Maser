package xyz.liusui.maser.n2n.network

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.data.*

class ApiFailure(val status: Int, val code: String) : Exception(code)

class Api internal constructor(val client: HttpClient, val baseUrl: String, private val log: (String) -> Unit) {
    constructor() : this(productionClient(), BuildConfig.API_BASE_URL, { Log.d("MaserApi", it) })

    companion object {
        private fun productionClient() = HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = false
            engine { config { followRedirects(false); followSslRedirects(false); retryOnConnectionFailure(false) } }
            install(ContentNegotiation) { json(wire) }
            install(HttpTimeout) { connectTimeoutMillis = 15_000; socketTimeoutMillis = 30_000; requestTimeoutMillis = 45_000 }
        }
    }
    private val downloadPath = Regex("/api/v1/updates/download/[a-f0-9-]{36}")
    fun downloadUrl(path: String): String {
        require(downloadPath.matches(path)); return baseUrl + path
    }
    suspend fun request(method: HttpMethod, path: String, token: String? = null, configure: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        client.request("$baseUrl/api/v1$path") {
            this.method = method; accept(ContentType.Application.Json)
            header("X-Maser-Version", BuildConfig.VERSION_CODE.toString())
            token?.let { bearerAuth(it) }; configure.invoke(this)
        }.also {
            log("method=${method.value} status=${it.status.value}")
        }
}

suspend fun HttpResponse.expect(expected: HttpStatusCode): HttpResponse {
    if (status != expected) {
        val error = try { body<ApiError>().error.code.takeIf { Regex("[A-Z_]{1,64}").matches(it) } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        throw ApiFailure(status.value, error ?: "HTTP_ERROR")
    }
    return this
}

/** Conditional refresh prevents same-token replays, including stale responses from a previous login. */
class RefreshGate(private val store: SessionStore, private val rotate: suspend (String) -> Tokens) {
    private val mutex = Mutex()
    private val expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val authExpired = expired.asSharedFlow()
    suspend fun afterUnauthorized(rejected: Session): Session? = mutex.withLock {
        val current = store.getSession()?.takeIf { it.generation == rejected.generation } ?: return@withLock null
        if (current.accessToken != rejected.accessToken || current.refreshToken != rejected.refreshToken) return@withLock current
        withContext(NonCancellable) {
            try {
                rotate(current.refreshToken).session().copy(generation = current.generation).also { store.putSession(it) }
            } catch (e: ApiFailure) {
                if (e.status != 401 && e.code != "TOKEN_REUSED") throw e
                store.putSession(null); expired.tryEmit(Unit); null
            } catch (_: Exception) {
                store.putSession(null); expired.tryEmit(Unit); null
            }
        }
    }
    suspend fun replace(session: Session) = mutex.withLock { store.putSession(session) }
    suspend fun forceClear() = mutex.withLock { withContext(NonCancellable) { store.putSession(null) } }
    suspend fun logout(revoke: suspend (Session) -> Unit) = mutex.withLock {
        val session = store.getSession()
        try { if (session != null) revoke(session) } finally { withContext(NonCancellable) { store.putSession(null) } }
    }
}

class AuthRepository(private val api: Api, private val prefs: Preferences) {
    private val gate = RefreshGate(prefs, ::refresh)
    val authExpired = gate.authExpired
    val sessions = prefs.session
    suspend fun currentSession(): Session? = prefs.getSession()
    suspend fun refreshAfterUnauthorized(rejected: Session): Session? = gate.afterUnauthorized(rejected)
    suspend fun clearLocalSession() = gate.forceClear()
    suspend fun sendCode(email: String, reset: Boolean) = post<CodeSent>("/auth/send-code", SendCode(email, if (reset) "reset_password" else "register"), HttpStatusCode.OK)
    suspend fun register(request: Register) { gate.replace(post<Tokens>("/auth/register", request, HttpStatusCode.Created).session()) }
    suspend fun login(email: String, password: String) { gate.replace(post<Tokens>("/auth/login", Login(email, password, prefs.deviceId(), "android"), HttpStatusCode.OK).session()) }
    private suspend fun refresh(token: String) = post<Tokens>("/auth/refresh", Refresh(token), HttpStatusCode.OK)
    suspend fun resetPassword(request: ResetPassword) {
        api.request(HttpMethod.Post, "/auth/reset-password") { contentType(ContentType.Application.Json); setBody(request) }.expect(HttpStatusCode.NoContent)
    }
    suspend fun logout() = gate.logout { session ->
        val response = api.request(HttpMethod.Post, "/auth/logout", session.accessToken)
        if (response.status == HttpStatusCode.Unauthorized) {
            api.request(HttpMethod.Post, "/auth/logout") { contentType(ContentType.Application.Json); setBody(Refresh(session.refreshToken)) }.expect(HttpStatusCode.NoContent)
        } else response.expect(HttpStatusCode.NoContent)
    }
    suspend fun me(): User = authorized { api.request(HttpMethod.Get, "/user/me", it) }.expect(HttpStatusCode.OK).body()
    internal suspend fun authorized(block: suspend (token: String) -> HttpResponse): HttpResponse =
        authorizedSession { block(it.accessToken) }
    internal suspend fun authorizedSession(block: suspend (Session) -> HttpResponse): HttpResponse {
        val before = prefs.getSession() ?: throw ApiFailure(401, "UNAUTHORIZED")
        val response = block(before)
        return if (response.status != HttpStatusCode.Unauthorized) response else {
            val after = gate.afterUnauthorized(before) ?: throw ApiFailure(401, "UNAUTHORIZED")
            block(after)
        }
    }
    private suspend inline fun <reified Output> post(path: String, body: Any, status: HttpStatusCode): Output =
        api.request(HttpMethod.Post, path) {
            contentType(ContentType.Application.Json)
            when (body) {
                is Login -> setBody(body); is Register -> setBody(body); is Refresh -> setBody(body)
                is SendCode -> setBody(body); else -> error("Unexpected request type")
            }
        }.expect(status).body()
}

internal interface ConfigStorage {
    val config: Flow<Config?>
    suspend fun currentVersion(): Long?
    suspend fun currentEtag(): String? = null
    suspend fun save(config: Config)
    suspend fun saveEtag(etag: String?) {}
}

class ConfigRepository internal constructor(private val api: Api, private val storage: ConfigStorage) {
    constructor(api: Api, dao: CacheDao, prefs: Preferences) : this(api, object : ConfigStorage {
        override val config = dao.config().map { it?.let { row -> wire.decodeFromString<Config>(row.json) } }
        override suspend fun currentVersion() = dao.currentConfig()?.configVersion
        override suspend fun currentEtag() = prefs.configEtag()
        override suspend fun save(config: Config) {
            dao.saveConfig(0, config.configVersion, wire.encodeToString(config))
            prefs.rememberConfig(config.configVersion)
        }
        override suspend fun saveEtag(etag: String?) = prefs.saveConfigEtag(etag)
    })

    private val syncMutex = Mutex()
    val config = storage.config

    suspend fun sync() = syncMutex.withLock {
        val cachedVersion = storage.currentVersion()
        val cachedEtag = storage.currentEtag()
        val response = api.request(HttpMethod.Get, "/config") {
            parameter("theme", 1)
            if (cachedEtag != null) {
                header(HttpHeaders.IfNoneMatch, cachedEtag)
            }
        }
        if (response.status == HttpStatusCode.NotModified) {
            requireNotNull(cachedVersion)
            return@withLock
        }
        val config = response.expect(HttpStatusCode.OK).body<Config>()
        require(config.configVersion >= 0)
        val prefix = "\"config-${config.configVersion}"
        val normalizedEtag = response.headers[HttpHeaders.ETag]?.trim()?.removePrefix("W/")
        if (normalizedEtag != null) {
            val validPrefix = normalizedEtag.startsWith("$prefix\"") || normalizedEtag.startsWith("$prefix-")
            require(validPrefix && normalizedEtag.endsWith("\""))
        }
        storage.save(config)
        storage.saveEtag(normalizedEtag)
    }
}

class RoomRepository(private val api: Api, private val auth: AuthRepository, private val cache: CacheDao) {
    fun rooms(userId: String): Flow<List<Room>> = cache.rooms(userId).map { rows ->
        rows.map { wire.decodeFromString<Room>(it.json) }
    }
    suspend fun list(): List<Room> {
        val all = mutableListOf<Room>()
        var sessionUser = ""
        for (offset in 0..1_000_000 step 200) {
            lateinit var session: Session
            val page = auth.authorizedSession {
                session = it
                api.request(HttpMethod.Get, "/rooms", it.accessToken) { parameter("limit", 200); parameter("offset", offset) }
            }.expect(HttpStatusCode.OK).body<List<Room>>()
            sessionUser = session.user.id
            all += page
            if (page.size < 200) break
        }
        if (sessionUser.isNotEmpty()) {
            cache.replaceRooms(
                sessionUser,
                all.mapIndexed { idx, room -> RoomEntity(sessionUser, room.roomCode, idx, wire.encodeToString(room.copy(connectConfig = null))) }
            )
        }
        return all
    }
    suspend fun creationOptions(): RoomEngineOptions =
        auth.authorized { api.request(HttpMethod.Get, "/vpn/room-engines", it) }.expect(HttpStatusCode.OK).body()
    suspend fun create(body: CreateRoom): Room = roomRequest("/rooms", HttpStatusCode.Created) { setBody(body) }
    suspend fun join(body: JoinRoom): Room = roomRequest("/rooms/join", HttpStatusCode.OK) { setBody(body.copy(roomCode = roomCode(body.roomCode))) }
    suspend fun joinInvite(token: String): Room = roomRequest("/rooms/join-invite", HttpStatusCode.OK) { setBody(JoinInviteRequest(token.trim())) }
    private suspend fun roomRequest(path: String, status: HttpStatusCode, payload: HttpRequestBuilder.() -> Unit): Room {
        val room = auth.authorized {
            api.request(HttpMethod.Post, path, it) { contentType(ContentType.Application.Json); payload() }
        }.expect(status).body<Room>()
        runCatching { list() }
        return room.copy(connectConfig = null)
    }
    suspend fun detail(code: String): RoomDetail =
        auth.authorized { api.request(HttpMethod.Get, "/rooms/${roomCode(code)}", it) }.expect(HttpStatusCode.OK).body()
    suspend fun status(code: String): RoomStatus =
        auth.authorized { api.request(HttpMethod.Get, "/rooms/${roomCode(code)}/status", it) }.expect(HttpStatusCode.OK).body()
    suspend fun connect(code: String): Connect =
        auth.authorized { api.request(HttpMethod.Get, "/rooms/${roomCode(code)}/connect", it) }.expect(HttpStatusCode.OK).body()
    suspend fun leave(code: String) {
        auth.authorized { api.request(HttpMethod.Post, "/rooms/${roomCode(code)}/leave", it) }.expect(HttpStatusCode.NoContent)
        runCatching { list() }
    }
    suspend fun delete(code: String) {
        auth.authorized { api.request(HttpMethod.Delete, "/rooms/${roomCode(code)}", it) }.expect(HttpStatusCode.NoContent)
        runCatching { list() }
    }
    suspend fun kick(code: String, userId: String, ban: Boolean) {
        auth.authorized {
            api.request(HttpMethod.Post, "/rooms/${roomCode(code)}/kick", it) {
                contentType(ContentType.Application.Json); setBody(KickMemberRequest(userId, ban))
            }
        }.expect(HttpStatusCode.NoContent)
    }
    suspend fun unban(code: String, userId: String) {
        auth.authorized { api.request(HttpMethod.Delete, "/rooms/${roomCode(code)}/bans/$userId", it) }.expect(HttpStatusCode.NoContent)
    }
    suspend fun updateSettings(code: String, body: UpdateRoomSettings): Room =
        auth.authorized {
            api.request(HttpMethod.Patch, "/rooms/${roomCode(code)}", it) {
                contentType(ContentType.Application.Json); setBody(body)
            }
        }.expect(HttpStatusCode.OK).body<Room>().also { runCatching { list() } }
    suspend fun createInvite(code: String, ttlDays: Int): RoomInvite =
        auth.authorized {
            api.request(HttpMethod.Post, "/rooms/${roomCode(code)}/invites", it) {
                contentType(ContentType.Application.Json); setBody(CreateRoomInvite(ttlDays))
            }
        }.expect(HttpStatusCode.Created).body()
    private fun roomCode(code: String) = code.trim().uppercase().also { require(Regex("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}").matches(it)) }
}
