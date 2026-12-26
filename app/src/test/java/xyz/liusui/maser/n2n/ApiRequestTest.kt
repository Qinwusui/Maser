package xyz.liusui.maser.n2n

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.contentType
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath

import io.ktor.http.content.TextContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.liusui.maser.n2n.network.Api
import xyz.liusui.maser.n2n.network.JoinRoom
import xyz.liusui.maser.n2n.network.wire

class ApiRequestTest {
    @Test fun sendsPerRequestHeadersAndJsonToTheEngine() = runTest {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/v1/rooms/join", request.url.encodedPath)
            assertEquals("Bearer test-access", request.headers[HttpHeaders.Authorization])
            assertEquals("verification", request.headers["X-Request-Context"])
            val body = request.body as TextContent
            assertEquals(ContentType.Application.Json, body.contentType.withoutParameters())
            assertEquals("""{"roomCode":"ABCDEF"}""", body.text)
            respond("", HttpStatusCode.OK)
        }
        HttpClient(engine) { install(ContentNegotiation) { json(wire) } }.use { http ->
            val api = Api(http, "https://example.invalid") {}
            api.request(HttpMethod.Post, "/rooms/join", "test-access") {
                header("X-Request-Context", "verification")
                contentType(ContentType.Application.Json)
                setBody(JoinRoom("ABCDEF"))
            }
        }
    }
}
