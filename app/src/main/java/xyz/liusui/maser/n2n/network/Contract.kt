package xyz.liusui.maser.n2n.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val wire = Json { ignoreUnknownKeys = true; explicitNulls = false }

@Serializable data class User(val id: String, val email: String, val nickname: String, val role: String, val status: String, val createdAt: String)
@Serializable data class Tokens(val accessToken: String, val refreshToken: String, val expiresIn: Long, val refreshExpiresIn: Long, val user: User)
@Serializable data class SendCode(val email: String, val purpose: String)
@Serializable data class CodeSent(val sent: Boolean)
@Serializable data class Register(val email: String, val password: String, val code: String, val nickname: String, val inviteCode: String? = null)
@Serializable data class Login(val email: String, val password: String, val deviceId: String? = null, val deviceName: String? = null)
@Serializable data class Refresh(val refreshToken: String)
@Serializable data class ResetPassword(val email: String, val code: String, val newPassword: String)
@Serializable data class ProxyApp(
    val packageName: String,
    val label: String,
    val enabled: Boolean,
    val category: String = "other",
    val iconUrl: String = "",
)
@Serializable data class Features(
    val enableRegistration: Boolean,
    val requireInviteCode: Boolean,
    val enableRooms: Boolean,
    val enableHeaderEncryption: Boolean,
    val maintenanceMode: Boolean,
)
@Serializable data class Announcement(val enabled: Boolean, val title: String, val content: String, val level: String)
@Serializable data class ThemeConfig(
    val overrideMode: String = "auto",
    val forcedTheme: String = "",
    val activeTheme: String = "default",
    val windowStart: String = "",
    val windowEnd: String = "",
    val beijingDate: String = "",
)
@Serializable data class Config(
    val proxyApps: List<ProxyApp>,
    val features: Features,
    val announcement: Announcement,
    val minSupportedVersionCode: Long,
    val configVersion: Long,
    val proxyAppPackages: List<String>,
    val updatedAt: String,
    val theme: ThemeConfig? = null,
    val defaultEngine: String = "n2n",
    val engineMinMembers: Int = 1,
    val engineMaxMembers: Int = 100,
)
@Serializable data class Room(
    val roomCode: String,
    val name: String,
    val ownerId: String,
    val ownerNickname: String = "",
    val serverId: String = "",
    val maxMembers: Int,
    val memberCount: Int,
    val hasPassword: Boolean,
    val closed: Boolean,
    val isMember: Boolean = false,
    val joinedBefore: Boolean = false,
    val lastJoinedAt: String? = null,
    val createdAt: String,
    val lastActiveAt: String,
    val connectConfig: Connect? = null,
    val engineId: String = "n2n",
    val engineProtocol: Int = 1,
)
@Serializable data class RoomMember(val userId: String, val nickname: String, val isOwner: Boolean, val joinedAt: String)
@Serializable data class RoomBan(val userId: String, val nickname: String, val createdAt: String)
@Serializable data class RoomDetail(val room: Room, val members: List<RoomMember>, val bans: List<RoomBan> = emptyList())
@Serializable data class RoomInvite(val token: String, val roomCode: String, val url: String, val expiresAt: String, val createdAt: String)
@Serializable data class RoomStatus(val roomCode: String, val closed: Boolean, val isMember: Boolean, val isOwner: Boolean, val banned: Boolean)
@Serializable data class Connect(
    val supernodeAddr: String,
    val community: String,
    val encryptionKey: String,
    val encryptionMode: String,
    val headerEnc: Boolean,
    val version: Int,
    val mtu: Int,
    val ipMode: Int,
    val netmask: String,
)
@Serializable data class CreateRoom(val name: String, val maxMembers: Int? = null, val password: String? = null, val engineId: String)
@Serializable data class RoomEngineOption(val engineId: String, val ready: Boolean)
@Serializable data class RoomEngineOptions(val engines: List<RoomEngineOption>, val defaultEngine: String = "n2n")
@Serializable data class JoinRoom(val roomCode: String, val password: String? = null)
@Serializable data class JoinInviteRequest(val token: String)
@Serializable data class CreateRoomInvite(val ttlDays: Int)
@Serializable data class UpdateRoomSettings(val password: String? = null, val clearPassword: Boolean = false, val maxMembers: Int? = null)
@Serializable data class KickMemberRequest(val userId: String, val ban: Boolean = false)
@Serializable data class Check(
    val versionCode: Long,
    val versionName: String? = null,
    val baseApkSha256: String? = null,
    val abi: String,
    val sdkInt: Int,
    val deviceId: String,
)
@Serializable enum class Action { NONE, BSDIFF_APK, FULL_APK }
@Serializable data class Decision(val action: Action, val artifact: Download? = null, val serverTime: String)
@Serializable data class Download(
    val id: String,
    val tier: Action,
    val versionCode: Long,
    val versionName: String,
    val size: Long,
    val sha256: String,
    val signatureB64: String,
    val downloadUrl: String,
    val releaseNotes: String,
    val mandatory: Boolean,
    val fullFallbackUrl: String? = null,
    val fullFallbackSha256: String? = null,
    val fullFallbackSize: Long? = null,
    val baseApkSha256: String = "",
)
@Serializable enum class ReportStatus { DOWNLOADED, VERIFIED, APPLIED, FAILED, ROLLED_BACK, REVOKED_CLEANED }
@Serializable data class ReportInput(
    val artifactId: String,
    val deviceId: String,
    val versionCode: Long,
    val status: ReportStatus,
    val errorCode: String? = null,
    val errorMessage: String? = null,
)
@Serializable data class ApiError(val error: ErrorDetail)
@Serializable data class ErrorDetail(val code: String, val message: String)

@Serializable internal data class RoomClosedPayload(val roomCode: String, val reason: String = "")
@Serializable internal data class MemberKickedPayload(val roomCode: String, val banned: Boolean = false, val reason: String = "")
@Serializable internal data class RoomUpdatedPayload(val roomCode: String = "")
@Serializable internal data class SessionRevokedPayload(val reason: String = "")

sealed interface ServerEvent {
    data object Connected : ServerEvent
    data object Reconnected : ServerEvent
    data class RoomClosed(val roomCode: String, val reason: String) : ServerEvent
    data class MemberKicked(val roomCode: String, val banned: Boolean, val reason: String) : ServerEvent
    data class RoomUpdated(val roomCode: String) : ServerEvent
    data class SessionRevoked(val reason: String) : ServerEvent
}
