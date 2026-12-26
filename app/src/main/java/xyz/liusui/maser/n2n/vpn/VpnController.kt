package xyz.liusui.maser.n2n.vpn

import android.content.*
import android.os.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

fun matchedProxyApps(configured: List<String>, installed: (String) -> Boolean): List<String> =
    configured.asSequence().filter { it.isNotBlank() && it != "*" }.distinct().filter(installed).toList()

enum class VpnPhase(val label: String) { IDLE("未连接"), CONNECTING("正在连接"), CONNECTED("已连接"), RECONNECTING("正在重连"), STOPPING("正在断开"), FAILED("连接失败") }
enum class StopReason { USER_NOTIFICATION, REVOKED, TASK_REMOVED, PROGRAMMATIC, FAILED }
interface TunnelLifecycleHook { fun onUserTerminated(roomCode: String, reason: StopReason) }
data class VpnConnectionState(val phase: VpnPhase = VpnPhase.IDLE, val room: String = "", val roomCode: String = "", val ip: String? = null, val error: String? = null, val engine: String = "")
internal class VpnRequest(val room: String, val code: String, val asset: EngineAsset, val config: String, val packages: List<String>)
internal const val START = 1
internal const val STOP = 2
internal const val STATUS = 3
internal const val END = 4
internal const val CONTROL = "xyz.liusui.maser.vpn.CONTROL"
internal const val STOP_USER = "xyz.liusui.maser.vpn.DISCONNECT"

/** Only the UI process has this proxy. One binding and one callback channel per session. */
internal object VpnStateController {
    private val mutable = MutableStateFlow(VpnConnectionState())
    val state = mutable.asStateFlow()
    var lifecycleHook: TunnelLifecycleHook? = null
    private var current: Link? = null
    private val main = Handler(Looper.getMainLooper())

    fun connect(context: Context, request: VpnRequest) {
        check(Looper.myLooper() == Looper.getMainLooper() && current == null)
        val app = context.applicationContext
        val link = Link(app,request)
        current = link
        mutable.value = VpnConnectionState(VpnPhase.CONNECTING, request.room, request.code, engine = request.asset.engineId)
        try {
            val service = Intent(app, MaserVpnService::class.java)
            check(app.bindService(Intent(service).setAction(CONTROL), link, Context.BIND_AUTO_CREATE))
            ContextCompat.startForegroundService(app, service)
            main.postDelayed({ if (current === link && link.remote == null) link.finish("联机服务启动超时") }, 10_000)
        } catch (e: Exception) { link.finish("无法启动联机服务"); throw e }
    }

    fun disconnect() {
        val link = current ?: return
        if (state.value.phase == VpnPhase.STOPPING) return
        mutable.value = mutable.value.copy(phase = VpnPhase.STOPPING)
        link.stop()
    }

    private class Link(val app: Context, var request: VpnRequest?) : ServiceConnection {
        private val digest = requireNotNull(request).asset.sha256
        private val health = PluginHealth(app)
        private var loaded = false
        var remote: Messenger? = null
        private var terminal: Bundle? = null
        private val reply = Messenger(Handler(Looper.getMainLooper()) { msg ->
            if (current !== this || msg.sendingUid != Process.myUid()) return@Handler true
            val data = msg.data
            when (msg.what) {
                STATUS -> if (mutable.value.phase != VpnPhase.STOPPING) {
                    val phase = VpnPhase.valueOf(data.getString("phase")!!)
                    if (phase == VpnPhase.CONNECTED && !loaded) {
                        loaded = true
                        health.success(digest)
                    }
                    mutable.value = mutable.value.copy(phase = phase, ip = data.getString("ip"))
                }
                END -> {
                    terminal = data
                    mutable.value = mutable.value.copy(phase = VpnPhase.STOPPING)
                    // Do not load a second native version until the old process has exited.
                    remote?.let { peer -> runCatching { peer.send(Message.obtain(null, END)) } }
                }
            }
            true
        })
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            if (current !== this) return
            val req = request ?: return finish("服务意外重启")
            request = null
            remote = Messenger(binder)
            val msg = Message.obtain(null, START).apply {
                replyTo = reply
                data = Bundle().apply {
                    putString("room",req.room); putString("code",req.code)
                    putString("asset",Json.encodeToString(req.asset)); putString("config",req.config)
                    putStringArrayList("packages",ArrayList(req.packages))
                }
            }
            try {
                if (mutable.value.phase == VpnPhase.STOPPING) stop() else remote!!.send(msg)
            } catch (_: RemoteException) { finish("服务连接已断开") }
        }
        fun stop() {
            try { remote?.send(Message.obtain(null, STOP).apply { replyTo = reply }) }
            catch (_: RemoteException) { finish(null) }
        }
        override fun onServiceDisconnected(name: ComponentName) {
            val data = terminal
            val interrupted = data == null && mutable.value.phase != VpnPhase.STOPPING
            if (current === this && !loaded && (interrupted || data?.getBoolean("loadFailure") == true)) health.failure(digest)
            finish(if (interrupted) "联机进程意外退出，请重试" else data?.getString("error"))
        }
        override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)
        override fun onNullBinding(name: ComponentName) = finish("联机服务不可用")
        fun finish(error: String?) {
            if (current !== this) return
            current = null
            val code = mutable.value.roomCode
            val reason = terminal?.getString("reason")?.let(StopReason::valueOf)
            request = null; remote = null
            runCatching { app.unbindService(this) }
            mutable.value = if (error == null) VpnConnectionState()
                else mutable.value.copy(phase = VpnPhase.FAILED, ip = null, error = error)
            if (reason == StopReason.REVOKED || reason == StopReason.USER_NOTIFICATION || reason == StopReason.TASK_REMOVED) {
                lifecycleHook?.onUserTerminated(code,reason)
            }
        }
    }
}
