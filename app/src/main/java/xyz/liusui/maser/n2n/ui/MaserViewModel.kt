package xyz.liusui.maser.n2n.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import xyz.liusui.maser.n2n.vpn.*
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.data.*
import xyz.liusui.maser.n2n.network.*
import xyz.liusui.maser.n2n.ui.theme.FestivalCalendar
import xyz.liusui.maser.n2n.ui.theme.MaserSkin
import xyz.liusui.maser.n2n.update.*
import java.util.Locale

internal enum class AuthPage { LOGIN, REGISTER, RESET }
internal enum class Tab { ROOMS, GAMES, SETTINGS }
internal enum class Field { EMAIL, PASSWORD, CODE, NICKNAME, INVITE, ROOM_NAME, ROOM_CODE, ROOM_PASSWORD, ROOM_CAPACITY, DETAIL_PASSWORD, DETAIL_CAPACITY }
internal enum class Dialog { CREATE, JOIN, NOTES, EASYN2N, DETAIL, SKIN_LIBRARY, CONFIRM_LEAVE, CONFIRM_CLOSE, CONFIRM_CREATE_SWITCH, CONFIRM_OWNER_LOGOUT, CONFIRM_KICK }

internal data class AuthForm(
    val page: AuthPage = AuthPage.LOGIN,
    val email: String = "",
    val password: String = "",
    val code: String = "",
    val nickname: String = "",
    val invite: String = "",
)
internal enum class RoomMethod(val id: String, val title: String, val capacity: IntRange) {
    N2N("n2n", "N2N", 1..100),
    TAILCAT("tailcat", "Tailcat", 2..40);

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: N2N
    }
}

internal data class RoomForm(
    val name: String = "",
    val code: String = "",
    val password: String = "",
    val capacity: String = "",
    val method: RoomMethod = RoomMethod.N2N,
    val available: Set<RoomMethod> = emptySet(),
    val hasGame: Boolean = false,
) {
    val validCapacity get() = capacity.isBlank() || capacity.toIntOrNull()?.let { it in method.capacity } == true
    val canCreate get() = method in available && validCapacity && (hasGame || method == RoomMethod.N2N)
}

internal fun RoomEngineOptions.createForm(hasGame: Boolean): RoomForm {
    val readyIds = engines.filter { it.ready }.map { it.engineId }
    val available = RoomMethod.entries.filterTo(mutableSetOf()) { it.id in readyIds }
    val suggested = RoomMethod.fromId(defaultEngine)
    val method = suggested.takeIf { it in available } ?: available.firstOrNull() ?: RoomMethod.N2N
    return RoomForm(method = method, available = available, hasGame = hasGame)
}
internal data class DetailForm(val password: String = "", val capacity: String = "")
internal enum class GameCategory(val key: String, val label: String, val badgeChar: String) {
    SANDBOX("sandbox", "沙盒建造与生存", "沙"),
    ROGUELIKE("roguelike", "Roguelike 与动作地牢", "牢"),
    STRATEGY("strategy", "策略 / RTS / 塔防", "略"),
    SHOOTER("shooter", "射击 / FPS / 对战", "射"),
    PARTY("party", "派对 / 合作 / 经营", "聚"),
    RACING("racing", "竞速赛车", "速"),
    EMULATOR("emulator", "联机模拟器", "模"),
    OTHER("other", "其他", "游");

