package xyz.liusui.maser.n2n.vpn

import android.content.Context

/** Written only by the main process. Network outages and permission denials aren't loader crashes. */
internal class PluginHealth(context: Context) {
    private val prefs = context.getSharedPreferences("vpn-plugin-health-v1", Context.MODE_PRIVATE)
    fun healthy(hash: String) = prefs.getBoolean("ok:$hash", false)
    fun quarantined(hash: String) = prefs.getInt("crashes:$hash", 0) >= 2
    fun success(hash: String) = prefs.edit().putBoolean("ok:$hash",true).remove("crashes:$hash").apply()
    fun failure(hash: String) = prefs.edit().putInt("crashes:$hash", prefs.getInt("crashes:$hash",0) + 1).apply()
}
