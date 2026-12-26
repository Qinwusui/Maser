package xyz.liusui.maser.n2n

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.liusui.maser.n2n.ui.theme.MaserSkin
import xyz.liusui.maser.n2n.ui.theme.paletteFor
import xyz.liusui.maser.n2n.ui.theme.specFor
import kotlin.math.max
import kotlin.math.min

class AcrylicPaletteTest {
    private fun contrast(a: Float, b: Float): Float {
        val hi = max(a, b)
        val lo = min(a, b)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test fun allSixteenPalettesMaintainContrastAndMinimalDarkMode() {
        assertEquals(8, MaserSkin.entries.size)
        assertEquals(8, MaserSkin.entries.map { it.id }.toSet().size)
        for (skin in MaserSkin.entries) {
            for (dark in listOf(false, true)) {
                val p = paletteFor(skin, dark)
                val spec = specFor(skin, dark)
                assertTrue("${skin.id} dark=$dark text/canvas contrast too low", contrast(p.text.luminance(), p.canvas.luminance()) >= 4.5f)
                assertTrue("${skin.id} dark=$dark onAccent/accent contrast too low", contrast(p.onAccent.luminance(), p.accent.luminance()) >= 3.0f)
                assertTrue("${skin.id} dark=$dark heroStripColors missing", p.heroStripColors.isNotEmpty())
                if (dark) {
                    assertEquals("${skin.id} dark mode must stay flat without hard lips", 0.dp, spec.cardLipHeight)
                    assertEquals("${skin.id} dark mode buttons must stay flat", 0.dp, spec.buttonLipHeight)
                } else if (skin == MaserSkin.DEFAULT) {
                    assertTrue("default light mode keeps tactile lip", spec.cardLipHeight > 0.dp)
                    assertTrue("default light mode buttons keep tactile lip", spec.buttonLipHeight > 0.dp)
                } else {
                    assertEquals("${skin.id} light mode has no cartridge lip", 0.dp, spec.cardLipHeight)
                }
            }
        }
        assertEquals(5, paletteFor(MaserSkin.DRAGON_BOAT, false).fiveCordColors.size)
        assertEquals(5, paletteFor(MaserSkin.DRAGON_BOAT, true).fiveCordColors.size)
    }
}