    companion object {
        fun fromKey(key: String?): GameCategory = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

internal data class GameEntry(
    val packageName: String,
    val label: String,
    val installed: Boolean,
    val category: GameCategory = GameCategory.OTHER,
    val iconUrl: String = "",
)
internal data class PendingKick(val roomCode: String, val member: RoomMember, val ban: Boolean = false)

internal sealed interface PendingVpnAction {
    data class Create(val name: String, val capacity: Int?, val password: String?, val method: RoomMethod) : PendingVpnAction
    data class JoinLobby(val room: Room, val password: String?) : PendingVpnAction
    data class JoinByCode(val code: String, val password: String?) : PendingVpnAction
    data class JoinByInvite(val token: String) : PendingVpnAction
}

internal data class PluginDownload(val name: String, val size: Long, val percent: Int? = null, val retry: Boolean = false)
internal data class AppState(
    val initialized: Boolean = false,
    val user: User? = null,
    val config: Config? = null,
    val busy: Boolean = false,
    val pluginDownload: PluginDownload? = null,
    val refreshing: Boolean = false,
    val auth: AuthForm = AuthForm(),
    val cooldown: Int = 0,
    val tab: Tab = Tab.ROOMS,
    val appearance: Appearance = Appearance(),
    val startupAutoSkin: MaserSkin = FestivalCalendar.resolveAutoSkin(null, FestivalCalendar.todayBeijingDate()),
    val latestAutoSkin: MaserSkin = startupAutoSkin,
    val rooms: List<Room> = emptyList(),
    val roomForm: RoomForm = RoomForm(),
    val dialog: Dialog? = null,
    val easyN2n: EasyN2nParams? = null,
    val easyN2nTab: Int = 0,
    val roomDetail: RoomDetail? = null,
    val detailForm: DetailForm = DetailForm(),
    val generatedInvite: RoomInvite? = null,
    val inviteTtlDays: Int = 1,
    val targetRoom: Room? = null,
    val pendingKick: PendingKick? = null,
    val pendingInviteToken: String? = null,
    val games: List<GameEntry> = emptyList(),
    val selectedGameCategory: String = "all",
    val proxyApps: List<String> = emptyList(),
    val vpn: VpnConnectionState = VpnConnectionState(),
    val update: UpdateArtifactEntity? = null,
    val checking: Boolean = false,
) : UiState {
    val blocked get() = (config?.minSupportedVersionCode ?: 0) > BuildConfig.VERSION_CODE
    val effectiveSkin: MaserSkin get() = MaserSkin.fromId(appearance.skinPref) ?: startupAutoSkin
    val roomAllowed get() = !blocked && config?.features?.let { it.enableRooms && !it.maintenanceMode } == true
    val activeMemberRoom: Room? get() = user?.let { u -> rooms.firstOrNull { !it.closed && (it.ownerId == u.id || it.isMember) } }
    val ownedOpenRoom: Room? get() = user?.let { u -> rooms.firstOrNull { !it.closed && it.ownerId == u.id } }
    fun isOwner(r: Room): Boolean = user?.id == r.ownerId
    fun isAdmin(): Boolean = user?.role == "admin"
    fun canManageRoom(r: Room): Boolean = isOwner(r) || isAdmin()
}

internal sealed interface IntentM : UiIntent {
    data class AuthTab(val page: AuthPage) : IntentM
    data class Edit(val field: Field, val value: String) : IntentM
    data object Code : IntentM
    data object SignIn : IntentM
    data object RequestLogout : IntentM
    data object ConfirmLogout : IntentM
    data object RetryConfig : IntentM
    data object RefreshRooms : IntentM
    data class Navigate(val tab: Tab) : IntentM
    data class Show(val dialog: Dialog?) : IntentM
    data object RequestCreate : IntentM
    data object ConfirmCreateSwitch : IntentM
    data class SelectRoomMethod(val method: RoomMethod) : IntentM
    data object SubmitRoom : IntentM
    data class ClickJoinRoom(val room: Room) : IntentM
    data class RequestLeave(val room: Room) : IntentM
    data object ConfirmLeave : IntentM
    data class RequestClose(val room: Room) : IntentM
    data object ConfirmClose : IntentM
    data class OpenEasyN2n(val room: Room) : IntentM
    data class EasyN2nTab(val index: Int) : IntentM
    data class OpenDetail(val room: Room) : IntentM
    data class SetInviteTtl(val days: Int) : IntentM
    data object GenerateInvite : IntentM
    data class RequestKick(val roomCode: String, val member: RoomMember) : IntentM
    data class ToggleKickBan(val ban: Boolean) : IntentM
    data object ConfirmKick : IntentM
    data class Unban(val roomCode: String, val userId: String) : IntentM
    data object SaveRoomPassword : IntentM
    data object ClearRoomPassword : IntentM
    data object SaveRoomCapacity : IntentM
    data class ReceiveInvite(val token: String) : IntentM
    data object VpnGranted : IntentM
    data class PluginChoice(val allow: Boolean) : IntentM
    data object VpnDenied : IntentM
    data class OpenGame(val game: GameEntry) : IntentM
    data class SelectGameCategory(val key: String) : IntentM
    data class Copy(val value: String, val sensitive: Boolean = false) : IntentM
    data class Theme(val mode: ThemeMode) : IntentM
    data class SelectSkin(val skinPref: String) : IntentM
    data object CheckUpdate : IntentM
    data object InstallUpdate : IntentM
    data class InstallError(val id: String) : IntentM
}

internal sealed interface EffectM : UiEffect {
    data class Message(val text: String) : EffectM
    data class Clipboard(val value: String, val sensitive: Boolean = false) : EffectM
    data object VpnPermission : EffectM
    data class LaunchApp(val packageName: String) : EffectM
    data class Install(val id: String, val intent: Intent) : EffectM
}

private fun AppState.clearSensitiveDialogs(): AppState = copy(
    dialog = dialog.takeUnless { it == Dialog.EASYN2N || it == Dialog.DETAIL || it == Dialog.CONFIRM_KICK },
    easyN2n = null,
    roomDetail = null,
    generatedInvite = null,
    pendingKick = null,
)

internal fun sortGames(apps: List<ProxyApp>, installed: (String) -> Boolean, labelOf: (String) -> String?): List<GameEntry> =
    apps.filter { it.enabled }.mapIndexed { index, app ->
        val ok = installed(app.packageName)
        val display = if (ok) labelOf(app.packageName)?.takeIf(String::isNotBlank) ?: app.label.ifBlank { app.packageName }
        else app.label.ifBlank { app.packageName }
        index to GameEntry(
            packageName = app.packageName,
            label = display,
            installed = ok,
            category = GameCategory.fromKey(app.category),
            iconUrl = app.iconUrl,
        )
    }.sortedWith(
        compareByDescending<Pair<Int, GameEntry>> { it.second.installed }
            .thenBy { it.second.category.ordinal }
            .thenBy { it.first },
    ).map { it.second }

internal fun reduceApp(s: AppState, intent: IntentM): AppState = when (intent) {
    is IntentM.AuthTab -> if (intent.page == AuthPage.REGISTER && s.config?.features?.enableRegistration != true) s
        else s.copy(auth = AuthForm(page = intent.page, email = s.auth.email))
    is IntentM.Navigate -> s.copy(tab = intent.tab, dialog = null, easyN2n = null, roomDetail = null, generatedInvite = null, pendingKick = null)
    is IntentM.Edit -> {
        val v = intent.value
        when (intent.field) {
            Field.EMAIL -> s.copy(auth = s.auth.copy(email = v.take(320)))
            Field.PASSWORD -> s.copy(auth = s.auth.copy(password = v.take(256)))
            Field.CODE -> s.copy(auth = s.auth.copy(code = v.filter { it in '0'..'9' }.take(6)))
            Field.NICKNAME -> s.copy(auth = s.auth.copy(nickname = v.take(80)))
            Field.INVITE -> s.copy(auth = s.auth.copy(invite = v.take(128)))
            Field.ROOM_NAME -> s.copy(roomForm = s.roomForm.copy(name = v.take(128)))
            Field.ROOM_CODE -> s.copy(roomForm = s.roomForm.copy(code = v.trim().uppercase(Locale.ROOT).take(6)))
            Field.ROOM_PASSWORD -> s.copy(roomForm = s.roomForm.copy(password = v.take(256)))
            Field.ROOM_CAPACITY -> s.copy(roomForm = s.roomForm.copy(capacity = v.filter { it in '0'..'9' }.take(3)))
            Field.DETAIL_PASSWORD -> s.copy(detailForm = s.detailForm.copy(password = v.take(256)))
            Field.DETAIL_CAPACITY -> s.copy(detailForm = s.detailForm.copy(capacity = v.filter { it in '0'..'9' }.take(3)))
        }
    }
    is IntentM.SelectRoomMethod -> if (s.dialog == Dialog.CREATE && intent.method in s.roomForm.available && !s.busy)
        s.copy(roomForm = s.roomForm.copy(method = intent.method)) else s
    is IntentM.Show -> when (intent.dialog) {
        Dialog.EASYN2N -> if (s.roomAllowed && s.easyN2n != null) s.copy(dialog = intent.dialog) else s
        Dialog.DETAIL -> if (s.roomDetail != null) s.copy(dialog = intent.dialog) else s
        Dialog.CREATE -> s // Opening the form needs the current server choices.
        Dialog.JOIN -> if (s.roomAllowed) s.copy(dialog = Dialog.JOIN, roomForm = RoomForm(code = s.targetRoom?.roomCode.orEmpty()), easyN2n = null) else s.clearSensitiveDialogs()
        null -> s.copy(dialog = null, easyN2n = null, roomDetail = null, generatedInvite = null, pendingKick = null, targetRoom = null)
        else -> s.copy(dialog = intent.dialog)
    }
    is IntentM.EasyN2nTab -> s.copy(easyN2nTab = intent.index.coerceIn(0, 1))
    is IntentM.SetInviteTtl -> if (intent.days in setOf(1, 3, 7)) s.copy(inviteTtlDays = intent.days) else s
    is IntentM.SelectGameCategory -> s.copy(selectedGameCategory = intent.key)
    is IntentM.ToggleKickBan -> s.copy(pendingKick = s.pendingKick?.copy(ban = intent.ban))
    else -> s
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class MaserViewModel(
    private val context: Context,
    private val auth: AuthRepository,
    private val config: ConfigRepository,
    private val rooms: RoomRepository,
    private val eventStream: RoomEventStream,
    private val preferences: Preferences,
    private val updates: UpdateEngine,
    private val plugins: PluginManager,
) : MviViewModel<AppState, IntentM, EffectM>(AppState()) {
    private val cooldowns = mutableMapOf<Pair<String, AuthPage>, Long>()
    private var observedUser: String? = null
    private var choice: CompletableDeferred<Boolean>? = null
    private var downloadJob: Job? = null
    private var pendingVpnAction: PendingVpnAction? = null
    private var lastVpnPhase: VpnPhase = VpnPhase.IDLE
    private var startupConfigLatched: Boolean = false
    private var sessionLoaded: Boolean = false
    private var appearanceLoaded: Boolean = false

    init {
        viewModelScope.launch {
            try { config.sync() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
        viewModelScope.launch { auth.authExpired.collect { emit(EffectM.Message("登录已失效，请重新登录。")) } }
        viewModelScope.launch {
            auth.sessions.collect { session ->
                sessionLoaded = true
                val changed = observedUser != session?.user?.id
                observedUser = session?.user?.id
                reduce { s ->
                    val ready = sessionLoaded && appearanceLoaded
                    if (changed) s.copy(
                        initialized = ready,
                        user = session?.user,
                        rooms = emptyList(),
                        dialog = null,
                        easyN2n = null,
                        roomDetail = null,
                        generatedInvite = null,
                        pendingKick = null,
                        targetRoom = null,
                        tab = Tab.ROOMS,
                        auth = AuthForm(),
                    ) else s.copy(initialized = ready, user = session?.user)
                }
                if (changed && session == null) {
                    pendingVpnAction = null
                    choice?.complete(false); downloadJob?.cancel()
                    VpnStateController.disconnect()
                }
                if (changed && session != null) {
                    viewModelScope.launch {
                        try { auth.me(); rooms.list() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                        state.value.pendingInviteToken?.let { tok ->
                            reduce { it.copy(pendingInviteToken = null) }
                            beginVpnAction(PendingVpnAction.JoinByInvite(tok))
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            state.map { it.user?.id }.distinctUntilChanged().flatMapLatest { id ->
                id?.let(rooms::rooms) ?: flowOf(emptyList())
            }.collect { list ->
                reduce { s ->
                    val updated = s.copy(rooms = list)
                    val easyCode = s.easyN2n?.roomCode
                    val detailCode = s.roomDetail?.room?.roomCode
                    val easyClosed = easyCode != null && list.none { it.roomCode == easyCode && !it.closed && (it.isMember || it.ownerId == s.user?.id) }
                    val detailClosed = detailCode != null && list.none { it.roomCode == detailCode && !it.closed && (it.isMember || it.ownerId == s.user?.id || s.user?.role == "admin") }
                    var result = updated
                    if (easyClosed) result = result.copy(easyN2n = null, dialog = result.dialog.takeUnless { it == Dialog.EASYN2N })
                    if (detailClosed) result = result.copy(roomDetail = null, generatedInvite = null, pendingKick = null,
                        dialog = result.dialog.takeUnless { it == Dialog.DETAIL || it == Dialog.CONFIRM_KICK })
                    result
                }
            }
        }
        viewModelScope.launch {
            config.config.collect { value ->
                val proxyList = value?.proxyApps.orEmpty()
                val pkgs = value?.proxyAppPackages.orEmpty()
                val games = sortGames(proxyList, ::installed, ::appLabel)
                val resolvedAuto = FestivalCalendar.resolveAutoSkin(value?.theme, FestivalCalendar.todayBeijingDate())
                val applyAtStartup = !startupConfigLatched && value != null
                if (applyAtStartup) startupConfigLatched = true
                reduce { s ->
                    val updated = s.copy(
                        config = value,
                        latestAutoSkin = resolvedAuto,
                        startupAutoSkin = if (applyAtStartup || value == null && !startupConfigLatched) resolvedAuto else s.startupAutoSkin,
                        proxyApps = matchedProxyApps(pkgs, ::installed),
                        games = games,
                        auth = if (value?.features?.enableRegistration != true && s.auth.page == AuthPage.REGISTER) AuthForm(email = s.auth.email) else s.auth,
                    )
                    if (updated.roomAllowed) updated else updated.clearSensitiveDialogs()
                }
                if (!state.value.roomAllowed) VpnStateController.disconnect()
            }
        }
        viewModelScope.launch {
            eventStream.events.collect { event ->
                when (event) {
                    is ServerEvent.Connected -> Unit
                    is ServerEvent.Reconnected -> reconcileAfterReconnect()
                    is ServerEvent.RoomUpdated -> {
                        runCatching { rooms.list() }
                        val detailCode = state.value.roomDetail?.room?.roomCode
                        if (detailCode != null && (event.roomCode.isEmpty() || event.roomCode == detailCode)) {
                            runCatching { rooms.detail(detailCode) }.getOrNull()?.let { d ->
                                reduce { it.copy(roomDetail = d) }
                            }
                        }
                    }
                    is ServerEvent.RoomClosed -> {
                        if (state.value.vpn.roomCode == event.roomCode) VpnStateController.disconnect()
                        runCatching { rooms.list() }
                        message(event.reason.ifBlank { "房间已结束。" })
                    }
                    is ServerEvent.MemberKicked -> {
                        if (state.value.vpn.roomCode == event.roomCode) VpnStateController.disconnect()
                        runCatching { rooms.list() }
                        message(event.reason.ifBlank { "你已被移出房间。" })
                    }
                    is ServerEvent.SessionRevoked -> {
                        VpnStateController.disconnect()
                        auth.clearLocalSession()
                        message(event.reason.ifBlank { "你的账号已在其他设备登录，当前会话已下线。" })
                    }
                }
            }
        }
        viewModelScope.launch {
            preferences.appearance.collect { v ->
                appearanceLoaded = true
                reduce { it.copy(appearance = v, initialized = sessionLoaded && appearanceLoaded) }
            }
        }
        viewModelScope.launch { updates.latest.collect { v -> reduce { it.copy(update = v) } } }
        viewModelScope.launch {
            VpnStateController.state.collect { v ->
                val becameConnected = lastVpnPhase != VpnPhase.CONNECTED && v.phase == VpnPhase.CONNECTED
                lastVpnPhase = v.phase
                reduce { it.copy(vpn = v) }
                if (becameConnected) {
                    message("已连接，可前往「游戏」启动联机")
                }
            }
        }
        viewModelScope.launch { while (isActive) { updateCooldown(); delay(250) } }
        viewModelScope.launch {
            androidx.work.WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("maser.update.once").collect { work ->
                reduce { it.copy(checking = work.any { info -> !info.state.isFinished }) }
            }
        }
    }

    private suspend fun reconcileAfterReconnect() {
        runCatching { rooms.list() }
        val vpnCode = state.value.vpn.roomCode
        if (vpnCode.isNotEmpty() && state.value.vpn.phase !in setOf(VpnPhase.IDLE, VpnPhase.FAILED)) {
            runCatching { rooms.status(vpnCode) }.getOrNull()?.let { st ->
                if (st.closed || !st.isMember) {
                    VpnStateController.disconnect()
                    message(when {
                        st.closed -> "房间已结束。"
                        st.banned -> "你已被房主移出并禁止再次加入。"
                        else -> "你已不在当前房间，已断开连接。"
                    })
                }
            }
        }
    }

    override suspend fun handle(intent: IntentM) {
        reduce { reduceApp(it, intent) }
        when (intent) {
            is IntentM.Edit, is IntentM.AuthTab -> updateCooldown()
            IntentM.Code -> perform { sendCode() }
            IntentM.SignIn -> perform { authenticate() }
            IntentM.RequestLogout -> {
                if (state.value.ownedOpenRoom != null) {
                    reduce { it.copy(dialog = Dialog.CONFIRM_OWNER_LOGOUT) }
                } else {
                    perform { doLogout() }
                }
            }
            IntentM.ConfirmLogout -> {
                reduce { it.copy(dialog = null) }
                perform { doLogout() }
            }
            IntentM.RetryConfig -> perform { config.sync(); message("服务配置已同步。") }
            IntentM.RefreshRooms -> performRefreshing()
            IntentM.RequestCreate -> {
                val s = state.value
                if (!s.roomAllowed) { message("当前无法创建房间，请检查服务状态。"); return }
                if (s.activeMemberRoom != null) {
                    reduce { it.copy(dialog = Dialog.CONFIRM_CREATE_SWITCH) }
                } else {
                    openCreateForm()
                }
            }
            IntentM.ConfirmCreateSwitch -> openCreateForm()
            is IntentM.Show -> if (intent.dialog == Dialog.CREATE) openCreateForm()
            IntentM.SubmitRoom -> submitRoomForm()
            is IntentM.ClickJoinRoom -> {
                val s = state.value
                val r = intent.room
                if (!s.roomAllowed) { message("当前无法加入房间。"); return }
                if (s.vpn.phase == VpnPhase.CONNECTED && s.vpn.roomCode == r.roomCode) {
                    message("你已连接当前房间。")
                    return
                }
                val owned = s.ownedOpenRoom
                if (owned != null && owned.roomCode != r.roomCode) {
                    message("你是当前房间房主，请先结束当前房间再加入其他房间")
                    return
                }
                if (r.hasPassword && !r.isMember && !s.isOwner(r)) {
                    reduce { it.copy(targetRoom = r, dialog = Dialog.JOIN, roomForm = RoomForm(code = r.roomCode)) }
                } else {
                    beginVpnAction(PendingVpnAction.JoinLobby(r, null))
                }
            }
            is IntentM.RequestLeave -> reduce { it.copy(targetRoom = intent.room, dialog = Dialog.CONFIRM_LEAVE) }
            IntentM.ConfirmLeave -> {
                val target = state.value.targetRoom ?: return
                reduce { it.copy(dialog = null, targetRoom = null) }
                perform {
                    if (state.value.vpn.roomCode == target.roomCode) VpnStateController.disconnect()
                    rooms.leave(target.roomCode)
                    message("已离开房间。")
                }
            }
            is IntentM.RequestClose -> reduce { it.copy(targetRoom = intent.room, dialog = Dialog.CONFIRM_CLOSE) }
            IntentM.ConfirmClose -> {
                val target = state.value.targetRoom ?: return
                reduce { it.copy(dialog = null, targetRoom = null) }
                perform {
                    if (state.value.vpn.roomCode == target.roomCode) VpnStateController.disconnect()
                    rooms.delete(target.roomCode)
                    message("房间已结束。")
                }
            }
            is IntentM.OpenEasyN2n -> perform { openEasyN2n(intent.room) }
            is IntentM.OpenDetail -> {
                val r = intent.room
                val s = state.value
                if (!s.isOwner(r) && !r.isMember && !s.isAdmin()) return
                perform {
                    val d = rooms.detail(r.roomCode)
                    reduce {
                        it.copy(
                            roomDetail = d,
                            detailForm = DetailForm(capacity = d.room.maxMembers.toString()),
                            generatedInvite = null,
                            dialog = Dialog.DETAIL,
                        )
                    }
                }
            }
            IntentM.GenerateInvite -> perform {
                val d = state.value.roomDetail ?: return@perform
                val inv = rooms.createInvite(d.room.roomCode, state.value.inviteTtlDays)
                reduce { it.copy(generatedInvite = inv) }
                message("邀请链接已生成。")
            }
            is IntentM.RequestKick -> reduce {
                it.copy(pendingKick = PendingKick(intent.roomCode, intent.member, ban = false), dialog = Dialog.CONFIRM_KICK)
            }
            IntentM.ConfirmKick -> {
                val pk = state.value.pendingKick ?: return
                reduce { it.copy(pendingKick = null, dialog = if (it.roomDetail != null) Dialog.DETAIL else null) }
                perform {
                    rooms.kick(pk.roomCode, pk.member.userId, pk.ban)
                    val refreshed = rooms.detail(pk.roomCode)
                    reduce { it.copy(roomDetail = refreshed) }
                    message(if (pk.ban) "已踢出并禁止再次加入。" else "已移出该成员。")
                }
            }
            is IntentM.Unban -> perform {
                rooms.unban(intent.roomCode, intent.userId)
                val refreshed = rooms.detail(intent.roomCode)
                reduce { it.copy(roomDetail = refreshed) }
                message("已解除拉黑。")
            }
            IntentM.SaveRoomPassword -> perform {
                val d = state.value.roomDetail ?: return@perform
                val pw = state.value.detailForm.password
                require(pw.isNotEmpty() && pw.toByteArray().size <= 256)
                rooms.updateSettings(d.room.roomCode, UpdateRoomSettings(password = pw))
                val refreshed = rooms.detail(d.room.roomCode)
                reduce { it.copy(roomDetail = refreshed, detailForm = it.detailForm.copy(password = ""), generatedInvite = null) }
                message("密码已更新，旧邀请链接已全部失效。")
            }
            IntentM.ClearRoomPassword -> perform {
                val d = state.value.roomDetail ?: return@perform
                rooms.updateSettings(d.room.roomCode, UpdateRoomSettings(clearPassword = true))
                val refreshed = rooms.detail(d.room.roomCode)
                reduce { it.copy(roomDetail = refreshed, detailForm = it.detailForm.copy(password = ""), generatedInvite = null) }
                message("已清空密码，旧邀请链接已全部失效。")
            }
            IntentM.SaveRoomCapacity -> perform {
                val d = state.value.roomDetail ?: return@perform
                val cap = state.value.detailForm.capacity.toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid capacity")
                require(cap >= d.room.memberCount && cap in RoomMethod.fromId(d.room.engineId).capacity)
                rooms.updateSettings(d.room.roomCode, UpdateRoomSettings(maxMembers = cap))
                val refreshed = rooms.detail(d.room.roomCode)
                reduce { it.copy(roomDetail = refreshed, detailForm = it.detailForm.copy(capacity = cap.toString())) }
                message("房间人数上限已更新为 $cap。")
            }
            is IntentM.ReceiveInvite -> {
                val token = intent.token.trim()
                if (token.length < 16) return
                if (state.value.user == null) {
                    reduce { it.copy(pendingInviteToken = token) }
                } else {
                    beginVpnAction(PendingVpnAction.JoinByInvite(token))
                }
            }
            IntentM.VpnGranted -> {
                val action = pendingVpnAction.also { pendingVpnAction = null } ?: return
                perform { executeRoomActionAndConnect(action) }
            }
            is IntentM.PluginChoice -> {
                val waiting = choice
                if (waiting != null) waiting.complete(intent.allow)
                else if (!intent.allow) downloadJob?.cancel()
            }
            IntentM.VpnDenied -> {
                pendingVpnAction = null
                message("未授予 VPN 权限，已取消操作。")
            }
            is IntentM.OpenGame -> {
                val game = intent.game
                if (!game.installed) {
                    message("你需要安装对应应用才能启动该应用")
                } else if (state.value.activeMemberRoom == null || state.value.vpn.phase != VpnPhase.CONNECTED) {
                    message("你需要先加入一个房间并连接VPN")
                } else {
                    emit(EffectM.LaunchApp(game.packageName))
                }
            }
            is IntentM.Copy -> {
                emit(EffectM.Clipboard(intent.value, intent.sensitive))
                message(if (intent.sensitive) "已复制到剪贴板，请勿公开分享密钥。" else "已复制。")
            }
            is IntentM.Theme -> perform { preferences.setTheme(intent.mode) }
            is IntentM.SelectSkin -> {
                val normalized = if (MaserSkin.fromId(intent.skinPref) != null) intent.skinPref else "auto"
                perform {
                    preferences.setSkinPref(normalized)
                    if (normalized == "auto") {
                        reduce { it.copy(startupAutoSkin = it.latestAutoSkin) }
                        message("已切回「自动（跟随节日）」")
                    } else {
                        val skin = MaserSkin.fromId(normalized) ?: MaserSkin.DEFAULT
                        message("已锁定：${skin.displayName}")
                    }
                }
            }
            IntentM.CheckUpdate -> { Workers.update(context); message("已安排检查更新。") }
            IntentM.InstallUpdate -> perform {
                val row = state.value.update ?: return@perform
                try { emit(EffectM.Install(row.id, updates.installIntent(row))) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    if (row.tier != Action.BSDIFF_APK.name) throw e
                    Workers.fallback(context, row.id); message("差分安装包校验失败，正在检查完整安装包。")
                }
            }
            is IntentM.InstallError -> {
                if (state.value.update?.takeIf { it.id == intent.id }?.tier == Action.BSDIFF_APK.name) {
                    Workers.fallback(context, intent.id); message("差分包未能安装，正在检查完整安装包。")
                } else message("安装未完成，请检查系统安装权限后重试。")
            }
            else -> Unit
        }
    }

    private suspend fun doLogout() {
        val owned = state.value.ownedOpenRoom
        val member = state.value.activeMemberRoom
        VpnStateController.disconnect()
        if (owned != null) runCatching { rooms.delete(owned.roomCode) }
        else if (member != null) runCatching { rooms.leave(member.roomCode) }
        auth.logout()
    }

    private suspend fun openCreateForm() = perform {
        val user = state.value.user?.id ?: return@perform
        val options = rooms.creationOptions()
        val current = state.value
        if (current.user?.id != user || !current.roomAllowed) return@perform
        val hasGame = matchedProxyApps(current.config?.proxyAppPackages.orEmpty(), ::installed).isNotEmpty()
        reduce { it.copy(dialog = Dialog.CREATE, roomForm = options.createForm(hasGame), easyN2n = null) }
    }

    private suspend fun submitRoomForm() {
        val s = state.value
        val form = s.roomForm
        val pass = form.password.takeIf(String::isNotEmpty)
        if (pass != null && pass.toByteArray().size > 256) { message("密码过长。"); return }
        when (s.dialog) {
            Dialog.CREATE -> {
                val name = form.name.trim()
                if (name.toByteArray().size !in 1..128) { message("请输入 1–128 字节的房间名称。"); return }
                val cap = form.capacity.takeUnless(String::isBlank)?.toIntOrNull()
                if (!form.canCreate) return
                reduce { it.copy(dialog = null, roomForm = RoomForm()) }
                beginVpnAction(PendingVpnAction.Create(name, cap, pass, form.method))
            }
            Dialog.JOIN -> {
                val code = form.code.trim().uppercase(Locale.ROOT)
                if (!Regex("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}").matches(code)) { message("请输入正确的 6 位房间码。"); return }
                val owned = s.ownedOpenRoom
                if (owned != null && owned.roomCode != code) {
                    message("你是当前房间房主，请先结束当前房间再加入其他房间")
                    return
                }
                reduce { it.copy(dialog = null, targetRoom = null, roomForm = RoomForm()) }
                beginVpnAction(PendingVpnAction.JoinByCode(code, pass))
            }
            else -> Unit
        }
    }

    private suspend fun beginVpnAction(action: PendingVpnAction) {
        val s = state.value
        if (!s.roomAllowed) { message("当前无法联机，请检查服务状态。"); return }
        val installedApps = matchedProxyApps(s.config?.proxyAppPackages.orEmpty(), ::installed)
        if (installedApps.isEmpty()) {
            // Still allow creating/joining so user can copy EasyN2N params.
            perform { executeRoomActionAndConnect(action) }
        } else {
            pendingVpnAction = action
            emit(EffectM.VpnPermission)
        }
    }

    private suspend fun executeRoomActionAndConnect(action: PendingVpnAction) {
        val s = state.value
        val user = s.user?.id ?: return
        val cfg = s.config ?: return
        if (!s.roomAllowed) return
        val target = when (action) {
            is PendingVpnAction.Create -> RoomEngine(action.method.id)
            is PendingVpnAction.JoinLobby -> RoomEngine(action.room.engineId, action.room.engineProtocol)
            is PendingVpnAction.JoinByCode -> plugins.preflight(code = action.code)
            is PendingVpnAction.JoinByInvite -> plugins.preflight(invite = action.token)
        }
        val installed = matchedProxyApps(cfg.proxyAppPackages, ::installed)
        if (installed.isEmpty() && target.engineId != "n2n") {
            message("请先安装支持的联机游戏，再进入该房间。")
            return
        }
        val asset = if (installed.isNotEmpty()) preparePlugin(target) ?: return else null
        if (state.value.user?.id != user || !state.value.roomAllowed) return
        val previousOwned = s.ownedOpenRoom
        val previousVpnCode = s.vpn.roomCode
        val previousVpnLive = s.vpn.phase !in setOf(VpnPhase.IDLE, VpnPhase.FAILED)

        // If creating while owning an open room, disband the old owned room first.
        if (action is PendingVpnAction.Create) {
            if (previousVpnLive) VpnStateController.disconnect()
            if (previousOwned != null) rooms.delete(previousOwned.roomCode)
        } else {
            val targetCode = when (action) {
                is PendingVpnAction.JoinLobby -> action.room.roomCode
                is PendingVpnAction.JoinByCode -> action.code
                is PendingVpnAction.JoinByInvite -> ""
            }
            if (previousOwned != null && targetCode.isNotEmpty() && previousOwned.roomCode != targetCode) {
                message("你是当前房间房主，请先结束当前房间再加入其他房间")
                return
            }
            if (previousVpnLive && (targetCode.isEmpty() || previousVpnCode != targetCode)) {
                VpnStateController.disconnect()
            }
        }

        val joinedRoom = when (action) {
            is PendingVpnAction.Create -> rooms.create(CreateRoom(action.name, action.capacity, action.password, engineId = action.method.id))
            is PendingVpnAction.JoinLobby -> rooms.join(JoinRoom(action.room.roomCode, action.password))
            is PendingVpnAction.JoinByCode -> rooms.join(JoinRoom(action.code, action.password))
            is PendingVpnAction.JoinByInvite -> rooms.joinInvite(action.token)
        }

        val now = state.value
        val policy = now.config ?: return
        val packages = matchedProxyApps(policy.proxyAppPackages, ::installed)
        if (packages.isEmpty()) {
            message("未安装代理游戏，本机暂未连接 VPN")
            return
        }
        // If already connected to this exact room, no restart needed.
        if (now.vpn.phase == VpnPhase.CONNECTED && now.vpn.roomCode == joinedRoom.roomCode) {
            message("已连接当前房间。")
            return
        }
        require(asset != null && asset.engineId == joinedRoom.engineId && asset.protocol == joinedRoom.engineProtocol)
        val idle = withTimeoutOrNull(10_000) {
            VpnStateController.state.first { it.phase == VpnPhase.IDLE || it.phase == VpnPhase.FAILED }
        }
        if (idle == null) { message("上一个连接尚未结束，请稍后重试。"); return }
        val payload = plugins.session(joinedRoom, preferences.deviceId(), policy.features.enableHeaderEncryption)
        if (state.value.user?.id != user || !state.value.roomAllowed) return
        VpnStateController.connect(context, VpnRequest(joinedRoom.name, joinedRoom.roomCode, asset, payload, packages))
    }

    private suspend fun preparePlugin(target: RoomEngine): EngineAsset? {
        val asset = plugins.resolve(target)
        val info = PluginDownload("${asset.engineId.uppercase()} v${asset.version}", asset.size)
        suspend fun prompt(retry: Boolean): Boolean {
            val gate = CompletableDeferred<Boolean>()
            choice = gate
            reduce { it.copy(pluginDownload = info.copy(retry = retry)) }
            return try { gate.await() } finally { choice = null }
        }
        downloadJob = currentCoroutineContext()[Job]
        try {
            do {
                try {
                    val ready = plugins.prepare(asset, { prompt(false) }) { n ->
                        reduce { it.copy(pluginDownload = info.copy(percent = n)) }
                    }
                    return asset.takeIf { ready }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { if (!prompt(true)) return null }
            } while (true)
        } finally {
            downloadJob = null
            reduce { it.copy(pluginDownload = null) }
        }
    }

    private suspend fun performRefreshing() {
        if (state.value.refreshing) return
        reduce { it.copy(refreshing = true) }
        try { rooms.list() }
        catch (e: CancellationException) { throw e }
        catch (e: ApiFailure) { message(apiMessage(e.code)) }
        catch (_: Exception) { message("刷新房间失败，请检查网络。") }
        finally { reduce { it.copy(refreshing = false) } }
    }

    private suspend fun openEasyN2n(room: Room) {
        val before = state.value
        if (!before.roomAllowed || room.closed || room.engineId != "n2n") return
        val userId = before.user?.id ?: return
        val connect = rooms.connect(room.roomCode)
        val now = state.value
        if (now.user?.id != userId || !now.roomAllowed) return
        val params = buildEasyN2nParams(room.name, room.roomCode, connect, now.config?.features?.enableHeaderEncryption == true)
        reduce { it.copy(dialog = Dialog.EASYN2N, easyN2n = params, easyN2nTab = 0) }
    }

    private suspend fun sendCode() {
        val s = state.value; val a = s.auth
        require(a.email.contains('@') && a.page != AuthPage.LOGIN)
        require(a.page != AuthPage.REGISTER || s.config?.features?.enableRegistration == true)
        val key = cooldownKey(a)
        if ((cooldowns[key] ?: 0L) > SystemClock.elapsedRealtime()) return
        auth.sendCode(a.email.trim(), a.page == AuthPage.RESET)
        cooldowns[key] = SystemClock.elapsedRealtime() + 60_000; updateCooldown()
        message("如果该邮箱可接收验证码，请同时检查收件箱和垃圾邮件。")
    }

    private fun cooldownKey(a: AuthForm) = a.email.trim().lowercase(Locale.ROOT) to a.page
    private fun updateCooldown() {
        val now = SystemClock.elapsedRealtime(); cooldowns.entries.removeAll { it.value <= now }
        reduce { s -> s.copy(cooldown = (((cooldowns[cooldownKey(s.auth)] ?: now) - now + 999) / 1000).toInt()) }
    }

    private suspend fun authenticate() {
        val s = state.value; val a = s.auth
        require(!s.blocked && a.email.contains('@') && a.password.isNotEmpty())
        val email = a.email.trim(); val passBytes = a.password.toByteArray().size
        when (a.page) {
            AuthPage.LOGIN -> auth.login(email, a.password)
            AuthPage.REGISTER -> {
                val f = requireNotNull(s.config).features
                require(f.enableRegistration && passBytes in 8..256 && a.code.length == 6 && a.nickname.trim().toByteArray().size in 1..80)
                val invite = if (f.requireInviteCode) a.invite.trim().also { require(it.isNotBlank()) } else null
                auth.register(Register(email, a.password, a.code, a.nickname.trim(), invite))
            }
            AuthPage.RESET -> {
                require(passBytes in 8..256 && a.code.length == 6)
                auth.resetPassword(ResetPassword(email, a.code, a.password))
                reduce { it.copy(auth = AuthForm(email = email)) }; message("密码已重置，请使用新密码登录。")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun installed(name: String) = runCatching { context.packageManager.getApplicationInfo(name, 0) }.isSuccess

    @Suppress("DEPRECATION")
    private fun appLabel(name: String) = runCatching {
        context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(name, 0)).toString()
    }.getOrNull()

    private suspend fun perform(block: suspend () -> Unit) {
        if (state.value.busy) return
        reduce { it.copy(busy = true) }
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: ApiFailure) {
            if (e.status == 426) runCatching { config.sync() }
            message(apiMessage(e.code))
        }
        catch (_: IllegalArgumentException) { message("请检查填写的信息或当前服务配置。") }
        catch (_: Exception) { message("操作未完成，请检查网络或系统权限后重试。") }
        finally { reduce { it.copy(busy = false) } }
    }

    private suspend fun message(text: String) = emit(EffectM.Message(text))
}

private fun apiMessage(code: String): String = when (code) {
    "INVALID_CODE" -> "验证码有误或已过期，请重新获取。"
    "INVALID_INVITE" -> "邀请码无效或已用完。"
    "INVITE_INVALID" -> "邀请链接无效、已过期或已因修改密码失效。"
    "EMAIL_EXISTS" -> "该邮箱已注册，请直接登录。"
    "RATE_LIMITED" -> "请求过于频繁，请稍后再试。"
    "MAIL_UNAVAILABLE" -> "暂时无法发送验证码，请稍后再试。"
    "ROOM_PASSWORD_INVALID" -> "房间密码不正确。"
    "ROOM_FULL" -> "房间已满。"
    "ROOM_BANNED" -> "你已被房主移出并禁止再次加入"
    "OWNER_MUST_CLOSE_ROOM" -> "你是当前房间房主，请先结束当前房间再加入其他房间"
    "INVALID_CAPACITY" -> "请检查房间人数上限。"
    "INVALID_ENGINE" -> "请选择 N2N 或 Tailcat。"
    "VPN_PLUGIN_QUARANTINED" -> "此插件连续加载失败，已暂停使用。请联系管理员回滚或发布新版本。"
    "CLIENT_UPGRADE_REQUIRED" -> "请先升级 Maser。"
    "VPN_UNAVAILABLE", "ENGINE_UNAVAILABLE" -> "联机插件或节点暂不可用，请联系管理员。"
    "ROOMS_DISABLED", "REGISTRATION_DISABLED" -> "服务端暂未开放该功能。"
    "NO_DEFAULT_NODE" -> "目前没有可用的联机节点。"
    "NOT_FOUND" -> "未找到房间或资源。"
    "UNAUTHORIZED", "TOKEN_REUSED" -> "身份验证失败，请检查账号信息或重新登录。"
    "FORBIDDEN" -> "没有权限执行此操作。"
    else -> "服务暂时无法完成请求，请稍后再试。"
}
