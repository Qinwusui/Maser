package xyz.liusui.maser.n2n.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun HangingOrnament(skin: MaserSkin, modifier: Modifier = Modifier) {
    val halfPeriodMs = when (skin) {
        MaserSkin.SPRING_FESTIVAL -> 1450
        MaserSkin.DRAGON_BOAT -> 1550
        MaserSkin.QINGMING -> 2050
        MaserSkin.ZHONGYUAN -> 2200
        else -> 1700
    }
    val transition = rememberInfiniteTransition(label = "ornament-${skin.id}")
    val angle by transition.animateFloat(
        initialValue = -6.5f,
        targetValue = 6.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(halfPeriodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sway",
    )
    val (w, h) = when (skin) {
        MaserSkin.DEFAULT -> 38.dp to 82.dp
        MaserSkin.CHRISTMAS -> 42.dp to 88.dp
        MaserSkin.DRAGON_BOAT, MaserSkin.MID_AUTUMN -> 44.dp to 94.dp
        MaserSkin.QINGMING -> 44.dp to 96.dp
        else -> 42.dp to 96.dp
    }

    Canvas(
        modifier = modifier
            .size(w, h)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0f)
                rotationZ = angle
            },
    ) {
        when (skin) {
            MaserSkin.DEFAULT -> drawCartridgeCharm()
            MaserSkin.CHRISTMAS -> drawChristmasBell()
            MaserSkin.SPRING_FESTIVAL -> drawPalaceLantern()
            MaserSkin.LANTERN_FESTIVAL -> drawRevolvingLantern()
            MaserSkin.QINGMING -> drawWillowKite()
            MaserSkin.DRAGON_BOAT -> drawZongziPendant()
            MaserSkin.ZHONGYUAN -> drawLotusLantern()
            MaserSkin.MID_AUTUMN -> drawMoonPendant()
        }
    }
}

private fun DrawScope.s(v: Float, viewW: Float = 42f): Float = v * (size.width / viewW)

private fun DrawScope.drawCartridgeCharm() {
    val u = size.width / 38f
    drawLine(Color(0xFFB8A98E), Offset(19f * u, 0f), Offset(19f * u, 26f * u), strokeWidth = 2f * u)
    drawRoundRect(Color(0xFFE84C3D), Offset(8f * u, 24f * u), Size(22f * u, 30f * u), CornerRadius(5f * u))
    drawRoundRect(
        Color(0xFFB83226),
        Offset(8f * u, 24f * u),
        Size(22f * u, 30f * u),
        CornerRadius(5f * u),
        style = Stroke(1.8f * u),
    )
    drawRoundRect(Color(0xFFFFFDF8), Offset(12f * u, 30f * u), Size(14f * u, 10f * u), CornerRadius(2f * u))
    drawCircle(Color(0xFFF5B43B), 2.2f * u, Offset(15f * u, 46f * u))
    drawCircle(Color(0xFF1F9D6B), 2.2f * u, Offset(23f * u, 46f * u))
    drawLine(Color(0xFFB83226), Offset(19f * u, 54f * u), Offset(19f * u, 66f * u), strokeWidth = 2f * u)
    drawCircle(Color(0xFFF5B43B), 3.5f * u, Offset(19f * u, 69f * u))
}

private fun DrawScope.drawChristmasBell() {
    val u = size.width / 42f
    drawLine(Color(0xFFC82B3B), Offset(21f * u, 0f), Offset(21f * u, 26f * u), strokeWidth = 2.2f * u)
    rotate(-28f, pivot = Offset(15f * u, 28f * u)) {
        drawOval(Color(0xFF1E7B55), Offset(9f * u, 24.4f * u), Size(12f * u, 7.2f * u))
    }
    rotate(28f, pivot = Offset(27f * u, 28f * u)) {
        drawOval(Color(0xFF1E7B55), Offset(21f * u, 24.4f * u), Size(12f * u, 7.2f * u))
    }
    drawCircle(Color(0xFFC82B3B), 3f * u, Offset(21f * u, 29f * u))
    val bell = Path().apply {
        moveTo(21f * u, 33f * u)
        cubicTo(13f * u, 33f * u, 10f * u, 43f * u, 9f * u, 51f * u)
        lineTo(33f * u, 51f * u)
        cubicTo(32f * u, 43f * u, 29f * u, 33f * u, 21f * u, 33f * u)
        close()
    }
    drawPath(bell, Color(0xFFE5B94E))
    drawPath(bell, Color(0xFFA67A1E), style = Stroke(1.5f * u))
    drawCircle(Color(0xFFC28E28), 3.2f * u, Offset(21f * u, 54f * u))
}

