package xyz.liusui.maser.n2n.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class BackdropParticle(
    var x: Float,
    var y: Float,
    val r: Float,
    val vy: Float,
    val vx: Float,
    val phase: Float,
    var rot: Float,
    val vrot: Float,
    val kind: Int,
)

private class BurstItem(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    var life: Float,
    val gold: Boolean,
    val ring: Boolean,
)

private class RippleItem(var x: Float, var r: Float, var a: Float)

private class BackdropState(skin: MaserSkin) {
    val rng = Random(skin.ordinal * 997 + 1225)
    val particles: List<BackdropParticle>
    val bursts = mutableListOf<BurstItem>()
    var lastBurstSec = 0f
    var lastStepSec = -1f
    val ripples = listOf(
        RippleItem(90f, 4f, 0.50f),
        RippleItem(240f, 12f, 0.35f),
        RippleItem(320f, 2f, 0.60f),
    )

    init {
        val count = when (skin) {
            MaserSkin.QINGMING -> 52
            MaserSkin.CHRISTMAS -> 46
            MaserSkin.SPRING_FESTIVAL -> 40
            else -> 34
        }
        particles = List(count) { i ->
            BackdropParticle(
                x = rng.nextFloat() * 390f,
                y = rng.nextFloat() * 844f,
                r = 1.5f + rng.nextFloat() * 3.8f,
                vy = if (skin == MaserSkin.QINGMING) 5.2f + rng.nextFloat() * 3.8f else 0.65f + rng.nextFloat() * 1.45f,
                vx = if (skin == MaserSkin.QINGMING) -1.4f else (rng.nextFloat() - 0.5f) * 0.6f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                rot = rng.nextFloat() * (2f * PI.toFloat()),
                vrot = (rng.nextFloat() - 0.5f) * 0.08f,
                kind = i % 5,
            )
        }
    }
}

@Composable
fun MaserScene(content: @Composable () -> Unit) {
    val p = LocalMaserPalette.current
    val spec = LocalMaserSpec.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val statusTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    val navBottomPx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
    val simState = remember(p.skin) { BackdropState(p.skin) }
    val frameNanos = remember { mutableLongStateOf(0L) }

    LaunchedEffect(p.skin, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val baseNanos = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    frameNanos.longValue = now - baseNanos
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(p.canvas)) {
        Canvas(Modifier.fillMaxSize()) {
            val t = (frameNanos.longValue / 1_000_000_000f)
            val dtFactor = if (simState.lastStepSec < 0f) {
                simState.lastStepSec = t
                1f
            } else {
                val dt = (t - simState.lastStepSec).coerceIn(0f, 0.05f)
                simState.lastStepSec = t
                dt * 60f
            }
            val dp = density.density
            val logicalW = size.width / dp
            val logicalH = size.height / dp
            val statusTopDp = statusTopPx / dp
            val navAllowanceDp = if (spec.isFloatingNav) 90f else 72f
            val bottomNavTopDp = logicalH - (navBottomPx / dp) - navAllowanceDp

            when (p.skin) {
                MaserSkin.DEFAULT -> drawDefaultBackdrop(simState, t, dtFactor, logicalW, logicalH, dp, p.dark)
                MaserSkin.CHRISTMAS -> drawChristmasBackdrop(simState, t, dtFactor, logicalW, logicalH, dp, p.dark)
                MaserSkin.SPRING_FESTIVAL -> drawSpringFestivalBackdrop(simState, t, dtFactor, logicalW, logicalH, statusTopDp, dp)
                MaserSkin.LANTERN_FESTIVAL -> drawLanternFestivalBackdrop(simState, t, dtFactor, logicalW, logicalH, dp, p.dark)
                MaserSkin.QINGMING -> drawQingmingBackdrop(simState, t, dtFactor, logicalW, logicalH, bottomNavTopDp, dp, p.dark)
                MaserSkin.DRAGON_BOAT -> drawDragonBoatBackdrop(simState, t, dtFactor, logicalW, logicalH, bottomNavTopDp, dp, p.dark)
                MaserSkin.ZHONGYUAN -> drawZhongyuanBackdrop(simState, t, dtFactor, logicalW, logicalH, bottomNavTopDp, dp, p.dark)
                MaserSkin.MID_AUTUMN -> drawMidAutumnBackdrop(simState, t, dtFactor, logicalW, logicalH, statusTopDp, dp, p.dark)
            }
        }

        content()

        HangingOrnament(
            skin = p.skin,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 6.dp),
        )
    }
}

