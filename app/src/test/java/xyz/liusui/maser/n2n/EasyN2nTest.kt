package xyz.liusui.maser.n2n

import org.bouncycastle.util.encoders.Base64
import org.junit.Assert.*
import org.junit.Test
import xyz.liusui.maser.n2n.network.Announcement
import xyz.liusui.maser.n2n.network.Config
import xyz.liusui.maser.n2n.network.Connect
import xyz.liusui.maser.n2n.network.Features
import xyz.liusui.maser.n2n.ui.AppState
import xyz.liusui.maser.n2n.ui.Dialog
import xyz.liusui.maser.n2n.ui.IntentM
import xyz.liusui.maser.n2n.ui.Tab
import xyz.liusui.maser.n2n.ui.buildEasyN2nParams
import xyz.liusui.maser.n2n.ui.reduceApp

class EasyN2nTest {
    private val node = "node.example.invalid:7654"
    private val groupFixture = "test-group"
    private val keyFixture = "test-key"
    private val connect = Connect(node, groupFixture, keyFixture, "AES-CBC", true, 3, 1400, 1, "255.255.255.0")
    private val allowed = AppState(config = Config(emptyList(),
        Features(enableRegistration = false, requireInviteCode = false, enableRooms = true,
            enableHeaderEncryption = true, maintenanceMode = false),
        Announcement(false, "", "", ""), 0, 1, emptyList(), ""))

    private fun build(input: Connect = connect, headerEnabled: Boolean = true) =
        buildEasyN2nParams("测试房间", "ABCDEF", input, headerEnabled)

    @Test fun mapsAllSupportedCiphers() {
        mapOf("Twofish" to "-A2", "AES-CBC" to "-A3", "ChaCha20" to "-A4", "Speck" to "-A5").forEach { (mode, flag) ->
            val params = build(connect.copy(encryptionMode = mode))
            assertEquals(mode, params.encryptionMode)
            assertEquals(flag, params.cipherFlag)
            assertEquals("$flag -H -E -M 1400", params.extraArgs)
        }
    }

    @Test fun rejectsUnsupportedCipher() {
        assertThrows(IllegalArgumentException::class.java) { build(connect.copy(encryptionMode = "None")) }
    }

    @Test fun headerEncryptionRequiresBothFlags() {
        for (roomFlag in listOf(true, false)) for (policyFlag in listOf(true, false)) {
            val params = build(connect.copy(headerEnc = roomFlag), policyFlag)
            val expected = roomFlag && policyFlag
            assertEquals(expected, params.headerEnc)
            assertEquals(if (expected) "-A3 -H -E -M 1400" else "-A3 -E -M 1400", params.extraArgs)
            val headerArg = if (expected) "-H\r\n" else ""
            assertEquals("-k $keyFixture\r\n-A3\r\n${headerArg}-E\r\n-M 1400", decodeShareArgs(params.shareLink))
        }
    }

    private fun decodeShareArgs(shareLink: String?): String {
        val link = checkNotNull(shareLink)
        val parts = Base64.decode(link.removePrefix("easyn2n://")).toString(Charsets.UTF_8).split('@')
        assertEquals(4, parts.size)
        assertEquals(node, parts[0])
        assertEquals(groupFixture, parts[1])
        assertEquals("auto", parts[2])
        return Base64.decode(parts[3]).toString(Charsets.UTF_8)
    }

    @Test fun shareLinkRoundTripsWithCrLfAndManualArgsUseLf() {
        val params = build()
        assertEquals("-k $keyFixture\r\n-A3\r\n-H\r\n-E\r\n-M 1400", decodeShareArgs(params.shareLink))
        assertEquals("-k $keyFixture\n-A3\n-H\n-E\n-M 1400", params.customArgs)
    }

    @Test fun atSignInServerOrGroupDisablesOnlyShareLink() {
        for (input in listOf(connect.copy(supernodeAddr = "@$node"), connect.copy(community = "$groupFixture@"))) {
            val params = build(input)
            assertNull(params.shareLink)
            assertFalse(params.summaryText.contains("EasyN2N 一键导入："))
            assertEquals("-k $keyFixture\n-A3\n-H\n-E\n-M 1400", params.customArgs)
        }
    }

    @Test fun requiresRoomPolicyAndParametersToShowDialog() {
        val show = IntentM.Show(Dialog.EASYN2N)
        assertSame(allowed, reduceApp(allowed, show))
        val params = build()
        val blocked = AppState(easyN2n = params)
        assertSame(blocked, reduceApp(blocked, show))
        val opened = reduceApp(allowed.copy(easyN2n = params), show)
        assertEquals(Dialog.EASYN2N, opened.dialog)
        assertSame(params, opened.easyN2n)
    }

    @Test fun clearsParamsOnDismissOrNavigation() {
        val opened = allowed.copy(dialog = Dialog.EASYN2N, easyN2n = build())
        assertNull(reduceApp(opened, IntentM.Show(null)).easyN2n)
        val navigated = reduceApp(opened, IntentM.Navigate(Tab.SETTINGS))
        assertEquals(Tab.SETTINGS, navigated.tab)
        assertNull(navigated.dialog)
        assertNull(navigated.easyN2n)
    }

    @Test fun paramsStringRedactsSecrets() {
        assertEquals("EasyN2nParams([redacted])", build().toString())
    }
}
