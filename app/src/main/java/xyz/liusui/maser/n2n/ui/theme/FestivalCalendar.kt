package xyz.liusui.maser.n2n.ui.theme

import xyz.liusui.maser.n2n.network.ThemeConfig
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.floor

data class FestivalWindow(
    val skin: MaserSkin,
    val exactDate: String,
    val startDate: String,
    val endDate: String,
)

object FestivalCalendar {
    private val beijingTz: TimeZone = TimeZone.getTimeZone("GMT+08:00")

    private data class LunarDates(
        val springFestival: String,
        val lanternFestival: String,
        val dragonBoat: String,
        val zhongyuan: String,
        val midAutumn: String,
    )

    // Authoritative non-leap Chinese lunar festival dates verified against ICU Calendar(identifier: .chinese).
    private val lunarTable = mapOf(
        2024 to LunarDates("2024-02-10", "2024-02-24", "2024-06-10", "2024-08-18", "2024-09-17"),
        2025 to LunarDates("2025-01-29", "2025-02-12", "2025-05-31", "2025-09-06", "2025-10-06"),
        2026 to LunarDates("2026-02-17", "2026-03-03", "2026-06-19", "2026-08-27", "2026-09-25"),
        2027 to LunarDates("2027-02-06", "2027-02-20", "2027-06-09", "2027-08-16", "2027-09-15"),
        2028 to LunarDates("2028-01-26", "2028-02-09", "2028-05-28", "2028-09-03", "2028-10-03"),
        2029 to LunarDates("2029-02-13", "2029-02-27", "2029-06-16", "2029-08-24", "2029-09-22"),
        2030 to LunarDates("2030-02-03", "2030-02-17", "2030-06-05", "2030-08-13", "2030-09-12"),
        2031 to LunarDates("2031-01-23", "2031-02-06", "2031-06-24", "2031-09-01", "2031-10-01"),
        2032 to LunarDates("2032-02-11", "2032-02-25", "2032-06-12", "2032-08-20", "2032-09-19"),
        2033 to LunarDates("2033-01-31", "2033-02-14", "2033-06-01", "2033-08-09", "2033-09-08"),
        2034 to LunarDates("2034-02-19", "2034-03-05", "2034-06-20", "2034-08-28", "2034-09-27"),
        2035 to LunarDates("2035-02-08", "2035-02-22", "2035-06-10", "2035-08-18", "2035-09-16"),
        2036 to LunarDates("2036-01-28", "2036-02-11", "2036-05-30", "2036-09-05", "2036-10-04"),
        2037 to LunarDates("2037-02-15", "2037-03-01", "2037-06-18", "2037-08-25", "2037-09-24"),
        2038 to LunarDates("2038-02-04", "2038-02-18", "2038-06-07", "2038-08-15", "2038-09-13"),
        2039 to LunarDates("2039-01-24", "2039-02-07", "2039-05-27", "2039-09-03", "2039-10-02"),
        2040 to LunarDates("2040-02-12", "2040-02-26", "2040-06-14", "2040-08-22", "2040-09-20"),
        2041 to LunarDates("2041-02-01", "2041-02-15", "2041-06-03", "2041-08-11", "2041-09-10"),
        2042 to LunarDates("2042-01-22", "2042-02-05", "2042-06-22", "2042-08-30", "2042-09-28"),
        2043 to LunarDates("2043-02-10", "2043-02-24", "2043-06-11", "2043-08-19", "2043-09-17"),
        2044 to LunarDates("2044-01-30", "2044-02-13", "2044-05-31", "2044-08-08", "2044-10-05"),
        2045 to LunarDates("2045-02-17", "2045-03-03", "2045-06-19", "2045-08-27", "2045-09-25"),
    )

    fun todayBeijingDate(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = GregorianCalendar(beijingTz).apply { timeInMillis = nowMillis }
        return formatIso(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    private fun formatIso(y: Int, m: Int, d: Int): String =
        "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"

    private fun addDays(iso: String, delta: Int): String {
        val parts = iso.split("-")
        if (parts.size != 3) return iso
        val cal = GregorianCalendar(beijingTz).apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 12, 0, 0)
            add(Calendar.DAY_OF_YEAR, delta)
        }
        return formatIso(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    private fun qingmingDate(year: Int): String = if (year in 2000..2099) {
        val yy = year % 100
        val day = floor(yy * 0.2422 + 4.81).toInt() - yy / 4
        formatIso(year, 4, day)
    } else {
        formatIso(year, 4, 5)
    }

    private fun window(skin: MaserSkin, exact: String) = FestivalWindow(
        skin = skin,
        exactDate = exact,
        startDate = addDays(exact, -2),
        endDate = addDays(exact, 2),
    )

    private fun windowsForYear(year: Int): List<FestivalWindow> = buildList {
        lunarTable[year]?.let { l ->
            add(window(MaserSkin.SPRING_FESTIVAL, l.springFestival))
            add(window(MaserSkin.LANTERN_FESTIVAL, l.lanternFestival))
            add(window(MaserSkin.DRAGON_BOAT, l.dragonBoat))
            add(window(MaserSkin.ZHONGYUAN, l.zhongyuan))
            add(window(MaserSkin.MID_AUTUMN, l.midAutumn))
        }
        add(window(MaserSkin.QINGMING, qingmingDate(year)))
        add(window(MaserSkin.CHRISTMAS, formatIso(year, 12, 25)))
    }

    fun detectFestival(isoDate: String): FestivalWindow? {
        val year = isoDate.take(4).toIntOrNull() ?: return null
        for (y in (year - 1)..(year + 1)) {
            for (w in windowsForYear(y)) {
                if (isoDate in w.startDate..w.endDate) return w
            }
        }
        return null
    }

    fun resolveAutoSkin(serverTheme: ThemeConfig?, todayBeijing: String): MaserSkin {
        if (serverTheme != null) {
            when (serverTheme.overrideMode) {
                "force" -> return MaserSkin.fromId(serverTheme.forcedTheme)
                    ?: MaserSkin.fromId(serverTheme.activeTheme)
                    ?: MaserSkin.DEFAULT
                "off" -> return MaserSkin.DEFAULT
                else -> {
                    if (serverTheme.beijingDate == todayBeijing) {
                        return MaserSkin.fromId(serverTheme.activeTheme) ?: MaserSkin.DEFAULT
                    }
                    if (serverTheme.windowStart.isNotEmpty() &&
                        serverTheme.windowEnd.isNotEmpty() &&
                        todayBeijing in serverTheme.windowStart..serverTheme.windowEnd
                    ) {
                        return MaserSkin.fromId(serverTheme.activeTheme) ?: MaserSkin.DEFAULT
                    }
                }
            }
        }
        return detectFestival(todayBeijing)?.skin ?: MaserSkin.DEFAULT
    }

    fun resolveEffectiveSkin(skinPref: SkinPreference, autoSkin: MaserSkin): MaserSkin =
        skinPref.lockedSkin ?: autoSkin
}
