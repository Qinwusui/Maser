package xyz.liusui.maser.n2n.ui

import org.bouncycastle.util.encoders.Base64
import xyz.liusui.maser.n2n.network.Connect

internal data class EasyN2nParams(
    val roomName: String,
    val roomCode: String,
    val version: Int,
    val supernodeAddr: String,
    val community: String,
    val encryptionKey: String,
    val encryptionMode: String,
    val cipherFlag: String,
    val headerEnc: Boolean,
    val mtu: Int,
    val extraArgs: String,
    val customArgs: String,
    val shareLink: String?,
    val edgeCommand: String,
    val summaryText: String,
) {
    override fun toString() = "EasyN2nParams([redacted])"
}

internal fun buildEasyN2nParams(
    roomName: String,
    roomCode: String,
    connect: Connect,
    enableHeaderEncryption: Boolean,
): EasyN2nParams {
    require(connect.version == 3)
    require(connect.ipMode == 1)
    require(connect.netmask == "255.255.255.0")
    require(connect.mtu in 576..1500)
    require(listOf(connect.supernodeAddr, connect.community, connect.encryptionKey).all { value ->
        value.isNotBlank() && !value.any { it.isWhitespace() || it.isISOControl() }
    })
    val cipherFlag = when (connect.encryptionMode) {
        "Twofish" -> "-A2"
        "AES-CBC" -> "-A3"
        "ChaCha20" -> "-A4"
        "Speck" -> "-A5"
        else -> throw IllegalArgumentException("Unsupported N2N cipher")
    }
    val effectiveHeaderEnc = connect.headerEnc && enableHeaderEncryption
    val extraArgs = listOfNotNull(cipherFlag, "-H".takeIf { effectiveHeaderEnc }, "-E", "-M", connect.mtu.toString()).joinToString(" ")
    val edgeCommand = "edge -l ${connect.supernodeAddr} -c ${connect.community} -k ${connect.encryptionKey} $extraArgs"
    val customArgLines = listOfNotNull(
        "-k ${connect.encryptionKey}",
        cipherFlag,
        "-H".takeIf { effectiveHeaderEnc },
        "-E",
        "-M ${connect.mtu}",
    )
    val customArgs = customArgLines.joinToString("\n")
    val shareLink = if ('@' !in connect.supernodeAddr && '@' !in connect.community) {
        val encodedArgs = Base64.toBase64String(customArgLines.joinToString("\r\n").toByteArray(Charsets.UTF_8))
        val outer = "${connect.supernodeAddr}@${connect.community}@auto@$encodedArgs"
        "easyn2n://" + Base64.toBase64String(outer.toByteArray(Charsets.UTF_8))
    } else null
    val summaryText = buildString {
        appendLine("房间：$roomName（$roomCode）")
        appendLine("内核：N2N v3 · IP：自动分配")
        appendLine()
        if (shareLink != null) {
            appendLine("EasyN2N 一键导入：")
            appendLine(shareLink)
            appendLine()
        }
        appendLine("PC 端 EasyN2N 手动配置：")
        appendLine("① 服务器：${connect.supernodeAddr}")
        appendLine("② 小组名称：${connect.community}")
        appendLine("③ 软件设置 → 自定义参数：")
        appendLine(customArgs)
        appendLine()
        append("完整 edge v3 命令：$edgeCommand")
    }
    return EasyN2nParams(
        roomName = roomName,
        roomCode = roomCode,
        version = connect.version,
        supernodeAddr = connect.supernodeAddr,
        community = connect.community,
        encryptionKey = connect.encryptionKey,
        encryptionMode = connect.encryptionMode,
        cipherFlag = cipherFlag,
        headerEnc = effectiveHeaderEnc,
        mtu = connect.mtu,
        extraArgs = extraArgs,
        customArgs = customArgs,
        shareLink = shareLink,
        edgeCommand = edgeCommand,
        summaryText = summaryText,
    )
}
