package xyz.liusui.maser.n2n.update

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.util.encoders.Base64
import java.io.File
import java.security.MessageDigest
import java.util.Locale

private val digestPattern = Regex("[0-9a-f]{64}")

class PatchVerifier internal constructor(private val publicKeyB64: String) {
    constructor() : this(xyz.liusui.maser.n2n.BuildConfig.PATCH_PUBLIC_KEY)

    internal fun verifySignature(message: ByteArray, signature: String) {
        val bytes = decodeCanonicalBase64(signature, 64)
        val key = Ed25519PublicKeyParameters(decodeCanonicalBase64(publicKeyB64, 32), 0)
        require(Ed25519Signer().run { init(false, key); update(message, 0, message.size); verifySignature(bytes) }) { "Invalid Ed25519 signature" }
    }

    fun verifyArtifact(file: File, hash: String, signature: String) {
        require(digestPattern.matches(hash))
        val digest = sha256(file)
        require(hex(digest) == hash) { "Artifact SHA-256 mismatch" }
        verifySignature(digest, signature)
    }

    companion object {
        private fun decodeCanonicalBase64(value: String, size: Int): ByteArray {
            require(value.length == (size + 2) / 3 * 4)
            return Base64.decode(value).also { require(it.size == size && Base64.toBase64String(it) == value) }
        }
        fun sha256(file: File): ByteArray = MessageDigest.getInstance("SHA-256").apply {
            file.inputStream().buffered().use { src ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = src.read(b)
                    if (n < 0) break
                    update(b, 0, n)
                }
            }
        }.digest()
        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
    }
}
