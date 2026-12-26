package xyz.liusui.maser.n2n.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import xyz.liusui.maser.n2n.ui.Tab
import xyz.liusui.maser.n2n.ui.theme.CodeChipStyle
import xyz.liusui.maser.n2n.ui.theme.LocalMaserPalette
import xyz.liusui.maser.n2n.ui.theme.LocalMaserSpec
import xyz.liusui.maser.n2n.ui.theme.MaserSkin

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalMaserPalette.current.text,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) = Text(text = text, modifier = modifier, color = color, style = style, maxLines = maxLines, overflow = overflow)

@Composable
fun FiveCordBar(modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val p = LocalMaserPalette.current
    val colors = if (p.fiveCordColors.size == 5) p.fiveCordColors else listOf(p.accent, p.warn, p.danger, p.ok, p.border)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val seg = size.width / colors.size
        colors.forEachIndexed { idx, c ->
            drawRect(c, topLeft = Offset(idx * seg, 0f), size = Size(seg + 1f, size.height))
        }
    }
}

@Composable
fun HeroTopStrip(
    connecting: Boolean = false,
    failed: Boolean = false,
    height: Dp = LocalMaserSpec.current.heroStripHeight,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    when {
        connecting -> Box(Modifier.fillMaxWidth().height(height).background(p.warn))
        failed -> Box(Modifier.fillMaxWidth().height(height).background(p.danger))
        spec.useFiveCordTop -> FiveCordBar(height = height)
        p.heroStripColors.size >= 2 && p.heroStripColors[0] != p.heroStripColors[1] ->
            Box(Modifier.fillMaxWidth().height(height).background(Brush.horizontalGradient(p.heroStripColors)))
        else -> Box(Modifier.fillMaxWidth().height(height).background(p.heroStripColors.firstOrNull() ?: p.accent))
    }
}

@Composable
fun MaserCardSurface(
    modifier: Modifier = Modifier,
    shape: Shape = LocalMaserSpec.current.cardShape,
    backgroundColor: Color = LocalMaserPalette.current.surface,
    borderColor: Color = LocalMaserPalette.current.border,
    borderWidth: Dp = LocalMaserSpec.current.cardBorderWidth,
    lipHeight: Dp = LocalMaserSpec.current.cardLipHeight,
    lipColor: Color = LocalMaserPalette.current.lip,
    showCornerFold: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val inner: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(backgroundColor)
                .border(borderWidth, borderColor, shape)
                .then(
                    if (showCornerFold && spec.dragonBoatCornerFold) {
                        Modifier.drawWithContent {
                            drawContent()
                            val sz = 10.dp.toPx()
                            val fold = Path().apply {
                                moveTo(size.width - sz, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width, sz)
                                close()
                            }
                            drawPath(fold, p.accent.copy(alpha = 0.65f))
                        }
                    } else Modifier,
                ),
            content = content,
        )
    }

    if (lipHeight > 0.dp) {
        Box(modifier.padding(bottom = lipHeight)) {
            Box(
                Modifier
                    .matchParentSize()
                    .offset(y = lipHeight)
                    .background(lipColor, shape),
            )
            inner()
        }
    } else {
        Box(modifier) { inner() }
    }
}

@Composable
fun MaserCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    MaserCardSurface(
        modifier = modifier.fillMaxWidth(),
        borderColor = accent ?: p.border,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (title != null) {
                Label(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = spec.displayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    ),
                )
            }
            content()
        }
    }
}