private fun DrawScope.drawPalaceLantern() {
    val u = size.width / 42f
    drawLine(Color(0xFFC79222), Offset(21f * u, 0f), Offset(21f * u, 18f * u), strokeWidth = 2f * u)
    drawRoundRect(Color(0xFFE5B85A), Offset(14f * u, 18f * u), Size(14f * u, 4.5f * u), CornerRadius(1.5f * u))
    drawOval(Color(0xFFD62828), Offset(7f * u, 22f * u), Size(28f * u, 34f * u))
    drawOval(Color(0xFFE5B85A), Offset(7f * u, 22f * u), Size(28f * u, 34f * u), style = Stroke(1.8f * u))
    val ribs = Path().apply {
        moveTo(21f * u, 22f * u); lineTo(21f * u, 56f * u)
        moveTo(13f * u, 24f * u); cubicTo(10f * u, 32f * u, 10f * u, 46f * u, 13f * u, 54f * u)
        moveTo(29f * u, 24f * u); cubicTo(32f * u, 32f * u, 32f * u, 46f * u, 29f * u, 54f * u)
    }
    drawPath(ribs, Color(0xB8F4C868), style = Stroke(1f * u))
    drawRoundRect(Color(0xFFE5B85A), Offset(14f * u, 55f * u), Size(14f * u, 4.5f * u), CornerRadius(1.5f * u))
    drawLine(Color(0xFFD62828), Offset(21f * u, 59.5f * u), Offset(21f * u, 82f * u), strokeWidth = 2f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFD62828), Offset(18f * u, 68f * u), Offset(16f * u, 83f * u), strokeWidth = 2f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFD62828), Offset(24f * u, 68f * u), Offset(26f * u, 83f * u), strokeWidth = 2f * u, cap = StrokeCap.Round)
    drawCircle(Color(0xFFF4C868), 2.6f * u, Offset(21f * u, 64f * u))
}

