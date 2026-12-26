package xyz.liusui.maser.n2n.vpn

import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.serialization.json.Json
import xyz.liusui.maser.n2n.BuildConfig
import xyz.liusui.maser.vpn.VpnEngine
import xyz.liusui.maser.vpn.VpnHost
import java.util.concurrent.Executors

/** Private :vpn process. Its lifetime is the native library unload boundary. */
class MaserVpnService : VpnService() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var reply: Messenger? = null
    private var engine: VpnEngine? = null // worker thread only
    private var title = "虚拟局域网"
    private var phase = VpnPhase.CONNECTING
    @Volatile private var stopping = false
    private var ended = false
    private var started = false
    @Volatile private var loadFailure = false
    private var wasConnected = false
    private val commands = Messenger(Handler(Looper.getMainLooper()) { msg ->
        if (msg.sendingUid != Process.myUid()) return@Handler true
        when (msg.what) {
            START -> if (!started && !stopping) {
                started = true
                reply = msg.replyTo
                try {
                    reply!!.binder.linkToDeath({ main.post { stopTunnel(StopReason.PROGRAMMATIC) } }, 0)
                    val data = msg.data
                    title = requireNotNull(data.getString("room"))
                    val asset = Json.decodeFromString<EngineAsset>(requireNotNull(data.getString("asset")))
                    val probe = BuildConfig.DEBUG && data.getBoolean("probe")
                    val config = requireNotNull(data.getString("config"))
                    val packages = requireNotNull(data.getStringArrayList("packages"))
                    require(packages.isNotEmpty())
                    publish(VpnPhase.CONNECTING)
                    worker.execute {
                        try {
                            if (!stopping) {
                                loadFailure = true
                                engine = PluginStore(this).load(asset,codeCacheDir)
                                loadFailure = false
                            }
                            if (!stopping && probe) {
                                main.post { if (!stopping) publish(VpnPhase.CONNECTED, "probe:${asset.engineId}:${asset.version}:${Process.myPid()}") }
                            } else if (!stopping) engine!!.start(Host(packages),config)
                        } catch (e: Throwable) {
                            android.util.Log.e("MaserVpn", "engine_start: ${e.javaClass.simpleName}")
                            main.post { stopTunnel(StopReason.FAILED, "联机插件初始化失败，请检查版本和网络") }
                        }
                    }
                } catch (_: Exception) { stopTunnel(StopReason.FAILED, "联机请求无效") }
            }
            STOP -> { if (reply == null) reply = msg.replyTo; stopTunnel(StopReason.PROGRAMMATIC) }
            END -> if (ended) exitProcess()
        }
        true
    })
    override fun onBind(intent: Intent): IBinder? = if (intent.action == CONTROL) commands.binder else super.onBind(intent)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP_USER) { stopTunnel(StopReason.USER_NOTIFICATION); return START_NOT_STICKY }
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "虚拟局域网", NotificationManager.IMPORTANCE_LOW))
        try {
            ServiceCompat.startForeground(this, ID, notification(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: RuntimeException) { stopTunnel(StopReason.FAILED,"无法启动前台服务") }
        main.postDelayed({ if (!wasConnected) stopTunnel(StopReason.FAILED,"联机超时，请重试") }, 35_000)
        return START_NOT_STICKY
    }
    private inner class Host(private val packages: List<String>) : VpnHost {
        override fun protect(fd: Int) = !stopping && this@MaserVpnService.protect(fd)
        override fun establish(address: String, prefix: Int, mtu: Int, routes: Array<String>): Int {
            if (stopping) return -1
            return try {
                require(prefix in 1..32 && mtu in 576..1500 && routes.isNotEmpty())
                val builder = Builder().setSession(title).setMtu(mtu).addAddress(address,prefix)
                routes.forEach { route ->
                    val bits = route.substringAfter('/').toInt()
                    require(bits in 1..32)
                    builder.addRoute(route.substringBefore('/'),bits)
                }
                var count = 0
                for (pkg in packages.distinct()) {
                    if (pkg.isBlank() || pkg == "*" || pkg == packageName) continue
                    try { builder.addAllowedApplication(pkg); count++ } catch (_: PackageManager.NameNotFoundException) { }
                }
                if (count == 0 || stopping) return -1
                builder.establish()?.detachFd() ?: -1
            } catch (_: Exception) { -1 }
        }
        override fun connected(address: String) { main.post { if (!stopping) publish(VpnPhase.CONNECTED,address) } }
        override fun reconnecting() { main.post { if (!stopping) publish(VpnPhase.RECONNECTING) } }
        override fun failed(code: String) { main.post { stopTunnel(StopReason.FAILED,"联机失败，请检查网络或重新加入房间") } }
    }
    private fun publish(next: VpnPhase, address: String? = null) {
        phase = next
        if (next == VpnPhase.CONNECTED) wasConnected = true
        runCatching { reply?.send(Message.obtain(null,STATUS).apply { data = Bundle().apply { putString("phase",next.name);putString("ip",address) } }) }
        if (Build.VERSION.SDK_INT < 26 || getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL) != null)
            getSystemService(NotificationManager::class.java).notify(ID,notification())
    }
    private fun notification(): Notification {
        val disconnect = PendingIntent.getService(this,0,Intent(this,javaClass).setAction(STOP_USER),PendingIntent.FLAG_IMMUTABLE)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this,1,it,PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title).setContentText(phase.label).setContentIntent(open).setOnlyAlertOnce(true)
            .setOngoing(true).addAction(0,"断开",disconnect).build()
    }
    private fun stopTunnel(reason: StopReason, error: String? = null) {
        if (stopping) return
        stopping = true
        publish(VpnPhase.STOPPING)
        main.postDelayed({ exitProcess() }, 8_000) // native stop may be blocked in DNS
        worker.execute {
            runCatching { engine?.stop() }; engine = null
            main.post {
                ended = true
                ServiceCompat.stopForeground(this,ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                runCatching { reply?.send(Message.obtain(null, END).apply {
                    data = Bundle().apply { putString("reason",reason.name); putString("error",error); putBoolean("loadFailure",loadFailure) }
                }) }
                main.postDelayed({ exitProcess() }, 500)
            }
        }
    }
    private fun exitProcess() { android.os.Process.killProcess(android.os.Process.myPid()) }
    override fun onRevoke() { main.post { stopTunnel(StopReason.REVOKED,"VPN 授权已撤销") } }
    override fun onTaskRemoved(rootIntent: Intent?) = stopTunnel(StopReason.TASK_REMOVED)
    override fun onDestroy() { stopTunnel(StopReason.PROGRAMMATIC); super.onDestroy() }
    private companion object { const val ID = 3101; const val CHANNEL = "maser-vpn" }
}