@Composable
fun MaserHeroCard(
    roomCode: String,
    roomName: String,
    statusLabel: String,
    statusTone: BadgeTone,
    roleLabel: String,
    roleTone: BadgeTone,
    ipText: String?,
    connecting: Boolean,
    failed: Boolean,
    errorText: String?,
    canCopyIp: Boolean,
    onCopyIp: () -> Unit,
    onOpenEasyN2n: (() -> Unit)?,
    onOpenDetail: () -> Unit,
    isOwner: Boolean,
    onLeaveOrClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val skin = p.skin
    MaserCardSurface(
        modifier = modifier.fillMaxWidth(),
        shape = spec.heroShape,
        backgroundColor = p.heroBg,
        borderColor = p.borderStrong,
        borderWidth = if (skin == MaserSkin.DEFAULT && !p.dark) 1.5.dp else 1.dp,
        lipHeight = spec.cardLipHeight,
    ) {
        Column(Modifier.fillMaxWidth()) {
            HeroTopStrip(connecting = connecting, failed = failed)
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                // Kicker row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${skin.stripe} · $roomCode",
                        color = p.heroMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.9.sp,
                    )
                    Text(
                        if (connecting || failed) statusLabel else skin.subTag,
                        color = p.heroMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.6.sp,
                    )
                }

                // Status + Room Name + Role
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        MaserBadge(statusLabel, statusTone, showDot = true)
                        Text(
                            roomName,
                            color = p.heroText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = spec.displayFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    MaserBadge(roleLabel, roleTone)
                }

                // IP Readout (Qingming open ink underline vs rounded recessed tray)
                if (spec.qingmingUnderlineIp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                val sw = 1.5.dp.toPx()
                                drawLine(
                                    color = p.heroIpBorder,
                                    start = Offset(0f, size.height - sw / 2f),
                                    end = Offset(size.width, size.height - sw / 2f),
                                    strokeWidth = sw,
                                )
                            }
                            .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("我的内网IP", color = p.heroMuted, fontSize = 10.2.sp, fontWeight = FontWeight.Bold)
                            Text(
                                ipText ?: if (failed) "未获取" else "正在分配…",
                                color = p.heroIpText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.3.sp,
                            )
                        }
                        if (canCopyIp) {
                            MaserIconButton(
                                icon = MaserIcons.Copy,
                                description = "复制内网IP",
                                onClick = onCopyIp,
                                style = IconBtnStyle.OK_SOFT,
                                size = 32.dp,
                                iconSize = 15.dp,
                            )
                        }
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(p.heroIpBg)
                            .border(1.dp, p.heroIpBorder, RoundedCornerShape(11.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("我的内网IP", color = p.heroMuted, fontSize = 10.2.sp, fontWeight = FontWeight.Bold)
                            Text(
                                ipText ?: if (failed) "未获取" else "正在分配…",
                                color = p.heroIpText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.3.sp,
                            )
                        }
                        if (canCopyIp) {
                            MaserIconButton(
                                icon = MaserIcons.Copy,
                                description = "复制内网IP",
                                onClick = onCopyIp,
                                style = IconBtnStyle.OK_SOFT,
                                size = 32.dp,
                                iconSize = 15.dp,
                            )
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(errorText, color = p.danger, fontSize = 11.2.sp, fontWeight = FontWeight.Medium)
                }

                // 3-action Hero footer
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (onOpenEasyN2n != null) MaserButton("EasyN2N参数", onOpenEasyN2n, Modifier.weight(1f), style = BtnStyle.GHOST, small = true, fill = true)
                    MaserButton("房间管理", onOpenDetail, Modifier.weight(1f), style = BtnStyle.GHOST, small = true, fill = true)
                    MaserButton(if (isOwner) "结束" else "离开", onLeaveOrClose, style = BtnStyle.DANGER, small = true)
                }
            }
        }
    }
}

enum class BtnStyle { DEFAULT, PRIMARY, OK, DANGER, GHOST }

