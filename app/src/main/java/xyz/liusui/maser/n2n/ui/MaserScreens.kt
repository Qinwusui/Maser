package xyz.liusui.maser.n2n.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import xyz.liusui.maser.n2n.vpn.VpnPhase
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.n2n.data.AppIconCache
import xyz.liusui.maser.n2n.data.ThemeMode
import xyz.liusui.maser.n2n.network.Download
import xyz.liusui.maser.n2n.network.Room
import xyz.liusui.maser.n2n.network.RoomDetail
import xyz.liusui.maser.n2n.network.wire
import xyz.liusui.maser.n2n.ui.components.*
import xyz.liusui.maser.n2n.ui.theme.LocalMaserPalette
import xyz.liusui.maser.n2n.ui.theme.LocalMaserSpec
import xyz.liusui.maser.n2n.ui.theme.MaserSkin
import xyz.liusui.maser.n2n.ui.theme.paletteFor

private typealias Send = (IntentM) -> Unit

internal val LocalAppIconCache = staticCompositionLocalOf<AppIconCache?> { null }
private val GrayscaleFilter by lazy { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

@Composable
internal fun MaserScreen(s: AppState, send: Send) {
    val dialog = s.dialog?.takeIf {
        when (it) {
            Dialog.CREATE, Dialog.JOIN -> s.roomAllowed
            Dialog.EASYN2N -> s.roomAllowed && s.easyN2n != null
            Dialog.DETAIL -> s.roomDetail != null
            Dialog.CONFIRM_KICK -> s.pendingKick != null
            else -> true
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (s.user == null) AuthScreen(s, send) else Shell(s, send)
    }

    if (s.blocked) {
        MaserAlertDialog("需要更新 Maser", {}, dismissible = false) {
            Label("当前版本已低于服务端支持的最低版本。请更新后继续使用。", color = LocalMaserPalette.current.muted)
            UpdateControls(s, send)
        }
    } else if (s.pluginDownload != null) {
        val d = s.pluginDownload
        val cancel = { send(IntentM.PluginChoice(false)) }
        MaserAlertDialog(if (d.retry) "插件下载或验证失败" else "联机插件 · ${d.name}", cancel) {
            val size = "%.1f MiB".format(d.size / 1048576.0)
            if (d.percent == null) {
                Label(if (d.retry) "请检查网络和插件版本，是否重试？" else "当前未使用 Wi-Fi，下载 $size 可能产生流量费用。", color = LocalMaserPalette.current.muted)
                MaserButton(if (d.retry) "重试" else "继续下载", { send(IntentM.PluginChoice(true)) }, fill = true)
            } else {
                Label(if (d.percent < 100) "正在下载 $size · ${d.percent}%" else "正在验证插件…", color = LocalMaserPalette.current.muted)
                LinearProgressIndicator(progress = { d.percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
            MaserButton("取消", cancel, style = BtnStyle.GHOST, fill = true)
        }
    } else when (dialog) {
        Dialog.CREATE, Dialog.JOIN -> RoomSheet(s, send)
        Dialog.EASYN2N -> EasyN2nSheet(requireNotNull(s.easyN2n), s.easyN2nTab, send)
        Dialog.DETAIL -> RoomDetailSheet(s, requireNotNull(s.roomDetail), send)
        Dialog.SKIN_LIBRARY -> SkinLibrarySheet(s, send)
        Dialog.NOTES -> MaserAlertDialog("更新说明", { send(IntentM.Show(null)) }) {
            Label(metadata(s)?.releaseNotes?.takeIf(String::isNotBlank) ?: "此版本未提供更新说明。", color = LocalMaserPalette.current.muted)
            MaserButton("关闭", { send(IntentM.Show(null)) }, style = BtnStyle.GHOST, fill = true)
        }
        Dialog.CONFIRM_LEAVE -> MaserAlertDialog("离开房间", { send(IntentM.Show(null)) }) {
            Label("离开「${s.targetRoom?.name.orEmpty()}」后将自动断开 VPN 并移出成员资格。", color = LocalMaserPalette.current.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaserButton("取消", { send(IntentM.Show(null)) }, Modifier.weight(1f), fill = true)
                MaserButton("确认离开", { send(IntentM.ConfirmLeave) }, Modifier.weight(1f), style = BtnStyle.PRIMARY, fill = true)
            }
        }
        Dialog.CONFIRM_CLOSE -> MaserAlertDialog("结束房间", { send(IntentM.Show(null)) }) {
            Label("结束「${s.targetRoom?.name.orEmpty()}」后，所有成员将被自动断开 VPN，邀请链接也会失效。", color = LocalMaserPalette.current.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaserButton("取消", { send(IntentM.Show(null)) }, Modifier.weight(1f), fill = true)
                MaserButton("确认结束", { send(IntentM.ConfirmClose) }, Modifier.weight(1f), style = BtnStyle.PRIMARY, fill = true)
            }
        }
        Dialog.CONFIRM_CREATE_SWITCH -> MaserAlertDialog("已在房间中", { send(IntentM.Show(null)) }) {
            val isOwner = s.ownedOpenRoom != null
            Label(
                if (isOwner) "你当前是「${s.ownedOpenRoom?.name.orEmpty()}」房主，创建新房间将先结束当前房间并断开 VPN，是否继续？"
                else "创建新房间将先离开「${s.activeMemberRoom?.name.orEmpty()}」并断开 VPN，是否继续？",
                color = LocalMaserPalette.current.muted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaserButton("取消", { send(IntentM.Show(null)) }, Modifier.weight(1f), fill = true)
                MaserButton(if (isOwner) "结束并创建" else "离开并创建", { send(IntentM.ConfirmCreateSwitch) }, Modifier.weight(1f), style = BtnStyle.PRIMARY, fill = true)
            }
        }
        Dialog.CONFIRM_OWNER_LOGOUT -> MaserAlertDialog("退出登录", { send(IntentM.Show(null)) }) {
            Label("你是当前房间「${s.ownedOpenRoom?.name.orEmpty()}」房主，退出登录将解散当前房间并断开所有成员 VPN，确认退出？", color = LocalMaserPalette.current.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaserButton("取消", { send(IntentM.Show(null)) }, Modifier.weight(1f), fill = true)
                MaserButton("解散并退出", { send(IntentM.ConfirmLogout) }, Modifier.weight(1f), style = BtnStyle.PRIMARY, fill = true)
            }
        }
        Dialog.CONFIRM_KICK -> {
            val pk = requireNotNull(s.pendingKick)
            val p = LocalMaserPalette.current
            MaserAlertDialog("踢出成员", { send(IntentM.Show(Dialog.DETAIL)) }) {
                Label("确定将「${pk.member.nickname}」移出房间？", color = p.muted)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(p.inset)
                        .border(1.dp, p.border, RoundedCornerShape(11.dp))
                        .clickable { send(IntentM.ToggleKickBan(!pk.ban)) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = pk.ban, onCheckedChange = { send(IntentM.ToggleKickBan(it)) })
                    Label("不允许该用户再次加入", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaserButton("取消", { send(IntentM.Show(Dialog.DETAIL)) }, Modifier.weight(1f), fill = true)
                    MaserButton("确认踢出", { send(IntentM.ConfirmKick) }, Modifier.weight(1f), style = BtnStyle.PRIMARY, fill = true)
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun AuthScreen(s: AppState, send: Send) {
    val a = s.auth
    val f = s.config?.features
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val skin = p.skin
    val brandLip = if (skin == MaserSkin.DEFAULT && !p.dark) 2.5.dp else 0.dp
    val authPages = buildList {
        add(AuthPage.LOGIN to "登录")
        if (f?.enableRegistration == true) add(AuthPage.REGISTER to "注册")
        add(AuthPage.RESET to "忘记密码")
    }
    val selectedTab = authPages.indexOfFirst { it.first == a.page }.coerceAtLeast(0)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 34.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        // Reserve right breathing room so swaying hanging ornament never overlaps brand title.
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp, top = 10.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.padding(bottom = brandLip)) {
                if (brandLip > 0.dp) {
                    Box(Modifier.size(52.dp).offset(y = brandLip).background(p.lipAccent, spec.brandMarkShape))
                }
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(spec.brandMarkShape)
                        .background(p.accent)
                        .then(
                            when (skin) {
                                MaserSkin.CHRISTMAS, MaserSkin.SPRING_FESTIVAL -> Modifier.border(1.5.dp, p.specialAccent, spec.brandMarkShape)
                                MaserSkin.DEFAULT -> if (!p.dark) Modifier.border(1.5.dp, p.lipAccent, spec.brandMarkShape) else Modifier
                                else -> Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FestivalIcons.brandMark(skin), contentDescription = null, tint = p.onAccent, modifier = Modifier.size(28.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "Maser",
                    color = p.text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = spec.displayFontFamily,
                    letterSpacing = (-0.5).sp,
                )
                Text(skin.tagline, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.inset)
                        .border(1.dp, p.border, RoundedCornerShape(999.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${skin.archName} · ${skin.badge}",
                        color = p.muted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (s.pendingInviteToken != null) {
            MaserCardSurface(
                backgroundColor = p.okSoft,
                borderColor = p.ok,
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Top) {
                    Icon(MaserIcons.Spark, contentDescription = null, tint = p.ok, modifier = Modifier.size(16.dp).padding(top = 1.dp))
                    Column {
                        Text("收到房间邀请", color = p.text, fontSize = 12.2.sp, fontWeight = FontWeight.ExtraBold)
                        Text("登录或注册后将自动加入邀请房间", color = p.muted, fontSize = 11.2.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }

        ConfigNotice(s, send)

        MaserCard {
            MaserSegmented(
                options = authPages.map { it.second },
                selectedIndex = selectedTab,
                onSelect = { send(IntentM.AuthTab(authPages[it].first)) },
            )
            MaserInput(
                value = a.email,
                onChange = { send(IntentM.Edit(Field.EMAIL, it)) },
                label = "邮箱",
                placeholder = "player@example.com",
                type = KeyboardType.Email,
            )
            MaserInput(
                value = a.password,
                onChange = { send(IntentM.Edit(Field.PASSWORD, it)) },
                label = if (a.page == AuthPage.RESET) "新密码" else "密码",
                placeholder = "请输入密码",
                secret = true,
            )
            if (a.page != AuthPage.LOGIN) {
                Label("密码长度需为 8 至 256 字节。", color = p.muted, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaserInput(
                        value = a.code,
                        onChange = { send(IntentM.Edit(Field.CODE, it)) },
                        label = "六位邮箱验证码",
                        placeholder = "000000",
                        type = KeyboardType.Number,
                        mono = true,
                        modifier = Modifier.weight(1f),
                    )
                    MaserButton(
                        text = if (s.cooldown > 0) "${s.cooldown}s" else "发送验证码",
                        onClick = { send(IntentM.Code) },
                        enabled = !s.busy && s.cooldown == 0,
                    )
                }
            }
            if (a.page == AuthPage.REGISTER) {
                MaserInput(a.nickname, { send(IntentM.Edit(Field.NICKNAME, it)) }, "昵称", placeholder = "你的游戏昵称")
                if (f?.requireInviteCode == true) {
                    MaserInput(a.invite, { send(IntentM.Edit(Field.INVITE, it)) }, "邀请码", placeholder = "请输入邀请码")
                }
            }
            MaserButton(
                text = when (a.page) { AuthPage.LOGIN -> "登录"; AuthPage.REGISTER -> "创建账号"; AuthPage.RESET -> "重置密码" },
                onClick = { send(IntentM.SignIn) },
                enabled = !s.busy && !s.blocked,
                style = BtnStyle.PRIMARY,
                fill = true,
            )
        }
    }
}

@Composable
private fun Shell(s: AppState, send: Send) {
    val spec = LocalMaserSpec.current
    if (spec.isFloatingNav) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            TabStack(s, send, Modifier.fillMaxSize())
            MaserBottomNav(
                activeTab = s.tab,
                onSelect = { send(IntentM.Navigate(it)) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TabStack(s, send, Modifier.weight(1f).fillMaxWidth())
            MaserBottomNav(activeTab = s.tab, onSelect = { send(IntentM.Navigate(it)) })
        }
    }
}

@Composable
private fun TabStack(s: AppState, send: Send, modifier: Modifier) {
    // zIndex + alpha keeps all 3 tabs alive and preserves scroll state without Nav3 transitions.
    Box(modifier) {
        TabLayer(active = s.tab == Tab.ROOMS) { RoomsTab(s, send) }
        TabLayer(active = s.tab == Tab.GAMES) { GamesTab(s, send) }
        TabLayer(active = s.tab == Tab.SETTINGS) { SettingsTab(s, send) }
    }
}

@Composable
private fun TabLayer(active: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(if (active) 1f else 0f)
            .graphicsLayer { alpha = if (active) 1f else 0f }
            .then(if (!active) Modifier.semantics { hideFromAccessibility() } else Modifier),
    ) {
        content()
        if (!active) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ScreenHeader(
    title: String,
    subtitle: String,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    // Reserve right padding so the top-right swaying hanging ornament never obscures action icons.
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 52.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = p.text,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = spec.displayFontFamily,
                lineHeight = 28.sp,
            )
            Text(subtitle, color = p.muted, fontSize = 11.4.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
private fun ConfigNotice(s: AppState, send: Send) {
    val p = LocalMaserPalette.current
    val config = s.config
    if (config == null) MaserCard("等待服务配置") {
        Label("首次联机前需要获取服务端配置。请确认设备已联网。", color = p.muted, style = MaterialTheme.typography.bodySmall)
        MaserButton(if (s.busy) "正在同步…" else "重试同步", { send(IntentM.RetryConfig) }, enabled = !s.busy, small = true)
    }
    if (config?.features?.maintenanceMode == true) MaserCardSurface(backgroundColor = p.warnSoft, borderColor = p.warn) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("服务维护中", color = p.text, fontSize = 12.2.sp, fontWeight = FontWeight.ExtraBold)
            Text("维护期间暂不能创建、加入房间或发起连接。", color = p.muted, fontSize = 11.2.sp)
        }
    }
    val announcement = config?.announcement
    if (announcement?.enabled == true) {
        val accent = when (announcement.level) { "critical" -> p.danger; "warning" -> p.warn; else -> p.ok }
        MaserCard(announcement.title.ifBlank { "服务公告" }, accent = accent) {
            Label(announcement.content, color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomsTab(s: AppState, send: Send) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val skin = p.skin

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "房间", subtitle = "${skin.displayName} · 大厅 ${s.rooms.size} 房") {
            MaserIconButton(MaserIcons.Add, "创建房间", { send(IntentM.RequestCreate) }, style = IconBtnStyle.ACCENT, enabled = s.roomAllowed && !s.busy)
            MaserIconButton(MaserIcons.KeyJoin, "输入房间码加入", { send(IntentM.Show(Dialog.JOIN)) }, enabled = s.roomAllowed && !s.busy)
            MaserIconButton(MaserIcons.Refresh, "刷新房间", { send(IntentM.RefreshRooms) }, enabled = !s.refreshing)
        }

        PullToRefreshBox(
            isRefreshing = s.refreshing,
            onRefresh = { send(IntentM.RefreshRooms) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = spec.listBottomPadding),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                item { ConfigNotice(s, send) }

                item {
                    val activeRoom = s.activeMemberRoom
                    if (activeRoom != null) {
                        val owner = s.isOwner(activeRoom)
                        val vpnOn = s.vpn.phase == VpnPhase.CONNECTED && s.vpn.roomCode == activeRoom.roomCode
                        val connecting = s.vpn.phase == VpnPhase.CONNECTING || s.vpn.phase == VpnPhase.STOPPING
                        val failed = s.vpn.phase == VpnPhase.FAILED && s.vpn.roomCode == activeRoom.roomCode
                        val statusLabel = when {
                            vpnOn -> "已连接"
                            failed -> "连接失败"
                            connecting -> s.vpn.phase.label
                            else -> "已加入"
                        }
                        val statusTone = when {
                            vpnOn -> BadgeTone.OK
                            failed -> BadgeTone.DANGER
                            connecting -> BadgeTone.WARN
                            else -> BadgeTone.ACCENT
                        }
                        val ip = if (s.vpn.roomCode == activeRoom.roomCode) s.vpn.ip else null
                        MaserHeroCard(
                            roomCode = activeRoom.roomCode,
                            roomName = activeRoom.name,
                            statusLabel = "${activeRoom.engineId.uppercase()} · $statusLabel",
                            statusTone = statusTone,
                            roleLabel = if (owner) "房主" else if (s.isAdmin()) "管理员" else "已加入",
                            roleTone = if (owner) BadgeTone.WARN else BadgeTone.ACCENT,
                            ipText = ip,
                            connecting = connecting,
                            failed = failed,
                            errorText = if (failed) s.vpn.error else null,
                            canCopyIp = !ip.isNullOrBlank(),
                            onCopyIp = { ip?.let { send(IntentM.Copy(it)) } },
                            onOpenEasyN2n = if (activeRoom.engineId == "n2n") ({ send(IntentM.OpenEasyN2n(activeRoom)) }) else null,
                            onOpenDetail = { send(IntentM.OpenDetail(activeRoom)) },
                            isOwner = owner,
                            onLeaveOrClose = {
                                if (owner) send(IntentM.RequestClose(activeRoom)) else send(IntentM.RequestLeave(activeRoom))
                            },
                        )
                    } else if (s.vpn.phase != VpnPhase.IDLE) {
                        MaserCardSurface(borderColor = if (s.vpn.phase == VpnPhase.CONNECTED) p.ok else p.warn) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    MaserBadge(s.vpn.phase.label, if (s.vpn.phase == VpnPhase.CONNECTED) BadgeTone.OK else BadgeTone.WARN, showDot = true)
                                    s.vpn.ip?.let { ip -> Label("我的内网IP：$ip", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
                                    s.vpn.error?.let { err -> Label(err, color = p.danger, style = MaterialTheme.typography.bodySmall) }
                                }
                                s.vpn.ip?.let { ip ->
                                    MaserIconButton(MaserIcons.Copy, "复制内网IP", { send(IntentM.Copy(ip)) }, style = IconBtnStyle.OK_SOFT, size = 32.dp, iconSize = 15.dp)
                                }
                            }
                        }
                    } else {
                        MaserCardSurface {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Box(Modifier.size(8.dp).background(p.faint, CircleShape))
                                Text("未连接 VPN · 点击下方房间加入", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("联机大厅", color = p.faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
                        Text(skin.badge, color = p.faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }

                if (s.rooms.isEmpty()) {
                    item {
                        MaserCard("大厅暂无房间") {
                            Label("点击右上角 + 创建你的第一个联机房间。", color = p.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                items(s.rooms, key = { it.roomCode }) { r ->
                    RoomLobbyCard(s, r, send)
                }
            }
        }
    }
}

@Composable
private fun RoomLobbyCard(s: AppState, r: Room, send: Send) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val owner = s.isOwner(r)
    val admin = s.isAdmin()
    val joined = owner || r.isMember
    val vpnHere = s.vpn.phase == VpnPhase.CONNECTED && s.vpn.roomCode == r.roomCode
    val canOpenDetail = joined || admin

    MaserCardSurface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canOpenDetail) Modifier.clickable { send(IntentM.OpenDetail(r)) } else Modifier),
        borderColor = if (vpnHere && p.skin == MaserSkin.DEFAULT) p.ok else p.border,
        showCornerFold = true,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        r.name,
                        color = p.text,
                        fontSize = 14.4.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = spec.displayFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (r.hasPassword) Icon(MaserIcons.Lock, contentDescription = "密码房", tint = p.warn, modifier = Modifier.size(13.dp))
                    if (vpnHere) MaserBadge("已连接", BadgeTone.OK, showDot = true)
                    else if (owner) MaserBadge("房主", BadgeTone.WARN)
                    else if (r.isMember) MaserBadge("已加入", BadgeTone.OK)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MaserIconButton(
                        icon = if (vpnHere) MaserIcons.Connected else MaserIcons.Join,
                        description = if (vpnHere) "已连接" else "加入房间",
                        onClick = { send(IntentM.ClickJoinRoom(r)) },
                        style = if (vpnHere) IconBtnStyle.OK_SOFT else IconBtnStyle.OK,
                        enabled = !s.busy && s.roomAllowed && !vpnHere,
                        size = 32.dp,
                        iconSize = 15.dp,
                    )
                    if (owner || admin) {
                        MaserIconButton(
                            icon = MaserIcons.Stop,
                            description = "结束房间",
                            onClick = { send(IntentM.RequestClose(r)) },
                            style = IconBtnStyle.DANGER_SOFT,
                            enabled = !s.busy,
                            size = 32.dp,
                            iconSize = 15.dp,
                        )
                    } else if (r.isMember) {
                        MaserIconButton(
                            icon = MaserIcons.Leave,
                            description = "离开房间",
                            onClick = { send(IntentM.RequestLeave(r)) },
                            style = IconBtnStyle.DANGER_SOFT,
                            enabled = !s.busy,
                            size = 32.dp,
                            iconSize = 15.dp,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("房码", color = p.muted, fontSize = 11.2.sp)
                MaserCodeChip(r.roomCode)
                MaserIconButton(
                    icon = MaserIcons.Copy,
                    description = "复制房间码",
                    onClick = { send(IntentM.Copy(r.roomCode)) },
                    style = IconBtnStyle.INLINE_OK,
                    size = 24.dp,
                    iconSize = 13.dp,
                )
                Text("· ${r.engineId.uppercase()} · ${r.memberCount}/${r.maxMembers}", color = p.muted, fontSize = 11.2.sp, fontFamily = FontFamily.Monospace)
                if (r.ownerNickname.isNotBlank() && !owner) {
                    Text("· ${r.ownerNickname}", color = p.muted, fontSize = 11.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (joined) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.engineId == "n2n") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("EasyN2N参数", color = p.text, fontSize = 11.2.sp, fontWeight = FontWeight.Bold)
                        MaserIconButton(
                            icon = MaserIcons.Copy,
                            description = "复制 EasyN2N 参数",
                            onClick = { send(IntentM.OpenEasyN2n(r)) },
                            style = IconBtnStyle.INLINE_OK,
                            size = 24.dp,
                            iconSize = 13.dp,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("详情", color = p.faint, fontSize = 11.2.sp)
                        Icon(MaserIcons.Chevron, contentDescription = null, tint = p.faint, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GamesTab(s: AppState, send: Send) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val installedCount = s.games.count { it.installed }
    val countsByCategory = remember(s.games) {
        s.games.groupingBy { it.category }.eachCount()
    }
    val presentCategories = remember(countsByCategory) {
        GameCategory.entries.filter { (countsByCategory[it] ?: 0) > 0 }
    }
    val activeFilter = remember(s.selectedGameCategory, presentCategories, installedCount) {
        when {
            s.selectedGameCategory == "all" -> "all"
            s.selectedGameCategory == "installed" && installedCount > 0 -> "installed"
            presentCategories.any { it.key == s.selectedGameCategory } -> s.selectedGameCategory
            else -> "all"
        }
    }

    val filterItems = remember(s.games.size, installedCount, presentCategories, countsByCategory) {
        buildList {
            add(Triple("all", "全部", s.games.size))
            if (installedCount > 0) add(Triple("installed", "已安装", installedCount))
            presentCategories.forEach { cat ->
                add(Triple(cat.key, cat.label, countsByCategory[cat] ?: 0))
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "游戏", subtitle = "已安装 $installedCount/${s.games.size} · ${presentCategories.size} 分类")

        if (s.games.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(filterItems, key = { it.first }) { (key, label, count) ->
                    val selected = key == activeFilter
                    Row(
                        Modifier
                            .height(31.dp)
                            .clip(spec.buttonShape)
                            .background(if (selected) p.accent else p.surface)
                            .border(1.dp, if (selected) p.accent else p.border, spec.buttonShape)
                            .clickable(role = Role.Tab) { send(IntentM.SelectGameCategory(key)) }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            label,
                            color = if (selected) p.onAccent else p.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            "$count",
                            color = if (selected) p.onAccent.copy(alpha = 0.82f) else p.faint,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = spec.listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (s.games.isEmpty()) {
                item { MaserCard("暂无游戏配置") { Label("服务端尚未下发可代理的游戏列表。", color = p.muted) } }
            } else when (activeFilter) {
                "installed" -> {
                    val installedGames = s.games.filter { it.installed }
                    item(key = "sec-installed") { GameSectionHeader("已安装", "${installedGames.size} 款") }
                    items(installedGames, key = { it.packageName }) { game -> GameRowCard(game, send) }
                }
                "all" -> {
                    val installedGames = s.games.filter { it.installed }
                    if (installedGames.isNotEmpty()) {
                        item(key = "sec-installed") { GameSectionHeader("已安装", "${installedGames.size} 款") }
                        items(installedGames, key = { "inst-${it.packageName}" }) { game -> GameRowCard(game, send) }
                    }
                    presentCategories.forEach { cat ->
                        val catUninstalled = s.games.filter { !it.installed && it.category == cat }
                        if (catUninstalled.isNotEmpty()) {
                            item(key = "sec-${cat.key}") { GameSectionHeader(cat.label, "${catUninstalled.size}") }
                            items(catUninstalled, key = { it.packageName }) { game -> GameRowCard(game, send) }
                        }
                    }
                }
                else -> {
                    val cat = GameCategory.fromKey(activeFilter)
                    val list = s.games.filter { it.category == cat }
                    item(key = "sec-${cat.key}") { GameSectionHeader(cat.label, "${list.size} 款") }
                    items(list, key = { it.packageName }) { game -> GameRowCard(game, send) }
                }
            }
        }
    }
}

@Composable
private fun GameSectionHeader(title: String, countText: String) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    Row(
        Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 6.dp, bottom = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = p.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = spec.displayFontFamily,
        )
        Text(
            countText,
            color = p.faint,
            fontSize = 10.8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun GameRowCard(game: GameEntry, send: Send) {
    val p = LocalMaserPalette.current
    MaserCardSurface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!game.installed) Modifier.clickable { send(IntentM.OpenGame(game)) } else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            GameAppIcon(game)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    game.label,
                    color = if (game.installed) p.text else p.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (game.installed) game.packageName else "未安装 · ${game.packageName}",
                    color = if (game.installed) p.muted else p.faint,
                    fontSize = 10.2.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (game.installed) {
                MaserButton("打开", { send(IntentM.OpenGame(game)) }, style = BtnStyle.OK, small = true)
            }
        }
    }
}

@Composable
private fun GameAppIcon(game: GameEntry) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val pm = LocalContext.current.packageManager
    val cache = LocalAppIconCache.current
    val localBitmap = remember(pm, game.packageName, game.installed) {
        if (game.installed) runCatching { pm.getApplicationIcon(game.packageName).toBitmap(128, 128).asImageBitmap() }.getOrNull()
        else null
    }
    val remoteBitmap = produceState<ImageBitmap?>(
        initialValue = if (localBitmap == null) cache?.peek(game.packageName) else null,
        key1 = game.packageName,
        key2 = game.iconUrl,
        key3 = localBitmap != null,
    ) {
        if (localBitmap == null && cache != null && value == null) {
            value = cache.load(game.packageName, game.iconUrl)
        }
    }.value

    val bitmap = localBitmap ?: remoteBitmap
    val shape = RoundedCornerShape(12.dp)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = if (game.installed) null else GrayscaleFilter,
            modifier = Modifier
                .size(46.dp)
                .clip(shape)
                .graphicsLayer { alpha = if (game.installed) 1f else 0.86f }
                .border(1.dp, if (game.installed) p.border else p.border.copy(alpha = 0.65f), shape),
        )
    } else {
        Box(
            Modifier
                .size(46.dp)
                .clip(shape)
                .background(p.inset)
                .border(1.dp, p.border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                game.category.badgeChar,
                color = p.faint,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = spec.displayFontFamily,
            )
        }
    }
}

@Composable
private fun SettingsTab(s: AppState, send: Send) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val isLocked = MaserSkin.fromId(s.appearance.skinPref) != null
    val skin = s.effectiveSkin
    val modes = listOf(ThemeMode.SYSTEM to "跟随系统", ThemeMode.DARK to "深色", ThemeMode.LIGHT to "浅色")
    val selectedMode = modes.indexOfFirst { it.first == s.appearance.mode }.coerceAtLeast(0)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "设置", subtitle = "账号、外观皮肤与版本更新")
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = spec.listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            item {
                MaserCard {
                    s.user?.let { u ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(p.accentSoft)
                                    .border(1.5.dp, p.accent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(u.nickname.take(1).uppercase().ifBlank { "M" }, color = p.accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Column {
                                Text(u.nickname, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                Text(u.email, color = p.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
            item {
                MaserCard("外观模式") {
                    MaserSegmented(
                        options = modes.map { it.second },
                        selectedIndex = selectedMode,
                        onSelect = { send(IntentM.Theme(modes[it].first)) },
                    )
                    // Compact clickable Theme Skin row opening the Skin Library Bottom Sheet.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.inset)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { send(IntentM.Show(Dialog.SKIN_LIBRARY)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.size(12.dp).background(p.accent, CircleShape).border(1.dp, Color(0x28000000), CircleShape))
                                Box(Modifier.size(12.dp).background(p.ok, CircleShape).border(1.dp, Color(0x28000000), CircleShape))
                                Box(Modifier.size(12.dp).background(p.warn, CircleShape).border(1.dp, Color(0x28000000), CircleShape))
                            }
                            Column {
                                Text("主题皮肤", color = p.text, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    (if (isLocked) "已锁定 · " else "自动 · ") + skin.displayName,
                                    color = p.muted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Icon(MaserIcons.Chevron, contentDescription = null, tint = p.faint, modifier = Modifier.size(15.dp))
                    }
                }
            }
            item {
                MaserCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("检查更新", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = spec.displayFontFamily)
                        MaserBadge("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", BadgeTone.OK)
                    }
                    Label("当前版本：${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", color = p.muted, style = MaterialTheme.typography.bodySmall)
                    UpdateControls(s, send)
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                MaserButton("退出登录", { send(IntentM.RequestLogout) }, enabled = !s.busy, style = BtnStyle.PRIMARY, fill = true)
            }
        }
    }
}

@Composable
private fun SkinLibrarySheet(s: AppState, send: Send) {
    val p = LocalMaserPalette.current
    val autoSelected = MaserSkin.fromId(s.appearance.skinPref) == null
    MaserBottomSheet(
        title = "主题皮肤库",
        subtitle = "8 套动态背景、摇晃挂件与专属桌面图标（退回桌面生效）",
        onDismiss = { send(IntentM.Show(null)) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(if (autoSelected) p.okSoft else p.surface)
                .border(1.5.dp, if (autoSelected) p.ok else p.borderStrong, RoundedCornerShape(15.dp))
                .clickable(role = Role.Button) { send(IntentM.SelectSkin("auto")) }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(p.ok),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MaserIcons.Spark, contentDescription = null, tint = p.onOk, modifier = Modifier.size(16.dp))
                }
                Column {
                    Text("自动（跟随节日）", color = p.text, fontSize = 13.2.sp, fontWeight = FontWeight.ExtraBold)
                    Text("命中：${s.latestAutoSkin.displayName}", color = p.muted, fontSize = 10.8.sp)
                }
            }
            if (autoSelected) MaserBadge("使用中", BadgeTone.OK) else MaserBadge("启用")
        }

        val rows = MaserSkin.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    pair.forEach { skin ->
                        val pal = paletteFor(skin, p.dark)
                        val selected = s.appearance.skinPref == skin.id
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.surface)
                                .border(1.5.dp, if (selected) p.accent else p.border, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) { send(IntentM.SelectSkin(skin.id)) },
                        ) {
                            Row(Modifier.fillMaxWidth().height(7.dp)) {
                                Box(Modifier.weight(2f).fillMaxHeight().background(pal.accent))
                                Box(Modifier.weight(1.2f).fillMaxHeight().background(pal.ok))
                                Box(Modifier.weight(0.8f).fillMaxHeight().background(pal.warn))
                            }
                            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(pal.accent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(FestivalIcons.brandMark(skin), contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                                    }
                                    if (selected) MaserBadge("锁定", BadgeTone.ACCENT)
                                }
                                Text(skin.displayName, color = p.text, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text(skin.windowText, color = p.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RoomMethodPicker(form: RoomForm, send: Send) {
    val p = LocalMaserPalette.current
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("联机方式", color = p.text, style = MaterialTheme.typography.labelLarge)
        for (option in RoomMethod.entries) {
            val selected = form.method == option && option in form.available
            val available = option in form.available
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape)
                    .background(if (selected) p.accentSoft else p.inset)
                    .border(if (selected) 1.5.dp else 1.dp, if (selected) p.accent else p.border, shape)
                    .selectable(selected, enabled = available, role = Role.RadioButton) {
                        send(IntentM.SelectRoomMethod(option))
                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected, onClick = null, enabled = available,
                    colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.muted))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val range = option.capacity
                    Text("${option.title}  ·  ${range.first}–${range.last} 人" + if (available) "" else "  ·  暂不可用",
                        fontWeight = FontWeight.Bold, color = if (available) p.text else p.muted, fontSize = 14.sp)
                    Text(when (option) {
                        RoomMethod.N2N -> "有朋友用电脑版 EasyN2N，或者想开超过 40 人的房间，选这个。"
                        RoomMethod.TAILCAT -> "大家都用 Maser 才能一起玩。不到 10 人时先试着直接连接，连不上或达到 10 人就由服务器转发。"
                    }, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        when {
            form.available.isEmpty() -> Text("两种联机方式暂时都不可用，请稍后重试。", color = p.danger, fontSize = 13.sp)
            !form.hasGame && form.method == RoomMethod.TAILCAT -> Text("使用 Tailcat 前，请先安装「游戏」里的任意一款游戏。", color = p.warn, fontSize = 13.sp)
            !form.hasGame -> Text("本机未安装支持的游戏。建房后可复制参数，在电脑上用 EasyN2N 加入。", color = p.muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RoomSheet(s: AppState, send: Send) {
    val creating = s.dialog == Dialog.CREATE
    MaserBottomSheet(
        title = if (creating) "创建房间" else "通过房间码加入",
        subtitle = if (creating) "建房后不能更换联机方式，想换需要重新建房。" else "输入 6 位房间码并自动连接",
        onDismiss = { send(IntentM.Show(null)) },
    ) {
        if (creating) {
            MaserInput(s.roomForm.name, { send(IntentM.Edit(Field.ROOM_NAME, it)) }, "房间名称", placeholder = "例如：周末开黑")
            RoomMethodPicker(s.roomForm, send)
            val range = s.roomForm.method.capacity
            MaserInput(s.roomForm.capacity, { send(IntentM.Edit(Field.ROOM_CAPACITY, it)) }, "人数上限（${range.first}–${range.last}，默认 16）", placeholder = "16", type = KeyboardType.Number, mono = true)
            if (!s.roomForm.validCapacity) {
                Text("${s.roomForm.method.title} 的人数上限请填 ${range.first}–${range.last}，也可以留空。", color = LocalMaserPalette.current.danger, fontSize = 13.sp)
            }
        } else {
            MaserInput(s.roomForm.code, { send(IntentM.Edit(Field.ROOM_CODE, it)) }, "六位房间码", placeholder = "ROOM88", mono = true)
        }
        MaserInput(s.roomForm.password, { send(IntentM.Edit(Field.ROOM_PASSWORD, it)) }, "房间密码（选填）", placeholder = "留空则为公开房", secret = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MaserButton("取消", { send(IntentM.Show(null)) }, Modifier.weight(1f), fill = true)
            MaserButton(if (!creating) "加入并连接" else if (s.roomForm.hasGame) "创建并连接" else "创建房间", { send(IntentM.SubmitRoom) }, Modifier.weight(1f), enabled = !s.busy && (!creating || s.roomForm.canCreate), style = BtnStyle.PRIMARY, fill = true)
        }
    }
}

@Composable
private fun EasyN2nSheet(params: EasyN2nParams, activeTab: Int, send: Send) {
    val p = LocalMaserPalette.current
    MaserBottomSheet(
        title = "EasyN2N 联机参数",
        subtitle = "${params.roomName} · ${params.roomCode}",
        onDismiss = { send(IntentM.Show(null)) },
    ) {
        MaserSegmented(
            options = listOf("各项信息", "和 Easy N2N(小黄鸭) 玩"),
            selectedIndex = activeTab,
            onSelect = { send(IntentM.EasyN2nTab(it)) },
        )
        if (activeTab == 0) {
            CopyFieldRow("服务器地址", params.supernodeAddr, sensitive = false) { send(IntentM.Copy(params.supernodeAddr, sensitive = false)) }
            CopyFieldRow("小组名称 (-c)", params.community, sensitive = true) { send(IntentM.Copy(params.community, sensitive = true)) }
            CopyFieldRow("加密密钥 (-k)", params.encryptionKey, sensitive = true) { send(IntentM.Copy(params.encryptionKey, sensitive = true)) }
            CopyFieldRow("自定义参数", params.customArgs, sensitive = true) { send(IntentM.Copy(params.customArgs, sensitive = true)) }
            CopyFieldRow("完整 edge 命令", params.edgeCommand, sensitive = true) { send(IntentM.Copy(params.edgeCommand, sensitive = true)) }
        } else {
            MaserCardSurface(backgroundColor = p.surface, borderColor = p.warn) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Label("复制下方链接到 PC 端 EasyN2N 点击导入，即可自动填完服务器、小组名、密钥与加密参数。", color = p.muted, style = MaterialTheme.typography.bodySmall)
                    val link = params.shareLink
                    if (link != null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(p.inset)
                                .border(1.dp, p.border, RoundedCornerShape(11.dp))
                                .padding(10.dp),
                        ) {
                            Text(link, color = p.text, fontSize = 10.8.sp, fontFamily = FontFamily.Monospace)
                        }
                        MaserButton("复制", { send(IntentM.Copy(link, sensitive = true)) }, style = BtnStyle.PRIMARY, fill = true)
                    } else {
                        Label("当前节点或小组名包含 @ 符号，请切换到「各项信息」手动复制。", color = p.danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyFieldRow(title: String, value: String, sensitive: Boolean, onCopy: () -> Unit) {
    val p = LocalMaserPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(p.inset)
            .border(1.dp, p.border, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = p.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                if (sensitive) {
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(p.warnSoft).padding(horizontal = 5.dp, vertical = 1.dp)) {
                        Text("敏感", color = p.warn, fontSize = 9.2.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(value, color = p.text, fontSize = 11.2.sp, fontFamily = FontFamily.Monospace)
        }
        MaserIconButton(MaserIcons.Copy, "复制$title", onCopy, style = IconBtnStyle.OK_SOFT, size = 32.dp, iconSize = 15.dp)
    }
}

@Composable
private fun RoomDetailSheet(s: AppState, detail: RoomDetail, send: Send) {
    val p = LocalMaserPalette.current
    val r = detail.room
    val isOwner = s.isOwner(r)
    val isAdmin = s.isAdmin()
    val canModerate = isOwner || isAdmin

    MaserBottomSheet(
        title = r.name,
        subtitle = "${r.engineId.uppercase()} · 房间码：${r.roomCode} · ${r.memberCount}/${r.maxMembers} 人",
        onDismiss = { send(IntentM.Show(null)) },
    ) {
        if (isOwner || r.isMember) {
            MaserCard("邀请链接（免密加入，改密后自动失效）", accent = p.ok) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 7).forEach { days ->
                        MaserButton(
                            "${days} 天",
                            { send(IntentM.SetInviteTtl(days)) },
                            style = if (s.inviteTtlDays == days) BtnStyle.PRIMARY else BtnStyle.GHOST,
                            small = true,
                        )
                    }
                }
                MaserButton("生成邀请链接", { send(IntentM.GenerateInvite) }, style = BtnStyle.OK, enabled = !s.busy, fill = true)
                s.generatedInvite?.let { inv ->
                    CopyFieldRow("已生成链接", inv.url, sensitive = true) { send(IntentM.Copy(inv.url, sensitive = true)) }
                }
            }
        }

        MaserCard("在线成员（${detail.members.size}）") {
            detail.members.forEachIndexed { idx, m ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(26.dp).background(p.accentSoft, CircleShape), contentAlignment = Alignment.Center) {
                            Text(m.nickname.take(1).uppercase().ifBlank { "M" }, color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text(m.nickname, color = p.text, fontSize = 12.8.sp, fontWeight = FontWeight.Bold)
                        if (m.isOwner) MaserBadge("房主", BadgeTone.WARN)
                    }
                    if (canModerate && !m.isOwner) {
                        MaserIconButton(
                            icon = MaserIcons.Kick,
                            description = "踢出${m.nickname}",
                            onClick = { send(IntentM.RequestKick(r.roomCode, m)) },
                            style = IconBtnStyle.DANGER_SOFT,
                            size = 32.dp,
                            iconSize = 15.dp,
                        )
                    }
                }
                if (idx != detail.members.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                }
            }
        }

        if (canModerate && detail.bans.isNotEmpty()) {
            MaserCard("已拉黑用户（${detail.bans.size}）", accent = p.danger) {
                detail.bans.forEach { b ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Label(b.nickname, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        MaserButton("解除拉黑", { send(IntentM.Unban(r.roomCode, b.userId)) }, style = BtnStyle.GHOST, enabled = !s.busy, small = true)
                    }
                }
            }
        }

        if (isOwner) {
            MaserCard("房主设置", accent = p.warn) {
                MaserInput(s.detailForm.password, { send(IntentM.Edit(Field.DETAIL_PASSWORD, it)) }, "新房间密码（修改后旧邀请失效）", secret = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaserButton("修改密码", { send(IntentM.SaveRoomPassword) }, enabled = !s.busy && s.detailForm.password.isNotEmpty(), style = BtnStyle.PRIMARY, small = true)
                    if (r.hasPassword) MaserButton("清空密码", { send(IntentM.ClearRoomPassword) }, enabled = !s.busy, style = BtnStyle.GHOST, small = true)
                }
                val range = RoomMethod.fromId(r.engineId).capacity
                MaserInput(s.detailForm.capacity, { send(IntentM.Edit(Field.DETAIL_CAPACITY, it)) }, "人数上限（${maxOf(range.first, r.memberCount)}–${range.last}）", type = KeyboardType.Number, mono = true)
                MaserButton("更新人数上限", { send(IntentM.SaveRoomCapacity) }, enabled = !s.busy, style = BtnStyle.OK, small = true)
            }
        }
    }
}

private fun metadata(s: AppState) =
    s.update?.metadata?.takeIf(String::isNotEmpty)?.let { runCatching { wire.decodeFromString<Download>(it) }.getOrNull() }

@Composable
private fun UpdateControls(s: AppState, send: Send) {
    val row = s.update
    if (row?.status == "DOWNLOADING") {
        LinearProgressIndicator(
            progress = { row.progress / 100f },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
            drawStopIndicator = {},
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MaserButton("检查更新", { send(IntentM.CheckUpdate) }, enabled = !s.checking, style = BtnStyle.OK, small = true)
        if (row?.status == "READY") MaserButton("安装更新", { send(IntentM.InstallUpdate) }, enabled = !s.busy, style = BtnStyle.PRIMARY, small = true)
    }
    if (row?.status == "READY" && metadata(s)?.fullFallbackUrl != null) {
        MaserButton("改用完整安装包", { send(IntentM.InstallError(row.id)) }, style = BtnStyle.GHOST, small = true)
    }
}
