package xyz.liusui.maser.n2n.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object LauncherIconManager {
    private const val PACKAGE_PREFIX = "xyz.liusui.maser.n2n.ui."

    fun aliasClassName(skin: MaserSkin): String = when (skin) {
        MaserSkin.DEFAULT -> "${PACKAGE_PREFIX}LauncherDefault"
        MaserSkin.CHRISTMAS -> "${PACKAGE_PREFIX}LauncherChristmas"
        MaserSkin.SPRING_FESTIVAL -> "${PACKAGE_PREFIX}LauncherSpringFestival"
        MaserSkin.LANTERN_FESTIVAL -> "${PACKAGE_PREFIX}LauncherLanternFestival"
        MaserSkin.QINGMING -> "${PACKAGE_PREFIX}LauncherQingming"
        MaserSkin.DRAGON_BOAT -> "${PACKAGE_PREFIX}LauncherDragonBoat"
        MaserSkin.ZHONGYUAN -> "${PACKAGE_PREFIX}LauncherZhongyuan"
        MaserSkin.MID_AUTUMN -> "${PACKAGE_PREFIX}LauncherMidAutumn"
    }

    private fun componentFor(context: Context, skin: MaserSkin): ComponentName =
        ComponentName(context.packageName, aliasClassName(skin))

    private fun isEffectivelyEnabled(pm: PackageManager, component: ComponentName, skin: MaserSkin): Boolean =
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> skin == MaserSkin.DEFAULT
            else -> false
        }

    fun isAliasActive(context: Context, skin: MaserSkin): Boolean = runCatching {
        val pm = context.packageManager
        MaserSkin.entries.all { entry ->
            val enabled = isEffectivelyEnabled(pm, componentFor(context, entry), entry)
            if (entry == skin) enabled else !enabled
        }
    }.getOrDefault(false)

    fun syncLauncherIcon(context: Context, target: MaserSkin): Boolean = runCatching {
        if (isAliasActive(context, target)) return false
        val pm = context.packageManager
        val flags = PackageManager.DONT_KILL_APP
        // Enable target first so the launcher never observes zero active icons.
        pm.setComponentEnabledSetting(
            componentFor(context, target),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            flags,
        )
        MaserSkin.entries.forEach { entry ->
            if (entry != target) {
                pm.setComponentEnabledSetting(
                    componentFor(context, entry),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    flags,
                )
            }
        }
        true
    }.getOrDefault(false)
}