private fun DrawScope.drawDefaultBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    dp: Float,
    dark: Boolean,
) {
    val dotColor = if (dark) Color(0x4750586B) else Color(0x57B8A98E)
    var y = 16f
    while (y < h) {
        var x = 16f
        while (x < w) {
            drawRect(dotColor, Offset(x * dp, y * dp), Size(2f * dp, 2f * dp))
            x += 30f
        }
        y += 30f
    }
    val cols = listOf(Color(0xFFE84C3D), Color(0xFF1F9D6B), Color(0xFFD98A14), Color(0xFF6C6358))
    val alpha = if (dark) 0.30f else 0.26f
    for (pt in st.particles) {
        pt.y += pt.vy * 0.55f * dt
        pt.x += sin(t + pt.phase) * 0.25f * dt
        pt.rot += pt.vrot * 0.5f * dt
        if (pt.y > h + 10f) {
            pt.y = -10f
            pt.x = st.rng.nextFloat() * w
        }
        val side = pt.r * 1.9f * dp
        val deg = pt.rot * (180f / PI.toFloat())
        rotate(deg, pivot = Offset(pt.x * dp, pt.y * dp)) {
            drawRect(
                cols[pt.kind % 4].copy(alpha = alpha),
                topLeft = Offset(pt.x * dp - pt.r * dp, pt.y * dp - pt.r * dp),
                size = Size(side, side),
            )
        }
    }
}

