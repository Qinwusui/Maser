package xyz.liusui.maser.n2n

import android.app.Application
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.work.Configuration
import androidx.work.WorkerParameters
import kotlinx.coroutines.*
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.core.context.startKoin
import org.koin.dsl.module
import xyz.liusui.maser.n2n.vpn.VpnStateController
import xyz.liusui.maser.n2n.vpn.StopReason
import xyz.liusui.maser.n2n.vpn.TunnelLifecycleHook
import xyz.liusui.maser.n2n.data.*
import xyz.liusui.maser.n2n.network.*
import xyz.liusui.maser.n2n.update.*

class App : Application(), Configuration.Provider {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(KoinWorkerFactory()).build()

    override fun onCreate() {
        super.onCreate()
        val process = if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
            else java.io.File("/proc/self/cmdline").readText().substringBefore('\u0000')
        if (process != packageName) return
        val app = this
        startKoin {
            androidContext(app)
            modules(module {
                single { Preferences(app) }
                single {
                    Room.databaseBuilder<MaserDatabase>(app, "maser-v2.db")
                        .setDriver(BundledSQLiteDriver())
                        .setQueryCoroutineContext(Dispatchers.IO)
                        .fallbackToDestructiveMigration(dropAllTables = true)
                        .build()
                }
                single { get<MaserDatabase>().cache() }
                single { Api() }
                single { xyz.liusui.maser.n2n.vpn.PluginManager(app, get(), get()) }
                single { AppIconCache(app, get()) }
                single { AuthRepository(get(), get()) }
                single { ConfigRepository(get(), get(), get()) }
                single { RoomRepository(get(), get(), get()) }
                single { RoomEventStream(get()) }
                single { PatchVerifier() }
                single { UpdateRepository(get(), get()) }
                single { UpdateTelemetry(get(), get(), app) }
                single { UpdateEngine(app, get(), get(), get(), get()) }
                worker<ConfigSyncWorker> { (params: WorkerParameters) -> ConfigSyncWorker(app, params, get()) }
                worker<UpdateCheckWorker> { (params: WorkerParameters) -> UpdateCheckWorker(app, params, get()) }
                worker<TelemetryUploadWorker> { (params: WorkerParameters) -> TelemetryUploadWorker(app, params, get(), get()) }
            })
        }

        // Hook VPN user disconnect / revoke / task removal to leave or disband the room reliably.
        VpnStateController.lifecycleHook = object : TunnelLifecycleHook {
            override fun onUserTerminated(roomCode: String, reason: StopReason) {
                if (roomCode.isBlank()) return
                scope.launch {
                    withTimeoutOrNull(6_000L) {
                        try {
                            val auth = get<AuthRepository>()
                            val rooms = get<RoomRepository>()
                            val session = auth.currentSession() ?: return@withTimeoutOrNull
                            val status = rooms.status(roomCode)
                            if (status.closed || !status.isMember) return@withTimeoutOrNull
                            if (status.isOwner) {
                                rooms.delete(roomCode)
                                Log.d("MaserVpn", "owner room closed on $reason")
                            } else {
                                rooms.leave(roomCode)
                                Log.d("MaserVpn", "member left room on $reason")
                            }
                            runCatching { session.user.id }
                        } catch (e: Exception) {
                            Log.w("MaserVpn", "room cleanup on $reason failed: ${e.javaClass.simpleName}")
                        }
                    }
                }
            }
        }

        scope.launch {
            Workers.schedule(app)
            runCatching { get<UpdateEngine>().reportInstalledApk() }
        }
    }
}
