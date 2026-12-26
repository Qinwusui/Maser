package xyz.liusui.maser.n2n

import java.io.File
import org.bouncycastle.util.encoders.Base64
import org.bouncycastle.util.encoders.Hex
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import xyz.liusui.maser.n2n.update.PatchVerifier

class UpdateIntegrityTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun fixture(name: String) = requireNotNull(javaClass.getResourceAsStream("/updates/$name")).use { it.readBytes() }
    private fun fixtureFile(name: String) = temporary.newFile(name).apply { writeBytes(fixture(name)) }
    private val fixtureKey get() = fixture("fixture.pub").decodeToString().trim()

    @Test fun bsdiffDetachedSignatureUsesRawDigestFromGo() {
        val patch = fixtureFile("update.bsdiff")
        assertEquals("BSDIFF40", patch.inputStream().use { it.readNBytes(8).decodeToString() })
        val hash = PatchVerifier.hex(PatchVerifier.sha256(patch))
        val signature = fixture("update.bsdiff.sig").decodeToString().trim()
        PatchVerifier(fixtureKey).verifyArtifact(patch, hash, signature)
        assertThrows(IllegalArgumentException::class.java) { PatchVerifier().verifyArtifact(patch, hash, signature) }
        assertThrows(IllegalArgumentException::class.java) { PatchVerifier(fixtureKey).verifySignature(hash.toByteArray(), signature) }
        patch.appendBytes(byteArrayOf(0))
        assertThrows(IllegalArgumentException::class.java) { PatchVerifier(fixtureKey).verifyArtifact(patch, hash, signature) }
    }

    @Test fun rfc8032PureEd25519Vector() {
        val key = Hex.decode("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val signature = Hex.decode(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        )
        PatchVerifier(Base64.toBase64String(key)).verifySignature(byteArrayOf(), Base64.toBase64String(signature))
    }
}
