package xyz.liusui.maser.n2n.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun strokeIcon(name: String, block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

private val stroke = SolidColor(Color.Black)

object MaserIcons {
    val Add: ImageVector by lazy {
        strokeIcon("Add") {
            path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }
    val KeyJoin: ImageVector by lazy {
        strokeIcon("KeyJoin") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 4f); lineTo(19f, 4f); lineTo(19f, 20f); lineTo(15f, 20f)
                moveTo(5f, 12f); lineTo(14f, 12f)
                moveTo(10.5f, 8.5f); lineTo(14f, 12f); lineTo(10.5f, 15.5f)
            }
        }
    }
    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 17.6f, 6.2f)
                moveTo(19f, 3.5f); lineTo(19f, 7.2f); lineTo(15.2f, 7.2f)
            }
        }
    }
    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 20f); lineTo(9f, 20f); close()
                moveTo(5f, 15f); lineTo(5f, 4f); lineTo(16f, 4f)
            }
        }
    }
    val Join: ImageVector by lazy {
        strokeIcon("Join") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 5f); lineTo(18f, 12f); lineTo(7f, 19f); close()
            }
        }
    }
    val Connected: ImageVector by lazy {
        strokeIcon("Connected") {
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
            }
        }
    }
    val Leave: ImageVector by lazy {
        strokeIcon("Leave") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10f, 4f); lineTo(5f, 4f); lineTo(5f, 20f); lineTo(10f, 20f)
                moveTo(10f, 12f); lineTo(20f, 12f)
                moveTo(16.5f, 8.5f); lineTo(20f, 12f); lineTo(16.5f, 15.5f)
            }
        }
    }
    val Stop: ImageVector by lazy {
        strokeIcon("Stop") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 7f); lineTo(17f, 17f)
                moveTo(17f, 7f); lineTo(7f, 17f)
            }
        }
    }
    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
                moveTo(8.5f, 11f); lineTo(8.5f, 8f); arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8f); lineTo(15.5f, 11f)
            }
        }
    }
    val RoomTab: ImageVector by lazy {
        strokeIcon("RoomTab") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
                moveTo(6f, 10f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 10f)
            }
        }
    }
    val GameTab: ImageVector by lazy {
        strokeIcon("GameTab") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 8f); lineTo(17.5f, 8f); arcTo(3.5f, 3.5f, 0f, false, true, 21f, 11.5f)
                lineTo(21f, 14f); arcTo(3f, 3f, 0f, false, true, 16f, 16.5f)
                lineTo(14f, 15f); lineTo(10f, 15f); lineTo(8f, 16.5f)
                arcTo(3f, 3f, 0f, false, true, 3f, 14f); lineTo(3f, 11.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 6.5f, 8f); close()
                moveTo(8f, 10.5f); lineTo(8f, 13.5f); moveTo(6.5f, 12f); lineTo(9.5f, 12f)
                moveTo(15.5f, 11.5f); lineTo(15.5f, 11.51f); moveTo(17.5f, 12.8f); lineTo(17.5f, 12.81f)
            }
        }
    }
    val SettingsTab: ImageVector by lazy {
        strokeIcon("SettingsTab") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 11.99f, 9f); close()
                moveTo(12f, 3f); lineTo(12f, 5.2f); moveTo(12f, 18.8f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(5.2f, 12f); moveTo(18.8f, 12f); lineTo(21f, 12f)
                moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f); moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f); moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
            }
        }
    }
    val Kick: ImageVector by lazy {
        strokeIcon("Kick") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10f, 11f); arcTo(3.5f, 3.5f, 0f, true, true, 9.99f, 11f); close()
                moveTo(3.5f, 19f); arcTo(6.5f, 5f, 0f, false, true, 15.5f, 19f)
                moveTo(16.5f, 9.5f); lineTo(21f, 14f); moveTo(21f, 9.5f); lineTo(16.5f, 14f)
            }
        }
    }
    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }
    val Chevron: ImageVector by lazy {
        strokeIcon("Chevron") {
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }
    val Spark: ImageVector by lazy {
        strokeIcon("Spark") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(14.4f, 9.2f); lineTo(21f, 12f)
                lineTo(14.4f, 14.8f); lineTo(12f, 21f); lineTo(9.6f, 14.8f)
                lineTo(3f, 12f); lineTo(9.6f, 9.2f); close()
            }
        }
    }
}