private fun DrawScope.drawRevolvingLantern() {
    val u = size.width / 42f
    drawLine(Color(0xFFB86B22), Offset(21f * u, 0f), Offset(21f * u, 16f * u), strokeWidth = 1.8f * u)
    val body = Path().apply {
        moveTo(13f * u, 18f * u); lineTo(29f * u, 18f * u); lineTo(33f * u, 24f * u)
        lineTo(33f * u, 48f * u); lineTo(29f * u, 54f * u); lineTo(13f * u, 54f * u)
        lineTo(9f * u, 48f * u); lineTo(9f * u, 24f * u); close()
    }
    drawPath(body, Color(0xFFFF9A3C))
    drawPath(body, Color(0xFF5C331A), style = Stroke(1.8f * u))
    drawLine(Color(0xBFFFE29E), Offset(15f * u, 18f * u), Offset(13f * u, 48f * u), strokeWidth = 1f * u)
    drawLine(Color(0xBFFFE29E), Offset(27f * u, 18f * u), Offset(29f * u, 48f * u), strokeWidth = 1f * u)
    drawRoundRect(Color(0xFFE0532C), Offset(18.5f * u, 54f * u), Size(5f * u, 22f * u), CornerRadius(1f * u))
    drawRoundRect(Color(0xFFF7BE4F), Offset(18.5f * u, 54f * u), Size(5f * u, 22f * u), CornerRadius(1f * u), style = Stroke(1f * u))
    drawLine(Color(0xFFD48914), Offset(21f * u, 76f * u), Offset(21f * u, 86f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
}

private fun DrawScope.drawWillowKite() {
    val u = size.width / 44f
    val twig = Path().apply {
        moveTo(26f * u, 0f)
        cubicTo(22f * u, 20f * u, 18f * u, 36f * u, 22f * u, 58f * u)
    }
    drawPath(twig, Color(0xFF2F9460), style = Stroke(1.8f * u, cap = StrokeCap.Round))
    rotate(-30f, pivot = Offset(18f * u, 18f * u)) {
        drawOval(Color(0xFF48B880), Offset(12f * u, 15.8f * u), Size(12f * u, 4.4f * u))
    }
    rotate(32f, pivot = Offset(26f * u, 28f * u)) {
        drawOval(Color(0xFF48B880), Offset(20f * u, 25.8f * u), Size(12f * u, 4.4f * u))
    }
    rotate(-24f, pivot = Offset(17f * u, 40f * u)) {
        drawOval(Color(0xFFEC8FA0), Offset(11.5f * u, 38f * u), Size(11f * u, 4f * u))
    }
    val kite = Path().apply {
        moveTo(22f * u, 56f * u); lineTo(33f * u, 67f * u)
        lineTo(22f * u, 80f * u); lineTo(11f * u, 67f * u); close()
    }
    drawPath(kite, Color(0xFFFAFDFB))
    drawPath(kite, Color(0xFF268265), style = Stroke(1.6f * u))
    drawLine(Color(0xFFD87082), Offset(22f * u, 56f * u), Offset(22f * u, 80f * u), strokeWidth = 1.1f * u)
    drawLine(Color(0xFFD87082), Offset(11f * u, 67f * u), Offset(33f * u, 67f * u), strokeWidth = 1.1f * u)
    val tail = Path().apply {
        moveTo(22f * u, 80f * u)
        cubicTo(22f * u, 86f * u, 18f * u, 88f * u, 20f * u, 93f * u)
    }
    drawPath(tail, Color(0xFF268265), style = Stroke(1.3f * u))
}

private fun DrawScope.drawZongziPendant() {
    val u = size.width / 44f
    drawLine(Color(0xFFD68516), Offset(22f * u, 0f), Offset(22f * u, 26f * u), strokeWidth = 2f * u)
    val zongzi = Path().apply {
        moveTo(22f * u, 24f * u)
        lineTo(37f * u, 50f * u)
        lineTo(7f * u, 50f * u)
        close()
    }
    drawPath(zongzi, Color(0xFF1F8E60))
    drawPath(zongzi, Color(0xFF10593B), style = Stroke(1.8f * u, join = StrokeJoin.Round))
    drawLine(Color(0xFFE5DEC9), Offset(22f * u, 24f * u), Offset(17f * u, 50f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFE5DEC9), Offset(14f * u, 38f * u), Offset(30f * u, 38f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFD9463A), Offset(22f * u, 50f * u), Offset(22f * u, 60f * u), strokeWidth = 2f * u)
    drawCircle(Color(0xFFD68516), 3f * u, Offset(22f * u, 54f * u))
    drawLine(Color(0xFFD9463A), Offset(22f * u, 60f * u), Offset(22f * u, 80f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFD9463A), Offset(18f * u, 62f * u), Offset(16f * u, 80f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFD9463A), Offset(26f * u, 62f * u), Offset(28f * u, 80f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
}

private fun DrawScope.drawLotusLantern() {
    val u = size.width / 42f
    drawLine(Color(0xFF8E7EE6), Offset(21f * u, 0f), Offset(21f * u, 18f * u), strokeWidth = 1.8f * u)
    val cap = Path().apply {
        moveTo(12f * u, 20f * u); lineTo(30f * u, 20f * u); lineTo(28f * u, 26f * u); lineTo(14f * u, 26f * u); close()
    }
    drawPath(cap, Color(0xFF5A48A0))
    val shade = Path().apply {
        moveTo(11f * u, 26f * u)
        cubicTo(11f * u, 38f * u, 15f * u, 50f * u, 21f * u, 52f * u)
        cubicTo(27f * u, 50f * u, 31f * u, 38f * u, 31f * u, 26f * u)
        close()
    }
    drawPath(shade, Color(0xEBF5AE4C))
    drawPath(shade, Color(0xFF5A48A0), style = Stroke(1.6f * u))
    drawLine(Color(0xFFFFF2C6), Offset(21f * u, 26f * u), Offset(21f * u, 52f * u), strokeWidth = 1.1f * u)
    drawCircle(Color(0xD9FFF3C8), 4.5f * u, Offset(21f * u, 39f * u))
    drawLine(Color(0xFF8E7EE6), Offset(21f * u, 52f * u), Offset(21f * u, 78f * u), strokeWidth = 1.7f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFF8E7EE6), Offset(18f * u, 58f * u), Offset(16f * u, 74f * u), strokeWidth = 1.7f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFF8E7EE6), Offset(24f * u, 58f * u), Offset(26f * u, 74f * u), strokeWidth = 1.7f * u, cap = StrokeCap.Round)
}

private fun DrawScope.drawMoonPendant() {
    val u = size.width / 44f
    drawLine(Color(0xFFC88914), Offset(22f * u, 0f), Offset(22f * u, 24f * u), strokeWidth = 1.8f * u)
    drawCircle(Color(0xFFF2B84B), 2.2f * u, Offset(15f * u, 18f * u))
    drawCircle(Color(0xFFF2B84B), 2f * u, Offset(29f * u, 14f * u))
    drawCircle(Color(0xFFF5C35C), 15f * u, Offset(22f * u, 40f * u))
    drawCircle(Color(0xFF945D08), 15f * u, Offset(22f * u, 40f * u), style = Stroke(1.8f * u))
    val mPath = Path().apply {
        moveTo(17f * u, 44f * u); lineTo(17f * u, 37f * u)
        lineTo(22f * u, 41.2f * u); lineTo(27f * u, 37f * u); lineTo(27f * u, 44f * u)
    }
    drawPath(mPath, Color(0xFF6E4406), style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(Color(0xFF6E4406), Offset(20f * u, 31f * u), Offset(20f * u, 34.5f * u), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFF6E4406), Offset(24f * u, 31f * u), Offset(24f * u, 34.5f * u), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFC88914), Offset(22f * u, 55f * u), Offset(22f * u, 79f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFC88914), Offset(19f * u, 60f * u), Offset(17.5f * u, 76f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawLine(Color(0xFFC88914), Offset(25f * u, 60f * u), Offset(26.5f * u, 76f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
}
