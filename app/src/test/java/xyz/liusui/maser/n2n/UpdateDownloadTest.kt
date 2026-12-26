package xyz.liusui.maser.n2n

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import xyz.liusui.maser.n2n.network.Api
import xyz.liusui.maser.n2n.network.Check
import xyz.liusui.maser.n2n.network.JoinRoom
import xyz.liusui.maser.n2n.network.wire
import xyz.liusui.maser.n2n.update.Asset
import xyz.liusui.maser.n2n.update.PatchVerifier
import xyz.liusui.maser.n2n.update.UpdateRepository
import java.io.File

class UpdateDownloadTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun fixture(name: String) = requireNotNull(javaClass.getResourceAsStream("/updates/$name")).use { it.readBytes() }
    private val id = "01234567-89ab-cdef-0123-456789abcdef"
    private suspend fun exercise(status: HttpStatusCode, returnedOffset: Int, contentRange: String?, expectsFailure: Boolean = false) {
        val bytes = fixture("update.bsdiff")
        val original = temporary.newFile().apply { writeBytes(bytes) }
        val hash = PatchVerifier.hex(PatchVerifier.sha256(original))
        val sig = fixture("update.bsdiff.sig").decodeToString().trim()
        val partial = temporary.newFile().apply { writeBytes(bytes.copyOf(27)) }
        val tag = "\"$hash\""
        File(partial.parentFile, "${partial.name}.etag").writeText(tag)
        val engine = MockEngine { request ->
            assertEquals("https://example.invalid/api/v1/updates/download/$id", request.url.toString())
            assertEquals("bytes=27-", request.headers[HttpHeaders.Range]); assertEquals(tag, request.headers[HttpHeaders.IfRange])
            assertNull(request.headers[HttpHeaders.Authorization])
            val extra = HeadersBuilder().apply {
                set(HttpHeaders.ETag, tag); set("X-Checksum-SHA256", hash); set("X-Signature-Ed25519", sig)
                set(HttpHeaders.ContentType, "application/octet-stream"); set(HttpHeaders.ContentLength, (bytes.size-returnedOffset).toString())
                contentRange?.let { set(HttpHeaders.ContentRange, it.replace("TOTAL", bytes.size.toString()).replace("END", (bytes.size - 1).toString())) }
            }.build()
            respond(bytes.copyOfRange(returnedOffset, bytes.size), status, extra)
        }
        HttpClient(engine) { install(HttpTimeout) }.use { http ->
            val verifier = PatchVerifier(fixture("fixture.pub").decodeToString().trim())
            val repo = UpdateRepository(Api(http, "https://example.invalid") {}, verifier)
            val spec = Asset(id, "/api/v1/updates/download/$id", hash, bytes.size.toLong(), sig, 272L * 1024 * 1024)
            if (expectsFailure) {
                val failed = runCatching { repo.download(spec, partial) {} }.exceptionOrNull()
                assertTrue(failed is IllegalArgumentException)
                assertArrayEquals(bytes.copyOf(27), partial.readBytes())
            } else {
                val progress = mutableListOf<Int>()
                val received = repo.download(spec, partial) { progress += it }
                repo.verify(partial, spec, received)
                assertArrayEquals(bytes, partial.readBytes()); assertEquals(100, progress.last())
            }
        }
    }
    @Test fun resumesOnlyWhenRangeMatches() = runTest { exercise(HttpStatusCode.PartialContent, 27, "bytes 27-END/TOTAL") }
    @Test fun ifRangeMissRestartsFromZero() = runTest { exercise(HttpStatusCode.OK, 0, null) }
    @Test fun mismatchedRangeNeverAppends() = runTest { exercise(HttpStatusCode.PartialContent, 27, "bytes 26-END/TOTAL", expectsFailure = true) }
    @Test fun clientRequestFieldNamesAndOmissionMatchGo() {
        assertEquals("""{"roomCode":"ABCDEF"}""", wire.encodeToString(JoinRoom("ABCDEF")))
        assertEquals("""{"versionCode":1,"abi":"arm64-v8a","sdkInt":24,"deviceId":"opaque"}""",
            wire.encodeToString(Check(1, abi = "arm64-v8a", sdkInt = 24, deviceId = "opaque")))
    }
}
