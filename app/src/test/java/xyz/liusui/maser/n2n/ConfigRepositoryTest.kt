package xyz.liusui.maser.n2n

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import io.ktor.http.headers
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import xyz.liusui.maser.n2n.network.Announcement
import xyz.liusui.maser.n2n.network.Api
import xyz.liusui.maser.n2n.network.Config
import xyz.liusui.maser.n2n.network.ConfigRepository
import xyz.liusui.maser.n2n.network.ConfigStorage
import xyz.liusui.maser.n2n.network.Features
import xyz.liusui.maser.n2n.network.ThemeConfig
import xyz.liusui.maser.n2n.network.wire

class ConfigRepositoryTest {
    private val config1 = Config(
        proxyApps = emptyList(),
        features = Features(true, false, true, true, false),
        announcement = Announcement(false, "", "", "info"),
        minSupportedVersionCode = 1,
        configVersion = 1,
        proxyAppPackages = emptyList(),
        updatedAt = "2026-01-01T00:00:00Z",
        theme = ThemeConfig("auto", "", "christmas", "2026-12-23", "2026-12-27", "2026-12-26"),
    )

    @Test fun acceptsCloudflareWeakEtag() = runTest { assertSavesConfig("W/\"config-1-auto-christmas-2026-12-23-2026-12-27-2026-12-26\"") }
    @Test fun acceptsStrongEtag() = runTest { assertSavesConfig("\"config-1\"") }
    @Test fun acceptsMissingEtag() = runTest { assertSavesConfig(null) }

    @Test fun rejectsMismatchedEtagsWithoutOverwritingCache() = runTest {
        for (etag in listOf("W/\"config-2\"", "\"config-2\"", "\"config-10\"")) {
            assertRejectedConfig(config1, etag)
        }
    }

    @Test fun rejectsNegativeVersionEvenWithMatchingEtag() = runTest {
        assertRejectedConfig(config1.copy(configVersion = -1), "\"config--1\"")
    }

    @Test fun sendsDynamicThemeEtagThenPreservesCacheOnNotModified() = runTest {
        val dynamicTag = "\"config-1-auto-christmas-2026-12-23-2026-12-27-2026-12-26\""
        var requests = 0
        withRepository(handler = { request ->
            when (++requests) {
                1 -> {
                    assertConfigRequest(request, null)
                    respondConfig(config1, "W/$dynamicTag")
                }
                2 -> {
                    assertConfigRequest(request, dynamicTag)
                    respond("", HttpStatusCode.NotModified)
                }
                else -> error("Unexpected config request")
            }
        }) { repository, storage ->
            repository.sync()
            repository.sync()
            assertEquals(2, requests)
            assertEquals(listOf(config1), storage.writes)
            assertEquals(dynamicTag, storage.etag)
            assertEquals(config1, repository.config.first())
        }
    }

    @Test fun overlappingSyncReadsEtagAfterFirstSyncCommits() = runTest {
        val dynamicTag = "\"config-1-auto-christmas-2026-12-23-2026-12-27-2026-12-26\""
        val firstRequestStarted = CompletableDeferred<Unit>()
        val releaseFirstResponse = CompletableDeferred<Unit>()
        withRepository(handler = { request ->
            if (firstRequestStarted.complete(Unit)) {
                assertConfigRequest(request, null)
                releaseFirstResponse.await()
                respondConfig(config1, dynamicTag)
            } else {
                assertConfigRequest(request, dynamicTag)
                respond("", HttpStatusCode.NotModified)
            }
        }) { repository, storage ->
            coroutineScope {
                val first = async { repository.sync() }
                firstRequestStarted.await()
                val second = async(start = CoroutineStart.UNDISPATCHED) { repository.sync() }
                releaseFirstResponse.complete(Unit)
                first.await()
                second.await()
            }
            assertEquals(listOf(config1), storage.writes)
            assertEquals(config1, repository.config.first())
        }
    }

    private suspend fun assertSavesConfig(etag: String?) {
        withRepository(handler = { request ->
            assertConfigRequest(request, null)
            respondConfig(config1, etag)
        }) { repository, storage ->
            repository.sync()
            assertEquals(listOf(config1), storage.writes)
            assertEquals(1L, storage.currentVersion())
            assertEquals(config1, repository.config.first())
        }
    }

    private suspend fun assertRejectedConfig(config: Config, etag: String) {
        val cached = config1.copy(configVersion = 0)
        withRepository(initial = cached, initialEtag = "\"config-0\"", handler = { request ->
            assertConfigRequest(request, "\"config-0\"")
            respondConfig(config, etag)
        }) { repository, storage ->
            try {
                repository.sync()
                fail("Expected config validation to fail")
            } catch (_: IllegalArgumentException) {
                assertEquals(emptyList<Config>(), storage.writes)
                assertEquals(cached, repository.config.first())
            }
        }
    }

    private fun assertConfigRequest(request: HttpRequestData, cachedEtag: String?) {
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/v1/config", request.url.encodedPath)
        assertEquals("1", request.url.parameters["theme"])
        if (cachedEtag == null) {
            assertNull(request.headers[HttpHeaders.IfNoneMatch])
        } else {
            assertEquals(cachedEtag, request.headers[HttpHeaders.IfNoneMatch])
        }
    }

    private fun MockRequestHandleScope.respondConfig(config: Config, etag: String?) =
        respond(wire.encodeToString(config), HttpStatusCode.OK, headers {
            append(HttpHeaders.ContentType, "application/json")
            if (etag != null) append(HttpHeaders.ETag, etag)
        })

    private suspend fun withRepository(
        initial: Config? = null,
        initialEtag: String? = null,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend (ConfigRepository, MemoryConfigStorage) -> Unit,
    ) {
        HttpClient(MockEngine) {
            engine { addHandler(handler) }
            install(ContentNegotiation) { json(wire) }
        }.use { client ->
            val storage = MemoryConfigStorage(initial, initialEtag)
            block(ConfigRepository(Api(client, "https://example.invalid") {}, storage), storage)
        }
    }

    private class MemoryConfigStorage(initial: Config?, initialEtag: String?) : ConfigStorage {
        override val config = MutableStateFlow(initial)
        var etag: String? = initialEtag
        val writes = mutableListOf<Config>()
        override suspend fun currentVersion() = config.value?.configVersion
        override suspend fun currentEtag() = etag
        override suspend fun save(config: Config) {
            writes += config
            this.config.value = config
        }
        override suspend fun saveEtag(etag: String?) {
            this.etag = etag
        }
    }
}
