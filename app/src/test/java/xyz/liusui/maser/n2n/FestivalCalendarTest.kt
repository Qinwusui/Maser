package xyz.liusui.maser.n2n

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.liusui.maser.n2n.network.ThemeConfig
import xyz.liusui.maser.n2n.ui.theme.FestivalCalendar
import xyz.liusui.maser.n2n.ui.theme.LauncherIconManager
import xyz.liusui.maser.n2n.ui.theme.MaserSkin
import xyz.liusui.maser.n2n.ui.theme.SkinPreference

class FestivalCalendarTest {
    @Test fun detectsAllFestivalWindowsStrictlyWithinPlusMinusTwoDays() {
        val cases = listOf(
            MaserSkin.SPRING_FESTIVAL to "2025-01-29",
            MaserSkin.LANTERN_FESTIVAL to "2025-02-12",
            MaserSkin.QINGMING to "2025-04-04",
            MaserSkin.DRAGON_BOAT to "2025-05-31",
            MaserSkin.ZHONGYUAN to "2025-09-06",
            MaserSkin.MID_AUTUMN to "2025-10-06",
            MaserSkin.CHRISTMAS to "2025-12-25",
            MaserSkin.SPRING_FESTIVAL to "2026-02-17",
            MaserSkin.LANTERN_FESTIVAL to "2026-03-03",
            MaserSkin.QINGMING to "2026-04-05",
            MaserSkin.DRAGON_BOAT to "2026-06-19",
            MaserSkin.ZHONGYUAN to "2026-08-27",
            MaserSkin.MID_AUTUMN to "2026-09-25",
            MaserSkin.CHRISTMAS to "2026-12-25",
            MaserSkin.QINGMING to "2027-04-05",
            MaserSkin.QINGMING to "2028-04-04",
        )
        for ((skin, exact) in cases) {
            assertEquals(exact, FestivalCalendar.detectFestival(exact)?.exactDate)
            assertEquals(skin, FestivalCalendar.detectFestival(exact)?.skin)
            val start = FestivalCalendar.detectFestival(exact)!!.startDate
            val end = FestivalCalendar.detectFestival(exact)!!.endDate
            assertEquals(skin, FestivalCalendar.detectFestival(start)?.skin)
            assertEquals(skin, FestivalCalendar.detectFestival(end)?.skin)
        }
        assertEquals(null, FestivalCalendar.detectFestival("2026-10-15"))
        assertEquals(null, FestivalCalendar.detectFestival("2026-12-22"))
        assertEquals(MaserSkin.CHRISTMAS, FestivalCalendar.detectFestival("2026-12-23")?.skin)
        assertEquals(MaserSkin.CHRISTMAS, FestivalCalendar.detectFestival("2026-12-27")?.skin)
        assertEquals(null, FestivalCalendar.detectFestival("2026-12-28"))
    }

    @Test fun resolvesServerOverrideOfflineFallbackAndManualLock() {
        val force = ThemeConfig(overrideMode = "force", forcedTheme = "mid_autumn", activeTheme = "mid_autumn", beijingDate = "2026-12-26")
        assertEquals(MaserSkin.MID_AUTUMN, FestivalCalendar.resolveAutoSkin(force, "2026-12-26"))

        val off = ThemeConfig(overrideMode = "off", activeTheme = "default", beijingDate = "2026-12-26")
        assertEquals(MaserSkin.DEFAULT, FestivalCalendar.resolveAutoSkin(off, "2026-12-26"))

        val staleHolidayCache = ThemeConfig(
            overrideMode = "auto",
            activeTheme = "christmas",
            windowStart = "2026-12-23",
            windowEnd = "2026-12-27",
            beijingDate = "2026-12-25",
        )
        assertEquals(MaserSkin.CHRISTMAS, FestivalCalendar.resolveAutoSkin(staleHolidayCache, "2026-12-26"))
        assertEquals(MaserSkin.DEFAULT, FestivalCalendar.resolveAutoSkin(staleHolidayCache, "2026-12-28"))
        assertEquals(MaserSkin.SPRING_FESTIVAL, FestivalCalendar.resolveAutoSkin(staleHolidayCache, "2027-02-06"))

        assertEquals(MaserSkin.DEFAULT, FestivalCalendar.resolveAutoSkin(null, "2026-10-15"))
        assertEquals(MaserSkin.DRAGON_BOAT, FestivalCalendar.resolveAutoSkin(null, "2026-06-19"))

        assertEquals(
            MaserSkin.LANTERN_FESTIVAL,
            FestivalCalendar.resolveEffectiveSkin(SkinPreference.fromKey("lantern_festival"), MaserSkin.CHRISTMAS),
        )
        assertEquals(
            MaserSkin.CHRISTMAS,
            FestivalCalendar.resolveEffectiveSkin(SkinPreference.fromKey("auto"), MaserSkin.CHRISTMAS),
        )
    }

    @Test fun mapsEverySkinToUniqueValidLauncherAlias() {
        val aliases = MaserSkin.entries.map { LauncherIconManager.aliasClassName(it) }
        assertEquals(MaserSkin.entries.size, aliases.distinct().size)
        aliases.forEach { name ->
            assertEquals(true, name.startsWith("xyz.liusui.maser.n2n.ui.Launcher"))
            assertEquals(true, name.matches(Regex("^xyz\\.liusui\\.maser\\.n2n\\.ui\\.Launcher[A-Z][A-Za-z]+$")))
        }
    }
}