private fun DrawScope.drawChristmasBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    dp: Float,
    dark: Boolean,
) {
    drawRect(
        Brush.radialGradient(
            colors = listOf(
                if (dark) Color(0x38D9384B) else Color(0x17B82235),
                Color.Transparent,
            ),
            center = Offset(40f * dp, 60f * dp),
            radius = 220f * dp,
        ),
    )
    for (pt in st.particles) {
        pt.y += pt.vy * 0.68f * dt
        pt.x += sin(t * 1.2f + pt.phase) * 0.6f * dt
        if (pt.y > h + 12f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val cx = pt.x * dp
        val cy = pt.y * dp
        if (pt.kind == 0) {
            val a = (0.28f + sin(t * 3f + pt.phase) * 0.16f).coerceIn(0f, 1f)
            val star = (if (dark) Color(0xFFE8C26C) else Color(0xFFC89B3C)).copy(alpha = a)
            val arm = 5f * dp
            val sw = 1.4f * dp
            drawLine(star, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = sw)
            drawLine(star, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = sw)
        } else {
            val snow = if (dark) Color(0x6BFFFFFF) else Color(0x9EAAC0D8)
            drawCircle(snow, pt.r * dp, Offset(cx, cy))
        }
    }
}

private fun DrawScope.drawSpringFestivalBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    statusTopDp: Float,
    dp: Float,
) {
    val swayRad = sin(t * 2.1f) * 0.10f
    val swayDeg = swayRad * (180f / PI.toFloat())
    val anchorX = 11f
    val anchorY = statusTopDp + 4f

    rotate(swayDeg, pivot = Offset(anchorX * dp, anchorY * dp)) {
        translate(left = anchorX * dp, top = anchorY * dp) {
            drawLine(
                Color(0x8CC79222),
                Offset(0f, 0f),
                Offset(0f, 118f * dp),
                strokeWidth = 1.6f * dp,
            )
            for (i in 0 until 9) {
                val cy = 14f + i * 10.5f
                val side = if (i % 2 == 0) -1f else 1f
                val cx = side * 5.2f
                rotate(side * -31.5f, pivot = Offset(cx * dp, cy * dp)) {
                    val col = if (i % 3 == 0) Color(0x9EE5B85A) else Color(0x9ED62828)
                    drawRect(col, Offset((cx - 3.6f) * dp, (cy - 2.6f) * dp), Size(7.2f * dp, 5.2f * dp))
                    drawRect(Color(0xB3F4C868), Offset((cx - 3.6f) * dp, (cy - 2.6f) * dp), Size(1.6f * dp, 5.2f * dp))
                }
            }
        }
    }

    val tipX = anchorX - sin(swayRad) * 118f
    val tipY = anchorY + cos(swayRad) * 118f

    if (t - st.lastBurstSec > 1.25f) {
        st.lastBurstSec = t
        for (i in 0 until 14) {
            val ang = (2f * PI.toFloat() * i) / 14f + (st.rng.nextFloat() - 0.5f) * 0.25f
            val spd = 2.0f + st.rng.nextFloat() * 3.0f
            st.bursts.add(BurstItem(tipX, tipY, cos(ang) * spd, sin(ang) * spd, 1.0f, i % 2 == 0, false))
        }
        st.bursts.add(BurstItem(tipX, tipY, 0f, 0f, 1.0f, true, true))
    }

    var bi = st.bursts.size - 1
    while (bi >= 0) {
        val b = st.bursts[bi]
        b.life -= 0.032f * dt
        if (b.life <= 0f) {
            st.bursts.removeAt(bi)
        } else if (b.ring) {
            drawCircle(
                Color(0xFFFFD45C).copy(alpha = (b.life * 0.8f).coerceIn(0f, 1f)),
                radius = ((1f - b.life) * 34f + 6f) * dp,
                center = Offset(b.x * dp, b.y * dp),
                style = Stroke(width = 2f * dp),
            )
        } else {
            b.x += b.vx * dt
            b.y += b.vy * dt
            val col = (if (b.gold) Color(0xFFFFDC5A) else Color(0xFFF04438)).copy(alpha = b.life.coerceIn(0f, 1f))
            drawCircle(col, (2.2f + b.life * 1.4f) * dp, Offset(b.x * dp, b.y * dp))
        }
        bi--
    }

    for (pt in st.particles) {
        pt.y += pt.vy * 0.72f * dt
        pt.x += sin(t * 1.6f + pt.phase) * 0.9f * dt
        pt.rot += pt.vrot * dt
        if (pt.y > h + 12f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val col = if (pt.kind % 2 == 0) Color(0x75D62828) else Color(0x8CE5B85A)
        val deg = pt.rot * (180f / PI.toFloat())
        rotate(deg, pivot = Offset(pt.x * dp, pt.y * dp)) {
            if (pt.kind % 3 == 0) {
                drawRect(
                    col,
                    Offset((pt.x - pt.r * 1.2f) * dp, (pt.y - pt.r * 0.55f) * dp),
                    Size(pt.r * 2.4f * dp, pt.r * 1.1f * dp),
                )
            } else {
                drawCircle(col, pt.r * 0.65f * dp, Offset(pt.x * dp, pt.y * dp))
            }
        }
    }
}

private fun DrawScope.drawLanternFestivalBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    dp: Float,
    dark: Boolean,
) {
    drawRect(
        Brush.radialGradient(
            colors = listOf(
                if (dark) Color(0x2EF7BE4F) else Color(0x2EFFAC48),
                Color.Transparent,
            ),
            center = Offset(w * 0.5f * dp, 120f * dp),
            radius = 280f * dp,
        ),
    )
    for (pt in st.particles) {
        pt.y += pt.vy * 0.55f * dt
        pt.x += sin(t * 1.1f + pt.phase) * 0.65f * dt
        if (pt.y > h + 12f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val glow = (0.30f + sin(t * 3.5f + pt.phase) * 0.16f).coerceIn(0f, 1f)
        val col = (if (pt.kind % 2 == 0) Color(0xFFF7BE4F) else Color(0xFFFF7043)).copy(alpha = glow)
        drawCircle(col, pt.r * 0.9f * dp, Offset(pt.x * dp, pt.y * dp))
    }
}

private fun DrawScope.drawQingmingBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    bottomNavTopDp: Float,
    dp: Float,
    dark: Boolean,
) {
    val horizonY = (bottomNavTopDp - 14f).coerceAtLeast(h * 0.68f)
    val farMountain = Path().apply {
        moveTo(0f, (horizonY - 62f) * dp)
        quadraticTo(w * 0.24f * dp, (horizonY - 140f) * dp, w * 0.50f * dp, (horizonY - 82f) * dp)
        quadraticTo(w * 0.77f * dp, (horizonY - 148f) * dp, w * dp, (horizonY - 78f) * dp)
        lineTo(w * dp, h * dp)
        lineTo(0f, h * dp)
        close()
    }
    drawPath(farMountain, if (dark) Color(0x1A3BB88E) else Color(0x1A268265))

    val nearMountain = Path().apply {
        moveTo(0f, (horizonY - 28f) * dp)
        quadraticTo(w * 0.33f * dp, (horizonY - 76f) * dp, w * 0.62f * dp, (horizonY - 34f) * dp)
        quadraticTo(w * 0.86f * dp, (horizonY - 72f) * dp, w * dp, (horizonY - 36f) * dp)
        lineTo(w * dp, h * dp)
        lineTo(0f, h * dp)
        close()
    }
    drawPath(nearMountain, if (dark) Color(0x7319342C) else Color(0x24266452))

    // White-wall dark-tile Jiangnan cottages
    val wallCol = if (dark) Color(0x1FE6F5EE) else Color(0x99FFFFFF)
    val roofCol = if (dark) Color(0xB312201C) else Color(0x73203E36)
    val c1x = 42f
    val c2x = (w - 106f).coerceAtLeast(180f)
    drawRect(wallCol, Offset(c1x * dp, (horizonY - 28f) * dp), Size(34f * dp, 24f * dp))
    drawRect(wallCol, Offset(c2x * dp, (horizonY - 34f) * dp), Size(40f * dp, 26f * dp))
    val r1 = Path().apply {
        moveTo((c1x - 6f) * dp, (horizonY - 28f) * dp)
        lineTo((c1x + 17f) * dp, (horizonY - 42f) * dp)
        lineTo((c1x + 40f) * dp, (horizonY - 28f) * dp)
        close()
    }
    val r2 = Path().apply {
        moveTo((c2x - 6f) * dp, (horizonY - 34f) * dp)
        lineTo((c2x + 20f) * dp, (horizonY - 49f) * dp)
        lineTo((c2x + 46f) * dp, (horizonY - 34f) * dp)
        close()
    }
    drawPath(r1, roofCol)
    drawPath(r2, roofCol)

    // Slanted rain streaks + apricot petals
    for (pt in st.particles) {
        if (pt.kind == 0) {
            pt.y += 1.05f * dt
            pt.x += sin(t + pt.phase) * 0.65f * dt
            if (pt.y > h) {
                pt.y = -10f
                pt.x = st.rng.nextFloat() * w
            }
            val deg = (t + pt.phase) * (180f / PI.toFloat())
            rotate(deg, pivot = Offset(pt.x * dp, pt.y * dp)) {
                drawOval(
                    color = if (dark) Color(0x7AEC8FA0) else Color(0x73D87082),
                    topLeft = Offset((pt.x - 4f) * dp, (pt.y - 2.2f) * dp),
                    size = Size(8f * dp, 4.4f * dp),
                )
            }
        } else {
            pt.y += pt.vy * 1.15f * dt
            pt.x += pt.vx * dt
            if (pt.y > horizonY) {
                pt.y = -16f
                pt.x = st.rng.nextFloat() * (w + 60f)
            }
            drawLine(
                color = if (dark) Color(0x4794D6BE) else Color(0x42367E66),
                start = Offset(pt.x * dp, pt.y * dp),
                end = Offset((pt.x - 4.5f) * dp, (pt.y + 16f) * dp),
                strokeWidth = 1.05f * dp,
            )
        }
    }

    // Expanding raindrop ripples on lower water
    for (rp in st.ripples) {
        rp.r += 0.35f * dt
        rp.a -= 0.006f * dt
        if (rp.a <= 0f) {
            rp.x = 30f + st.rng.nextFloat() * (w - 60f).coerceAtLeast(60f)
            rp.r = 2f
            rp.a = 0.45f
        }
        val col = (if (dark) Color(0xFF94D6BE) else Color(0xFF268265)).copy(alpha = rp.a.coerceIn(0f, 1f))
        drawOval(
            color = col,
            topLeft = Offset((rp.x - rp.r * 1.9f) * dp, (horizonY + 8f - rp.r * 0.45f) * dp),
            size = Size(rp.r * 3.8f * dp, rp.r * 0.9f * dp),
            style = Stroke(width = 1f * dp),
        )
    }
}