@Composable
fun MaserButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.DEFAULT,
    enabled: Boolean = true,
    small: Boolean = false,
    fill: Boolean = false,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lip = if (enabled && style != BtnStyle.DANGER) spec.buttonLipHeight else 0.dp
    val bg = when (style) {
        BtnStyle.PRIMARY -> p.accent
        BtnStyle.OK -> p.ok
        BtnStyle.DANGER -> p.dangerSoft
        BtnStyle.GHOST -> p.inset
        BtnStyle.DEFAULT -> p.elevated
    }
    val fg = when (style) {
        BtnStyle.PRIMARY -> p.onAccent
        BtnStyle.OK -> p.onOk
        BtnStyle.DANGER -> p.danger
        else -> p.text
    }
    val borderCol = when (style) {
        BtnStyle.PRIMARY -> if (lip > 0.dp) p.lipAccent else Color.Transparent
        BtnStyle.OK -> if (lip > 0.dp) p.lipOk else Color.Transparent
        BtnStyle.DANGER -> p.danger
        BtnStyle.GHOST -> p.border
        BtnStyle.DEFAULT -> if (spec.skin == MaserSkin.QINGMING) p.borderStrong else p.border
    }
    val lipCol = when (style) {
        BtnStyle.PRIMARY -> p.lipAccent
        BtnStyle.OK -> p.lipOk
        else -> p.lip
    }
    val borderW = when {
        style == BtnStyle.PRIMARY || style == BtnStyle.OK -> if (lip > 0.dp) 1.5.dp else 0.dp
        spec.skin == MaserSkin.DEFAULT && !p.dark -> 1.5.dp
        else -> 1.dp
    }
    val h = if (small) 31.dp else 39.dp
    val padH = if (small) 10.dp else 13.dp
    val pressOffset = if (lip > 0.dp && pressed && enabled) 2.dp else 0.dp

    val baseMod = if (fill) modifier.fillMaxWidth() else modifier
    Box(
        modifier = baseMod
            .padding(bottom = lip)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
    ) {
        if (lip > 0.dp) {
            Box(
                Modifier
                    .matchParentSize()
                    .offset(y = lip)
                    .background(lipCol, spec.buttonShape),
            )
        }
        Row(
            modifier = Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .height(h)
                .offset(y = pressOffset)
                .clip(spec.buttonShape)
                .background(bg)
                .then(if (borderW > 0.dp) Modifier.border(borderW, borderCol, spec.buttonShape) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = padH),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                color = fg,
                fontSize = if (small) 11.4.sp else 12.6.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

enum class IconBtnStyle { DEFAULT, ACCENT, OK, OK_SOFT, DANGER_SOFT, INLINE_OK }

@Composable
fun MaserIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: IconBtnStyle = IconBtnStyle.DEFAULT,
    enabled: Boolean = true,
    size: Dp = 34.dp,
    iconSize: Dp = 16.dp,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val isTiny = style == IconBtnStyle.INLINE_OK
    val shape = if (isTiny) RoundedCornerShape(7.dp) else spec.iconButtonShape
    val lip = if (enabled && !isTiny && style != IconBtnStyle.OK_SOFT && style != IconBtnStyle.DANGER_SOFT) spec.buttonLipHeight else 0.dp

    val bg = when (style) {
        IconBtnStyle.ACCENT -> p.accent
        IconBtnStyle.OK -> p.ok
        IconBtnStyle.OK_SOFT, IconBtnStyle.INLINE_OK -> p.okSoft
        IconBtnStyle.DANGER_SOFT -> p.dangerSoft
        IconBtnStyle.DEFAULT -> p.surface
    }
    val fg = when (style) {
        IconBtnStyle.ACCENT -> p.onAccent
        IconBtnStyle.OK -> p.onOk
        IconBtnStyle.OK_SOFT, IconBtnStyle.INLINE_OK -> p.ok
        IconBtnStyle.DANGER_SOFT -> p.danger
        IconBtnStyle.DEFAULT -> p.text
    }
    val borderCol = when (style) {
        IconBtnStyle.ACCENT -> if (lip > 0.dp) p.lipAccent else Color.Transparent
        IconBtnStyle.OK -> if (lip > 0.dp) p.lipOk else Color.Transparent
        IconBtnStyle.OK_SOFT -> p.ok
        IconBtnStyle.DANGER_SOFT -> p.danger
        IconBtnStyle.INLINE_OK -> Color.Transparent
        IconBtnStyle.DEFAULT -> p.border
    }
    val lipCol = when (style) {
        IconBtnStyle.ACCENT -> p.lipAccent
        IconBtnStyle.OK -> p.lipOk
        else -> p.lip
    }
    val borderW = when {
        isTiny -> 0.dp
        style == IconBtnStyle.ACCENT || style == IconBtnStyle.OK -> if (lip > 0.dp) 1.5.dp else 0.dp
        spec.skin == MaserSkin.DEFAULT && !p.dark -> 1.5.dp
        else -> 1.dp
    }
    val pressOffset = if (lip > 0.dp && pressed && enabled) 2.dp else 0.dp

    Box(
        modifier
            .padding(bottom = lip)
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f },
    ) {
        if (lip > 0.dp) {
            Box(
                Modifier
                    .size(size)
                    .offset(y = lip)
                    .background(lipCol, shape),
            )
        }
        Box(
            Modifier
                .size(size)
                .offset(y = pressOffset)
                .clip(shape)
                .background(bg)
                .then(if (borderW > 0.dp) Modifier.border(borderW, borderCol, shape) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(iconSize))
        }
    }
}

