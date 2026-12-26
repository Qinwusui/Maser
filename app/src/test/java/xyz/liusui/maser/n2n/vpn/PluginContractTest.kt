package xyz.liusui.maser.n2n.vpn

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.File

class PluginContractTest {
    @Test fun metadataBindsEngineAndOrigin() {
        val digest = "a".repeat(64)
        val valid = EngineAsset("tailcat",1,1,1,"arm64-v8a",24,123,digest,"/api/v1/vpn/download/$digest","")
        valid.checkMetadata("tailcat",1,24)
        listOf(valid.copy(engineId="n2n"),valid.copy(abi="x86"),valid.copy(minSdk=25),valid.copy(hostApi=2),
            valid.copy(protocol=2),valid.copy(size=Long.MAX_VALUE),valid.copy(version=0),valid.copy(downloadUrl="https://another.host/$digest"),
            valid.copy(downloadUrl="/api/v1/vpn/download/$digest?test=1")).forEach {
            assertThrows(IllegalArgumentException::class.java) { it.checkMetadata("tailcat",1,24) }
        }
    }
    @Test fun rejectWrongAbiAndPageSize() {
        val tmp = File.createTempFile("native-image-", ".so")
        try {
            val image = ByteBuffer.allocate(120).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(0,0x464c457f); put(4,2); put(5,1); putShort(16,3); putShort(18,183)
                putLong(32,64); putShort(54,56); putShort(56,1); putInt(64,1); putLong(112,16384)
            }
            tmp.writeBytes(image.array()); validateArm64Image(tmp)
            for (bad in listOf(4096L,0L,20000L)) {
                image.putLong(112,bad); tmp.writeBytes(image.array())
                assertThrows(IllegalArgumentException::class.java) { validateArm64Image(tmp) }
            }
            image.putLong(112,16384); image.putShort(18,62); tmp.writeBytes(image.array())
            assertThrows(IllegalArgumentException::class.java) { validateArm64Image(tmp) }
        } finally { tmp.delete() }
    }
}