private fun DrawScope.drawDragonBoatBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    bottomNavTopDp: Float,
    dp: Float,
    dark: Boolean,
) {
    // Keep river and racing dragon boat cleanly visible right above the bottom nav bar on all screen heights.
    val riverY = (bottomNavTopDp - 114f).coerceAtLeast(h * 0.66f)
    val riverPath = Path().apply {
        moveTo(0f, riverY * dp)
        var x = 0f
        while (x <= w + 20f) {
            lineTo(x * dp, (riverY + sin(x * 0.03f + t * 2.2f) * 5f) * dp)
            x += 20f
        }
        lineTo(w * dp, h * dp)
        lineTo(0f, h * dp)
        close()
    }
    drawPath(riverPath, if (dark) Color(0x611A604A) else Color(0x2E1F8E60))

    val waveColor = if (dark) Color(0x4748DA9E) else Color(0x42167A52)
    for (row in 0 until 4) {
        val path = Path()
        var x = 0f
        while (x <= w + 18f) {
            val y = riverY + 18f + row * 22f + sin(x * 0.035f + t * (2f + row * 0.35f) + row) * 4f
            if (x == 0f) path.moveTo(x * dp, y * dp) else path.lineTo(x * dp, y * dp)
            x += 18f
        }
        drawPath(path, waveColor, style = Stroke(width = 1.5f * dp))
    }

    val boatX = ((t * 42f) % (w + 150f)) - 75f
    val boatY = riverY + 46f + sin(t * 3.5f) * 2.2f
    drawDragonBoat(boatX, boatY, t, dp, dark)

    // Falling bamboo leaves & gold sparks above the river
    for (pt in st.particles) {
        pt.y += pt.vy * 0.68f * dt
        pt.x += sin(t * 1.4f + pt.phase) * 0.85f * dt
        pt.rot += pt.vrot * 0.8f * dt
        if (pt.y > riverY - 8f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val deg = pt.rot * (180f / PI.toFloat())
        rotate(deg, pivot = Offset(pt.x * dp, pt.y * dp)) {
            if (pt.kind % 2 == 0) {
                drawOval(
                    color = if (dark) Color(0x6634D399) else Color(0x571B7D56),
                    topLeft = Offset((pt.x - pt.r * 2.1f) * dp, (pt.y - pt.r * 0.72f) * dp),
                    size = Size(pt.r * 4.2f * dp, pt.r * 1.44f * dp),
                )
            } else {
                drawCircle(
                    color = if (dark) Color(0x73F2B03D) else Color(0x61D68516),
                    radius = pt.r * 0.65f * dp,
                    center = Offset(pt.x * dp, pt.y * dp),
                )
            }
        }
    }
}

private fun DrawScope.drawDragonBoat(x: Float, y: Float, t: Float, dp: Float, dark: Boolean) {
    translate(left = x * dp, top = y * dp) {
        // Trailing oar splash ellipses
        for (s in 1..4) {
            val sx = -54f - s * 14f
            val sy = 7f + sin(t * 5f + s) * 1.5f
            val rx = 8f + s * 2f
            val col = if (dark) Color(0xFFDCFCF0).copy(alpha = (0.34f - s * 0.07f).coerceAtLeast(0f))
            else Color.White.copy(alpha = (0.55f - s * 0.11f).coerceAtLeast(0f))
            drawOval(col, Offset((sx - rx) * dp, (sy - 2.2f) * dp), Size(rx * 2f * dp, 4.4f * dp))
        }
        // Hull
        val hull = Path().apply {
            moveTo(-48f * dp, 0f)
            quadraticTo(0f, 14f * dp, 46f * dp, -2f * dp)
            lineTo(54f * dp, -14f * dp)
            lineTo(44f * dp, -9f * dp)
            lineTo(-42f * dp, -5f * dp)
            close()
        }
        drawPath(hull, if (dark) Color(0xFF26B980) else Color(0xFF136A47))
        drawPath(hull, if (dark) Color(0xFFF2B03D) else Color(0xFFFFE09A), style = Stroke(width = 1.4f * dp))
        // Dragon prow head & eye
        drawCircle(Color(0xFFD9463A), 5f * dp, Offset(52f * dp, -13f * dp))
        drawCircle(Color(0xFFFFE08A), 1.5f * dp, Offset(53.5f * dp, -14f * dp))
        // Tail fin
        val tail = Path().apply {
            moveTo(-44f * dp, -4f * dp)
            lineTo(-56f * dp, -15f * dp)
            lineTo(-48f * dp, -1f * dp)
            close()
        }
        drawPath(tail, Color(0xFFD68516))
        // Drummer
        drawCircle(Color(0xFFFFE08A), 3.2f * dp, Offset(32f * dp, -12f * dp))
        drawRect(Color(0xFFD9463A), Offset(26f * dp, -10f * dp), Size(5f * dp, 5f * dp))
        // 4 rhythmic paddlers
        val paddlerHead = if (dark) Color(0xFFF2FBF6) else Color(0xFFFFFDF5)
        val oarColor = if (dark) Color(0xFFF2B03D) else Color(0xFFD68516)
        for (i in 0 until 4) {
            val px = -26f + i * 14f
            val swing = sin(t * 7.5f + i * 0.25f) * 0.55f
            drawCircle(paddlerHead, 2.7f * dp, Offset(px * dp, -11f * dp))
            drawLine(
                color = oarColor,
                start = Offset(px * dp, -6f * dp),
                end = Offset((px + sin(swing) * 10f - 3f) * dp, (9f + cos(swing) * 2f) * dp),
                strokeWidth = 1.8f * dp,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawZhongyuanBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    bottomNavTopDp: Float,
    dp: Float,
    dark: Boolean,
) {
    val rippleBase = if (dark) Color(0xFF3CC4AA) else Color(0xFF5A48A0)
    val ryBase = (bottomNavTopDp - 64f).coerceAtLeast(h * 0.72f)
    for (i in 0 until 3) {
        val cx = w * (0.20f + i * 0.30f)
        val cy = ryBase + (i % 2) * 30f
        val rr = 18f + ((t * 14f + i * 16f) % 36f)
        val alpha = ((1f - (rr - 18f) / 36f).coerceAtLeast(0f)) * 0.55f
        drawOval(
            color = rippleBase.copy(alpha = alpha * if (dark) 0.40f else 0.34f),
            topLeft = Offset((cx - rr * 1.4f) * dp, (cy - rr * 0.34f) * dp),
            size = Size(rr * 2.8f * dp, rr * 0.68f * dp),
            style = Stroke(width = 1.2f * dp),
        )
    }
    for (pt in st.particles) {
        pt.y += pt.vy * 0.52f * dt
        pt.x += sin(t + pt.phase) * 0.55f * dt
        if (pt.y > h + 12f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val a = (0.30f + sin(t * 2.8f + pt.phase) * 0.16f).coerceIn(0f, 1f)
        val col = if (pt.kind % 3 == 0) Color(0xFF8E7EE6).copy(alpha = a)
        else Color(0xFFF5AE4C).copy(alpha = (a + 0.10f).coerceIn(0f, 1f))
        drawCircle(col, pt.r * 0.95f * dp, Offset(pt.x * dp, pt.y * dp))
    }
}

private fun DrawScope.drawMidAutumnBackdrop(
    st: BackdropState,
    t: Float,
    dt: Float,
    w: Float,
    h: Float,
    statusTopDp: Float,
    dp: Float,
    dark: Boolean,
) {
    // Full moon gliding slowly from left edge to right edge seamlessly
    val prog = (t * 0.045f) % 1f
    val moonX = -32f + prog * (w + 64f)
    val moonY = statusTopDp + 104f - sin(prog * PI.toFloat()) * 56f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                if (dark) Color(0x70FFE28A) else Color(0x66F2B84B),
                Color(0x00F2B84B),
            ),
            center = Offset(moonX * dp, moonY * dp),
            radius = 92f * dp,
        ),
        radius = 92f * dp,
        center = Offset(moonX * dp, moonY * dp),
    )
    drawCircle(if (dark) Color(0xFFFFE8A3) else Color(0xFFF6C65B), 32f * dp, Offset(moonX * dp, moonY * dp))
    val crater = if (dark) Color(0x47CD9B30) else Color(0x33B87E12)
    drawCircle(crater, 8f * dp, Offset((moonX - 9f) * dp, (moonY - 7f) * dp))
    drawCircle(crater, 6f * dp, Offset((moonX + 11f) * dp, (moonY + 8f) * dp))

    val cloudX = (t * 14f) % (w + 140f) - 70f
    drawOval(
        color = if (dark) Color(0x1FA6B3CF) else Color(0x73FFFFFF),
        topLeft = Offset((cloudX - 48f) * dp, (statusTopDp + 110f) * dp),
        size = Size(96f * dp, 24f * dp),
    )

    // Falling 4-petal golden osmanthus blossoms
    val petalColor = if (dark) Color(0x75F2B84B) else Color(0x61C88914)
    val osmanthus = Path()
    for (pt in st.particles) {
        pt.y += pt.vy * 0.58f * dt
        pt.x += sin(t * 1.1f + pt.phase) * 0.7f * dt
        pt.rot += pt.vrot * 0.6f * dt
        if (pt.y > h + 12f) {
            pt.y = -12f
            pt.x = st.rng.nextFloat() * w
        }
        val r = pt.r * dp
        val deg = pt.rot * (180f / PI.toFloat())
        rotate(deg, pivot = Offset(pt.x * dp, pt.y * dp)) {
            translate(left = pt.x * dp, top = pt.y * dp) {
                osmanthus.reset()
                osmanthus.moveTo(0f, -r * 1.3f)
                osmanthus.lineTo(r * 0.45f, -r * 0.45f)
                osmanthus.lineTo(r * 1.3f, 0f)
                osmanthus.lineTo(r * 0.45f, r * 0.45f)
                osmanthus.lineTo(0f, r * 1.3f)
                osmanthus.lineTo(-r * 0.45f, r * 0.45f)
                osmanthus.lineTo(-r * 1.3f, 0f)
                osmanthus.lineTo(-r * 0.45f, -r * 0.45f)
                osmanthus.close()
                drawPath(osmanthus, petalColor)
            }
        }
    }
}