enum class BadgeTone { NEUTRAL, OK, WARN, DANGER, ACCENT }

@Composable
fun MaserBadge(text: String, tone: BadgeTone = BadgeTone.NEUTRAL, showDot: Boolean = false) {
    val p = LocalMaserPalette.current
    val bg = when (tone) {
        BadgeTone.OK -> p.okSoft
        BadgeTone.WARN -> p.warnSoft
        BadgeTone.DANGER -> p.dangerSoft
        BadgeTone.ACCENT -> p.accentSoft
        BadgeTone.NEUTRAL -> p.inset
    }
    val fg = when (tone) {
        BadgeTone.OK -> p.ok
        BadgeTone.WARN -> p.warn
        BadgeTone.DANGER -> p.danger
        BadgeTone.ACCENT -> p.accent
        BadgeTone.NEUTRAL -> p.muted
    }
    Row(
        Modifier
            .height(21.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.5.dp),
    ) {
        if (showDot) {
            Box(Modifier.size(6.dp).background(fg, CircleShape))
        }
        Text(text, color = fg, fontSize = 10.2.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun MaserCodeChip(code: String) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    when (spec.codeChipStyle) {
        CodeChipStyle.DASHED -> {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.inset)
                    .drawBehind {
                        drawRoundRect(
                            color = p.borderStrong,
                            cornerRadius = CornerRadius(6.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))),
                        )
                    }
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
            ) {
                Text(code, color = p.text, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.GOLD_DOT_PILL, CodeChipStyle.LOTUS_DOT_PILL -> {
            val dotColor = if (spec.codeChipStyle == CodeChipStyle.GOLD_DOT_PILL) p.warn else p.specialAccent
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.warnSoft)
                    .border(1.dp, p.borderStrong, RoundedCornerShape(999.dp))
                    .padding(start = 6.dp, end = 9.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(5.dp).background(dotColor, CircleShape))
                Text(code, color = p.text, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.SEAL_SQUARE -> {
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(p.accentSoft)
                    .border(1.dp, p.accent, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
            ) {
                Text(code, color = p.accent, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.RIDDLE_SLIP -> {
            Box(
                Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(p.warnSoft)
                    .border(1.dp, p.border, RoundedCornerShape(3.dp))
                    .drawBehind {
                        drawRect(p.accent, topLeft = Offset.Zero, size = Size(3.dp.toPx(), size.height))
                    }
                    .padding(start = 8.dp, end = 6.dp, top = 1.5.dp, bottom = 1.5.dp),
            ) {
                Text(code, color = p.text, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.WILLOW_TAG -> {
            val shape = RoundedCornerShape(topStart = 10.dp, topEnd = 3.dp, bottomEnd = 10.dp, bottomStart = 3.dp)
            Box(
                Modifier
                    .clip(shape)
                    .background(p.accentSoft)
                    .border(1.dp, p.border, shape)
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
            ) {
                Text(code, color = p.accent, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.DIAMOND_CHIP -> {
            Row(
                Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(p.accentSoft)
                    .border(1.dp, p.accent, RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.size(5.dp).graphicsLayer { rotationZ = 45f }.background(p.warn))
                Text(code, color = p.text, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
        CodeChipStyle.MOON_PILL -> {
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.accentSoft)
                    .border(1.dp, p.borderStrong, RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            ) {
                Text(code, color = p.text, fontSize = 10.8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 0.4.sp)
            }
        }
    }
}

@Composable
fun MaserSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(spec.segmentedShape)
            .background(p.inset)
            .border(1.dp, p.border, spec.segmentedShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(spec.segmentItemShape)
                    .background(if (selected) p.accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (selected) p.onAccent else p.muted,
                    fontSize = 11.4.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MaserInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    secret: Boolean = false,
    type: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
    mono: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    var focused by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            color = p.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 2.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(spec.inputShape)
                .background(p.inset)
                .border(1.dp, if (focused) p.accent else p.border, spec.inputShape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    placeholder,
                    color = p.faint,
                    fontSize = 13.sp,
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = p.text,
                    fontSize = 13.sp,
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = type),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                cursorBrush = SolidColor(p.accent),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            )
        }
    }
}

@Composable
internal fun MaserBottomNav(
    activeTab: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val skin = p.skin
    val tabs = listOf(Tab.ROOMS to "房间", Tab.GAMES to "游戏", Tab.SETTINGS to "设置")

    if (spec.isFloatingNav) {
        val sidePad = if (skin == MaserSkin.ZHONGYUAN) 16.dp else 14.dp
        val borderColor = when {
            p.dark -> Color(0x14FFFFFF)
            skin == MaserSkin.LANTERN_FESTIVAL -> p.borderStrong
            else -> p.border
        }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = sidePad, end = sidePad, bottom = 12.dp)
                .height(56.dp)
                .clip(spec.navShape)
                .background(p.navSurface)
                .border(1.dp, borderColor, spec.navShape)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(if (skin == MaserSkin.CHRISTMAS) 4.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (tab, title) ->
                NavTabItem(
                    tab = tab,
                    title = title,
                    selected = tab == activeTab,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(p.navSurface),
        ) {
            when (skin) {
                MaserSkin.DRAGON_BOAT -> FiveCordBar(height = 3.dp)
                MaserSkin.SPRING_FESTIVAL -> Box(Modifier.fillMaxWidth().height(2.dp).background(p.accent))
                MaserSkin.DEFAULT -> Box(
                    Modifier.fillMaxWidth()
                        .height(if (p.dark) 1.dp else 1.5.dp)
                        .background(if (p.dark) Color(0x14FFFFFF) else p.borderStrong),
                )
                else -> Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (skin == MaserSkin.QINGMING) 18.dp else 12.dp,
                        end = if (skin == MaserSkin.QINGMING) 18.dp else 12.dp,
                        top = if (skin == MaserSkin.QINGMING) 4.dp else 8.dp,
                        bottom = 10.dp,
                    )
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(
                    when (skin) {
                        MaserSkin.SPRING_FESTIVAL -> 10.dp
                        MaserSkin.DEFAULT -> 9.dp
                        else -> 8.dp
                    },
                ),
            ) {
                tabs.forEach { (tab, title) ->
                    NavTabItem(
                        tab = tab,
                        title = title,
                        selected = tab == activeTab,
                        onClick = { onSelect(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTabItem(
    tab: Tab,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val skin = p.skin
    val isKeycap = skin == MaserSkin.DEFAULT
    val lip = if (isKeycap && !p.dark) 2.dp else 0.dp
    val bg = when {
        skin == MaserSkin.QINGMING -> Color.Transparent
        skin == MaserSkin.ZHONGYUAN && selected -> p.accentSoft
        skin == MaserSkin.DEFAULT && !selected -> p.surface
        selected -> p.accent
        else -> Color.Transparent
    }
    val fg = when {
        skin == MaserSkin.QINGMING && selected -> p.accent
        skin == MaserSkin.QINGMING -> p.faint
        skin == MaserSkin.ZHONGYUAN && selected -> p.text
        skin == MaserSkin.LANTERN_FESTIVAL && selected -> Color(0xFFFFF8EE)
        skin == MaserSkin.CHRISTMAS && selected -> Color.White
        selected -> p.onAccent
        else -> p.navInactiveContent
    }
    val borderCol = when {
        isKeycap && selected -> if (p.dark) p.lipAccent else p.lipAccent
        isKeycap -> p.border
        else -> Color.Transparent
    }
    val lipCol = if (selected) p.lipAccent else p.lip

    val itemHeight = when {
        spec.isFloatingNav -> Dp.Unspecified
        skin == MaserSkin.QINGMING -> 50.dp
        skin == MaserSkin.DRAGON_BOAT -> 43.dp
        else -> 45.dp
    }

    Box(modifier.padding(bottom = lip)) {
        if (lip > 0.dp) {
            Box(
                Modifier
                    .matchParentSize()
                    .offset(y = lip)
                    .background(lipCol, spec.navItemShape),
            )
        }
        val itemMod = Modifier
            .fillMaxWidth()
            .then(if (itemHeight != Dp.Unspecified) Modifier.height(itemHeight) else Modifier.fillMaxHeight())
            .clip(spec.navItemShape)
            .background(bg)
            .then(if (isKeycap) Modifier.border(if (p.dark) 1.dp else 1.5.dp, borderCol, spec.navItemShape) else Modifier)
            .then(
                if (selected && spec.navBottomUnderline) {
                    Modifier.drawBehind {
                        val barW = if (skin == MaserSkin.QINGMING) 32.dp.toPx() else size.width
                        val barH = 2.dp.toPx()
                        val startX = (size.width - barW) / 2f
                        drawRect(
                            color = if (skin == MaserSkin.ZHONGYUAN) p.specialAccent else p.accent,
                            topLeft = Offset(startX, size.height - barH),
                            size = Size(barW, barH),
                        )
                    }
                } else Modifier,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = fg),
                role = Role.Tab,
                onClick = onClick,
            )

        CompositionLocalProvider(LocalContentColor provides fg) {
            if (spec.navStackedItems) {
                Column(
                    modifier = itemMod,
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(FestivalIcons.tabIcon(skin, tab), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(title, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, fontFamily = spec.displayFontFamily)
                }
            } else {
                Row(
                    modifier = itemMod,
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(FestivalIcons.tabIcon(skin, tab), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        title,
                        color = fg,
                        fontSize = if (skin == MaserSkin.SPRING_FESTIVAL) 13.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (skin == MaserSkin.SPRING_FESTIVAL || skin == MaserSkin.ZHONGYUAN || skin == MaserSkin.MID_AUTUMN) spec.displayFontFamily else FontFamily.SansSerif,
                    )
                }
            }
        }
    }
}

@Composable
fun MaserBottomSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val borderCol = if (p.dark) Color(0x1AFFFFFF) else p.borderStrong
    val topAccentColor = when (p.skin) {
        MaserSkin.CHRISTMAS, MaserSkin.MID_AUTUMN -> p.specialAccent
        MaserSkin.SPRING_FESTIVAL, MaserSkin.QINGMING -> p.accent
        MaserSkin.LANTERN_FESTIVAL -> p.warn
        MaserSkin.ZHONGYUAN -> p.specialAccent
        else -> null
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(p.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .heightIn(max = 680.dp)
                    .clip(spec.sheetShape)
                    .background(p.elevated)
                    .border(if (p.dark) 1.dp else 1.5.dp, borderCol, spec.sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                if (spec.useFiveCordTop) {
                    FiveCordBar(height = 3.dp)
                } else if (topAccentColor != null && !p.dark) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(topAccentColor))
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Box(
                        Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(p.borderStrong)
                            .align(Alignment.CenterHorizontally),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                title,
                                color = p.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = spec.displayFontFamily,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(subtitle, color = p.muted, fontSize = 11.2.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                        MaserIconButton(MaserIcons.Close, "关闭", onDismiss, size = 32.dp, iconSize = 15.dp)
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun MaserAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val borderCol = if (p.dark) Color(0x1AFFFFFF) else p.borderStrong
    Dialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(p.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = dismissible,
                    onClick = onDismiss,
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .heightIn(max = 620.dp)
                    .clip(spec.dialogShape)
                    .background(p.elevated)
                    .border(if (p.dark) 1.dp else 1.5.dp, borderCol, spec.dialogShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                if (spec.useFiveCordTop) FiveCordBar(height = 3.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(19.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        title,
                        color = p.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = spec.displayFontFamily,
                    )
                    content()
                }
            }
        }
    }
}
