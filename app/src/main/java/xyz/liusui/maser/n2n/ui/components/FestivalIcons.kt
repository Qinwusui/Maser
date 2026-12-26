package xyz.liusui.maser.n2n.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import xyz.liusui.maser.n2n.ui.Tab
import xyz.liusui.maser.n2n.ui.theme.MaserSkin

private val iconStroke = SolidColor(Color.Black)

private fun brandVec(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 32.dp, 32.dp, 32f, 32f).apply(block).build()

private fun tabVec(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

object FestivalIcons {
    fun brandMark(skin: MaserSkin): ImageVector = when (skin) {
        MaserSkin.DEFAULT -> brandDefault
        MaserSkin.CHRISTMAS -> brandChristmas
        MaserSkin.SPRING_FESTIVAL -> brandSpring
        MaserSkin.LANTERN_FESTIVAL -> brandLantern
        MaserSkin.QINGMING -> brandQingming
        MaserSkin.DRAGON_BOAT -> brandDragonBoat
        MaserSkin.ZHONGYUAN -> brandZhongyuan
        MaserSkin.MID_AUTUMN -> brandMidAutumn
    }

    internal fun tabIcon(skin: MaserSkin, tab: Tab): ImageVector = when (skin) {
        MaserSkin.DEFAULT -> when (tab) { Tab.ROOMS -> defRoom; Tab.GAMES -> defGame; Tab.SETTINGS -> defSet }
        MaserSkin.CHRISTMAS -> when (tab) { Tab.ROOMS -> xmasRoom; Tab.GAMES -> xmasGame; Tab.SETTINGS -> xmasSet }
        MaserSkin.SPRING_FESTIVAL -> when (tab) { Tab.ROOMS -> sprRoom; Tab.GAMES -> sprGame; Tab.SETTINGS -> sprSet }
        MaserSkin.LANTERN_FESTIVAL -> when (tab) { Tab.ROOMS -> lanRoom; Tab.GAMES -> lanGame; Tab.SETTINGS -> lanSet }
        MaserSkin.QINGMING -> when (tab) { Tab.ROOMS -> qmRoom; Tab.GAMES -> qmGame; Tab.SETTINGS -> qmSet }
        MaserSkin.DRAGON_BOAT -> when (tab) { Tab.ROOMS -> dbRoom; Tab.GAMES -> dbGame; Tab.SETTINGS -> dbSet }
        MaserSkin.ZHONGYUAN -> when (tab) { Tab.ROOMS -> zyRoom; Tab.GAMES -> zyGame; Tab.SETTINGS -> zySet }
        MaserSkin.MID_AUTUMN -> when (tab) { Tab.ROOMS -> maRoom; Tab.GAMES -> maGame; Tab.SETTINGS -> maSet }
    }

    // ===== 8 Bespoke Brand Marks (32×32) =====
    private val brandDefault by lazy {
        brandVec("BrandDefault") {
            path(stroke = iconStroke, strokeLineWidth = 2.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 23f); lineTo(6f, 9.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 8.4f, 8.3f)
                lineTo(16f, 14.5f); lineTo(23.6f, 8.3f)
                arcTo(1.5f, 1.5f, 0f, false, true, 26f, 9.5f)
                lineTo(26f, 23f)
            }
            path(fill = iconStroke) {
                moveTo(8.6f, 23f); arcTo(2.6f, 2.6f, 0f, true, true, 3.4f, 23f); arcTo(2.6f, 2.6f, 0f, true, true, 8.6f, 23f); close()
                moveTo(28.6f, 23f); arcTo(2.6f, 2.6f, 0f, true, true, 23.4f, 23f); arcTo(2.6f, 2.6f, 0f, true, true, 28.6f, 23f); close()
                moveTo(18.3f, 14.5f); arcTo(2.3f, 2.3f, 0f, true, true, 13.7f, 14.5f); arcTo(2.3f, 2.3f, 0f, true, true, 18.3f, 14.5f); close()
            }
        }
    }

    private val brandChristmas by lazy {
        brandVec("BrandChristmas") {
            path(fill = iconStroke) {
                moveTo(16f, 4f); lineTo(17.5f, 7.2f); lineTo(21f, 7.7f); lineTo(18.5f, 10.1f)
                lineTo(19.1f, 13.5f); lineTo(16f, 11.9f); lineTo(12.9f, 13.5f); lineTo(13.5f, 10.1f)
                lineTo(11f, 7.7f); lineTo(14.5f, 7.2f); close()
            }
            path(stroke = iconStroke, strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(8.5f, 24.5f); lineTo(16f, 13.5f); lineTo(23.5f, 24.5f)
                moveTo(6.5f, 25f); lineTo(6.5f, 16f); lineTo(16f, 22.5f); lineTo(25.5f, 16f); lineTo(25.5f, 25f)
            }
        }
    }

    private val brandSpring by lazy {
        brandVec("BrandSpring") {
            path(stroke = iconStroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(13.5f, 8f); lineTo(18.5f, 8f); arcTo(2.5f, 2.5f, 0f, false, true, 21f, 10.5f)
                lineTo(21f, 21.5f); arcTo(2.5f, 2.5f, 0f, false, true, 18.5f, 24f)
                lineTo(13.5f, 24f); arcTo(2.5f, 2.5f, 0f, false, true, 11f, 21.5f)
                lineTo(11f, 10.5f); arcTo(2.5f, 2.5f, 0f, false, true, 13.5f, 8f); close()
            }
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(16f, 3f); lineTo(16f, 8f)
                moveTo(11f, 13f); lineTo(21f, 13f)
                moveTo(11f, 19f); lineTo(21f, 19f)
                moveTo(23f, 5f); lineTo(26f, 3f)
                moveTo(25f, 10f); lineTo(28.5f, 10.4f)
                moveTo(8f, 6f); lineTo(5f, 4f)
                moveTo(7f, 11f); lineTo(3.5f, 11.4f)
            }
        }
    }

    private val brandLantern by lazy {
        brandVec("BrandLantern") {
            path(stroke = iconStroke, strokeLineWidth = 2.1f, strokeLineJoin = StrokeJoin.Round) {
                moveTo(16f, 4f); lineTo(25f, 9f); lineTo(25f, 19f); lineTo(16f, 24f); lineTo(7f, 19f); lineTo(7f, 9f); close()
            }
            path(stroke = iconStroke, strokeLineWidth = 2.3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(11f, 19f); lineTo(11f, 11.5f); lineTo(16f, 15.8f); lineTo(21f, 11.5f); lineTo(21f, 19f)
            }
            path(stroke = iconStroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(16f, 24f); lineTo(16f, 28f)
                moveTo(13.5f, 27.5f); lineTo(16f, 26.7f); lineTo(18.5f, 27.5f)
            }
        }
    }

    private val brandQingming by lazy {
        brandVec("BrandQingming") {
            path(stroke = iconStroke, strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 22f); lineTo(11f, 12f); lineTo(16f, 18.5f); lineTo(21f, 11f); lineTo(28f, 22f)
            }
            path(stroke = iconStroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 9.2f); curveTo(13.7f, 7.6f, 15.1f, 7.9f, 16f, 9.5f); curveTo(16.9f, 7.9f, 18.3f, 7.6f, 20f, 9.2f)
                moveTo(5f, 25.5f); lineTo(27f, 25.5f)
            }
        }
    }

    private val brandDragonBoat by lazy {
        brandVec("BrandDragonBoat") {
            path(stroke = iconStroke, strokeLineWidth = 2.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 18.5f); lineTo(6f, 10f); lineTo(16f, 16.5f); lineTo(26f, 10f); lineTo(26f, 18.5f)
            }
            path(stroke = iconStroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(4f, 22.5f); quadTo(8f, 20f, 12f, 22.5f); quadTo(16f, 25f, 20f, 22.5f); quadTo(24f, 20f, 28f, 22.5f)
                moveTo(23.5f, 7f); lineTo(26.3f, 8.4f)
            }
        }
    }

    private val brandZhongyuan by lazy {
        brandVec("BrandZhongyuan") {
            path(stroke = iconStroke, strokeLineWidth = 2.1f, strokeLineJoin = StrokeJoin.Round) {
                moveTo(16f, 7.5f)
                curveTo(18.2f, 10.5f, 19.2f, 13.3f, 19.2f, 15.7f)
                arcTo(3.2f, 3.2f, 0f, true, true, 12.8f, 15.7f)
                curveTo(12.8f, 13.3f, 13.8f, 10.5f, 16f, 7.5f); close()
                moveTo(6.5f, 18.5f)
                curveTo(10.5f, 17.9f, 13.5f, 19.7f, 16f, 22.7f)
                curveTo(18.5f, 19.7f, 21.5f, 17.9f, 25.5f, 18.5f)
                curveTo(23.7f, 22.5f, 20.3f, 24.5f, 16f, 24.5f)
                curveTo(11.7f, 24.5f, 8.3f, 22.5f, 6.5f, 18.5f); close()
            }
        }
    }

    private val brandMidAutumn by lazy {
        brandVec("BrandMidAutumn") {
            path(stroke = iconStroke, strokeLineWidth = 2.1f) {
                moveTo(26.5f, 16f); arcTo(10.5f, 10.5f, 0f, true, true, 5.5f, 16f); arcTo(10.5f, 10.5f, 0f, true, true, 26.5f, 16f); close()
            }
            path(stroke = iconStroke, strokeLineWidth = 2.3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9.5f, 20.5f); lineTo(9.5f, 12.5f); lineTo(16f, 17.5f); lineTo(22.5f, 12.5f); lineTo(22.5f, 20.5f)
            }
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(14.2f, 8.2f); lineTo(14.2f, 11.2f); moveTo(17.8f, 8.2f); lineTo(17.8f, 11.2f)
            }
        }
    }

    // ===== 24 Bespoke Bottom Navigation Tab Icons (24×24) =====
    private val defRoom by lazy {
        tabVec("DefRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.95f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
                moveTo(6f, 10f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 10f)
            }
        }
    }
    private val defGame by lazy {
        tabVec("DefGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.95f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 8f); lineTo(17.5f, 8f); arcTo(3.5f, 3.5f, 0f, false, true, 21f, 11.5f)
                lineTo(21f, 14f); arcTo(3f, 3f, 0f, false, true, 16f, 16.5f)
                lineTo(14f, 15f); lineTo(10f, 15f); lineTo(8f, 16.5f)
                arcTo(3f, 3f, 0f, false, true, 3f, 14f); lineTo(3f, 11.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 6.5f, 8f); close()
                moveTo(8f, 10.5f); lineTo(8f, 13.5f); moveTo(6.5f, 12f); lineTo(9.5f, 12f)
                moveTo(15.5f, 11.5f); lineTo(15.51f, 11.5f); moveTo(17.5f, 12.8f); lineTo(17.51f, 12.8f)
            }
        }
    }
    private val defSet by lazy {
        tabVec("DefSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.95f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f); arcTo(3f, 3f, 0f, true, true, 15f, 12f); close()
                moveTo(12f, 3f); lineTo(12f, 5.2f); moveTo(12f, 18.8f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(5.2f, 12f); moveTo(18.8f, 12f); lineTo(21f, 12f)
                moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f); moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f); moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
            }
        }
    }

    private val xmasRoom by lazy {
        tabVec("XmasRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3.5f, 11.5f); lineTo(12f, 4.5f); lineTo(20.5f, 11.5f)
                moveTo(6f, 10.5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 10.5f)
                moveTo(10f, 20f); lineTo(10f, 15.5f); arcTo(2f, 2f, 0f, false, true, 14f, 15.5f); lineTo(14f, 20f)
                moveTo(6.5f, 9.5f); quadTo(8f, 11.3f, 9.5f, 9.5f); quadTo(11f, 11.3f, 12.5f, 9.5f)
                quadTo(14f, 11.3f, 15.5f, 9.5f); quadTo(16.5f, 11.3f, 17.5f, 9.5f)
            }
        }
    }
    private val xmasGame by lazy {
        tabVec("XmasGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 9f); lineTo(20f, 9f); lineTo(20f, 13f); lineTo(4f, 13f); close()
                moveTo(6f, 13f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 13f)
                moveTo(12f, 9f); lineTo(12f, 20f)
                moveTo(12f, 9f); curveTo(10.2f, 9f, 8.2f, 8f, 8.2f, 6.4f); curveTo(8.2f, 5f, 10.2f, 5f, 12f, 9f)
                curveTo(13.8f, 5f, 15.8f, 5f, 15.8f, 6.4f); curveTo(15.8f, 8f, 13.8f, 9f, 12f, 9f)
            }
        }
    }
    private val xmasSet by lazy {
        tabVec("XmasSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18f, 16f); lineTo(18f, 11f); arcTo(6f, 6f, 0f, false, false, 6f, 11f)
                lineTo(6f, 16f); lineTo(4f, 18f); lineTo(20f, 18f); close()
                moveTo(10f, 20.5f); arcTo(2f, 2f, 0f, false, false, 14f, 20.5f)
                moveTo(12f, 3.5f); lineTo(12f, 5f)
            }
        }
    }

    private val sprRoom by lazy {
        tabVec("SprRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 8.5f); lineTo(21f, 8.5f); moveTo(5f, 5.5f); lineTo(19f, 5.5f)
                moveTo(7f, 8.5f); lineTo(7f, 20f); moveTo(17f, 8.5f); lineTo(17f, 20f)
                moveTo(14.7f, 13.5f); arcTo(2.7f, 2.2f, 0f, true, true, 9.3f, 13.5f); arcTo(2.7f, 2.2f, 0f, true, true, 14.7f, 13.5f); close()
                moveTo(12f, 15.7f); lineTo(12f, 18f)
            }
        }
    }
    private val sprGame by lazy {
        tabVec("SprGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10.5f, 6f); lineTo(13.5f, 6f); arcTo(2f, 2f, 0f, false, true, 15.5f, 8f)
                lineTo(15.5f, 16f); arcTo(2f, 2f, 0f, false, true, 13.5f, 18f)
                lineTo(10.5f, 18f); arcTo(2f, 2f, 0f, false, true, 8.5f, 16f)
                lineTo(8.5f, 8f); arcTo(2f, 2f, 0f, false, true, 10.5f, 6f); close()
                moveTo(12f, 3f); lineTo(12f, 6f); moveTo(8.5f, 10f); lineTo(15.5f, 10f); moveTo(8.5f, 14f); lineTo(15.5f, 14f)
                moveTo(15.5f, 4.5f); lineTo(17.5f, 3f); moveTo(17.5f, 7.5f); lineTo(19.5f, 7.7f); moveTo(6.5f, 5f); lineTo(4.5f, 3.8f)
            }
        }
    }
    private val sprSet by lazy {
        tabVec("SprSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4.5f); lineTo(18.5f, 11f); lineTo(12f, 17.5f); lineTo(5.5f, 11f); close()
                moveTo(9f, 8f); lineTo(15f, 14f); moveTo(15f, 8f); lineTo(9f, 14f)
                moveTo(12f, 17.5f); lineTo(12f, 21f); moveTo(10f, 20f); lineTo(12f, 19f); lineTo(14f, 20f)
            }
        }
    }

    private val lanRoom by lazy {
        tabVec("LanRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 10.5f); lineTo(12f, 4.5f); lineTo(20f, 10.5f)
                moveTo(6.5f, 10.5f); lineTo(6.5f, 19.5f); moveTo(17.5f, 10.5f); lineTo(17.5f, 19.5f); moveTo(4.5f, 19.5f); lineTo(19.5f, 19.5f)
                moveTo(14.2f, 14f); arcTo(2.2f, 2.2f, 0f, true, true, 9.8f, 14f); arcTo(2.2f, 2.2f, 0f, true, true, 14.2f, 14f); close()
            }
        }
    }
    private val lanGame by lazy {
        tabVec("LanGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4.5f, 12f); lineTo(19.5f, 12f); arcTo(7.5f, 7.5f, 0f, false, true, 4.5f, 12f); close()
                moveTo(11.5f, 9.5f); arcTo(2f, 2f, 0f, true, true, 7.5f, 9.5f); arcTo(2f, 2f, 0f, true, true, 11.5f, 9.5f); close()
                moveTo(16.5f, 9.5f); arcTo(2f, 2f, 0f, true, true, 12.5f, 9.5f); arcTo(2f, 2f, 0f, true, true, 16.5f, 9.5f); close()
                moveTo(13.8f, 6.8f); arcTo(1.8f, 1.8f, 0f, true, true, 10.2f, 6.8f); arcTo(1.8f, 1.8f, 0f, true, true, 13.8f, 6.8f); close()
                moveTo(8f, 19.5f); lineTo(16f, 19.5f)
            }
        }
    }
    private val lanSet by lazy {
        tabVec("LanSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9.5f, 4f); lineTo(14.5f, 4f); moveTo(9.5f, 16f); lineTo(14.5f, 16f)
                moveTo(12f, 16f); lineTo(12f, 21f); moveTo(10f, 19.5f); lineTo(12f, 20.5f); lineTo(14f, 19.5f)
                moveTo(17.5f, 10f); arcTo(5.5f, 6f, 0f, true, true, 6.5f, 10f); arcTo(5.5f, 6f, 0f, true, true, 17.5f, 10f); close()
                moveTo(12f, 4f); lineTo(12f, 16f)
            }
        }
    }

    private val qmRoom by lazy {
        tabVec("QmRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 11.5f); quadTo(7.5f, 10f, 12f, 5f); quadTo(16.5f, 10f, 21f, 11.5f)
                moveTo(6.5f, 11.5f); lineTo(6.5f, 19f); lineTo(17.5f, 19f); lineTo(17.5f, 11.5f)
                moveTo(10f, 19f); lineTo(10f, 15f); lineTo(14f, 15f); lineTo(14f, 19f)
            }
        }
    }
    private val qmGame by lazy {
        tabVec("QmGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3.5f); lineTo(18.5f, 10f); lineTo(12f, 16.5f); lineTo(5.5f, 10f); close()
                moveTo(12f, 3.5f); lineTo(12f, 16.5f); moveTo(5.5f, 10f); lineTo(18.5f, 10f)
                moveTo(12f, 16.5f); curveTo(12f, 18.5f, 10.2f, 18.7f, 10.5f, 20.5f)
            }
        }
    }
    private val qmSet by lazy {
        tabVec("QmSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 19f); curveTo(7f, 10f, 13f, 5.5f, 19.5f, 4.5f); curveTo(18.5f, 11f, 14f, 17f, 5f, 19f); close()
                moveTo(5f, 19f); lineTo(15f, 9f)
            }
        }
    }

    private val dbRoom by lazy {
        tabVec("DbRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 14.5f); lineTo(18.5f, 14.5f); lineTo(21f, 11f); lineTo(18.5f, 17.5f); lineTo(5.5f, 17.5f); close()
                moveTo(8.5f, 14.5f); lineTo(8.5f, 11f); moveTo(12.5f, 14.5f); lineTo(12.5f, 11f)
                moveTo(3f, 19.5f); quadTo(6f, 17.9f, 9f, 19.5f); quadTo(12f, 21.1f, 15f, 19.5f); quadTo(18f, 17.9f, 21f, 19.5f)
            }
        }
    }
    private val dbGame by lazy {
        tabVec("DbGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4.5f); lineTo(20f, 18f); lineTo(4f, 18f); close()
                moveTo(12f, 4.5f); lineTo(11f, 18f); moveTo(7.5f, 12.5f); lineTo(16.5f, 12.5f)
            }
        }
    }
    private val dbSet by lazy {
        tabVec("DbSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10f, 4f); lineTo(14f, 4f); lineTo(13f, 7f); lineTo(11f, 7f); close()
                moveTo(8f, 10f); arcTo(4f, 4f, 0f, false, true, 16f, 10f)
                lineTo(18f, 15.5f); arcTo(3f, 3f, 0f, false, true, 15f, 19f)
                lineTo(9f, 19f); arcTo(3f, 3f, 0f, false, true, 6f, 15.5f); close()
                moveTo(12f, 19f); lineTo(12f, 21.5f)
            }
        }
    }

    private val zyRoom by lazy {
        tabVec("ZyRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 16.5f); lineTo(21f, 16.5f)
                moveTo(5f, 16.5f); arcTo(7f, 7f, 0f, false, true, 19f, 16.5f)
                moveTo(7.5f, 16.5f); arcTo(4.5f, 4.5f, 0f, false, true, 16.5f, 16.5f)
                moveTo(4f, 19.8f); quadTo(8f, 18.6f, 12f, 19.8f); quadTo(16f, 21f, 20f, 19.8f)
            }
        }
    }
    private val zyGame by lazy {
        tabVec("ZyGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 5.5f); curveTo(14f, 8.3f, 14.8f, 10.5f, 14.8f, 12.3f)
                arcTo(2.8f, 2.8f, 0f, true, true, 9.2f, 12.3f)
                curveTo(9.2f, 10.5f, 10f, 8.3f, 12f, 5.5f); close()
                moveTo(4f, 14.5f); curveTo(7f, 14.2f, 9.6f, 15.4f, 12f, 17.5f)
                curveTo(14.4f, 15.4f, 17f, 14.2f, 20f, 14.5f)
                curveTo(18.6f, 17.7f, 15.6f, 19.3f, 12f, 19.3f)
                curveTo(8.4f, 19.3f, 5.4f, 17.7f, 4f, 14.5f); close()
            }
        }
    }
    private val zySet by lazy {
        tabVec("ZySet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18.5f, 14.5f); arcTo(7.2f, 7.2f, 0f, true, true, 9.5f, 5.5f)
                arcTo(5.8f, 5.8f, 0f, false, false, 18.5f, 14.5f); close()
                moveTo(16.5f, 6.2f); lineTo(16.5f, 8.6f); moveTo(15.3f, 7.4f); lineTo(17.7f, 7.4f)
            }
        }
    }

    private val maRoom by lazy {
        tabVec("MaRoom") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20.5f, 6.2f); arcTo(2.5f, 2.5f, 0f, true, true, 15.5f, 6.2f); arcTo(2.5f, 2.5f, 0f, true, true, 20.5f, 6.2f); close()
                moveTo(3.5f, 11.5f); lineTo(11f, 6f); lineTo(18.5f, 11.5f)
                moveTo(6f, 11.5f); lineTo(6f, 19f); lineTo(16f, 19f); lineTo(16f, 11.5f); moveTo(4f, 19f); lineTo(18f, 19f)
            }
        }
    }
    private val maGame by lazy {
        tabVec("MaGame") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.5f, 12f); arcTo(7.5f, 7.5f, 0f, true, true, 4.5f, 12f); arcTo(7.5f, 7.5f, 0f, true, true, 19.5f, 12f); close()
                moveTo(12f, 7.5f); lineTo(12f, 16.5f); moveTo(7.5f, 12f); lineTo(16.5f, 12f)
                moveTo(14.8f, 12f); arcTo(2.8f, 2.8f, 0f, true, true, 9.2f, 12f); arcTo(2.8f, 2.8f, 0f, true, true, 14.8f, 12f); close()
            }
        }
    }
    private val maSet by lazy {
        tabVec("MaSet") {
            path(stroke = iconStroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 19f); lineTo(18.5f, 5.5f)
            }
            path(fill = iconStroke) {
                moveTo(12.9f, 9.5f); arcTo(1.4f, 1.4f, 0f, true, true, 10.1f, 9.5f); arcTo(1.4f, 1.4f, 0f, true, true, 12.9f, 9.5f); close()
                moveTo(16.4f, 12.8f); arcTo(1.4f, 1.4f, 0f, true, true, 13.6f, 12.8f); arcTo(1.4f, 1.4f, 0f, true, true, 16.4f, 12.8f); close()
                moveTo(16.7f, 7.5f); arcTo(1.2f, 1.2f, 0f, true, true, 14.3f, 7.5f); arcTo(1.2f, 1.2f, 0f, true, true, 16.7f, 7.5f); close()
                moveTo(9.7f, 13.5f); arcTo(1.2f, 1.2f, 0f, true, true, 7.3f, 13.5f); arcTo(1.2f, 1.2f, 0f, true, true, 9.7f, 13.5f); close()
            }
        }
    }
}
