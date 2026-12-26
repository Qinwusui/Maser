package xyz.liusui.maser.n2n.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import xyz.liusui.maser.n2n.data.AppIconCache
import xyz.liusui.maser.n2n.network.RoomEventStream
import xyz.liusui.maser.n2n.ui.components.Label
import xyz.liusui.maser.n2n.ui.theme.LauncherIconManager
import xyz.liusui.maser.n2n.ui.theme.LocalMaserPalette
import xyz.liusui.maser.n2n.ui.theme.MaserScene
import xyz.liusui.maser.n2n.ui.theme.MaserSkin
import xyz.liusui.maser.n2n.ui.theme.MaserTheme

class MainActivity : ComponentActivity() {
    private var installingId: String? = null
    private var desiredIconSkin: MaserSkin? = null
    private var awaitingSystemFlow = false
    private val eventStream: RoomEventStream by lazy { get() }
    private val iconCache: AppIconCache by lazy { get() }
    private val model: MaserViewModel by lazy {
        ViewModelProvider(this, viewModelFactory {
            initializer {
                MaserViewModel(applicationContext, get(), get(), get(), get(), get(), get(), get())
            }
        })[MaserViewModel::class.java]
    }
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        awaitingSystemFlow = false
        if (result.resultCode == Activity.RESULT_OK) model.dispatch(IntentM.VpnGranted)
        else model.dispatch(IntentM.VpnDenied)
    }
    private val notification = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingSystemFlow = false
        askForVpn()
    }
    private val installer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        awaitingSystemFlow = false
        val id = installingId
        installingId = null
        if (id != null && result.resultCode == Activity.RESULT_FIRST_USER) model.dispatch(IntentM.InstallError(id))
    }
    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingSystemFlow = false
        if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) model.dispatch(IntentM.InstallUpdate)
    }
    private fun askForVpn() {
        val prompt = VpnService.prepare(this)
        if (prompt == null) model.dispatch(IntentM.VpnGranted)
        else {
            awaitingSystemFlow = true
            permission.launch(prompt)
        }
    }
    private fun handleInviteIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val token = when {
            data.scheme == "https" && data.host == xyz.liusui.maser.n2n.BuildConfig.INVITE_HOST && data.path?.startsWith("/invite/") == true ->
                data.path?.removePrefix("/invite/")?.substringBefore('/')
            data.scheme == "maser" && data.host == "invite" ->
                data.path?.removePrefix("/")?.substringBefore('/')
            else -> null
        }
        if (!token.isNullOrBlank()) model.dispatch(IntentM.ReceiveInvite(token))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        installingId = savedInstanceState?.getString("installer-artifact")
        handleInviteIntent(intent)
        enableEdgeToEdge()
        setContent {
            val s by model.state.collectAsStateWithLifecycle()
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(s.initialized, s.effectiveSkin) {
                if (s.initialized) desiredIconSkin = s.effectiveSkin
            }
            LaunchedEffect(model) {
                model.effects.collect { event ->
                    when (event) {
                        is EffectM.Message -> launch { snackbar.showSnackbar(event.text) }
                        is EffectM.Clipboard -> {
                            val clip = ClipData.newPlainText("Maser", event.value)
                            if (event.sensitive && Build.VERSION.SDK_INT >= 33) {
                                clip.description.extras = PersistableBundle().apply {
                                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                            getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                        }
                        EffectM.VpnPermission -> {
                            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                awaitingSystemFlow = true
                                notification.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else askForVpn()
                        }
                        is EffectM.LaunchApp -> {
                            val launch = packageManager.getLaunchIntentForPackage(event.packageName)
                            if (launch != null) startActivity(launch)
                            else launch { snackbar.showSnackbar("你需要安装对应应用才能启动该应用") }
                        }
                        is EffectM.Install -> try {
                            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                                awaitingSystemFlow = true
                                installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                            } else {
                                installingId = event.id
                                awaitingSystemFlow = true
                                installer.launch(event.intent)
                            }
                        } catch (_: RuntimeException) {
                            awaitingSystemFlow = false
                            installingId = null
                            model.dispatch(IntentM.InstallError(event.id))
                        }
                    }
                }
            }
            MaserTheme(s.appearance, s.effectiveSkin) {
                val lightBars = !LocalMaserPalette.current.dark
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }
                MaserScene {
                    CompositionLocalProvider(LocalAppIconCache provides iconCache) {
                        Box(Modifier.fillMaxSize()) {
                            if (s.initialized) MaserScreen(s, model::dispatch)
                            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Label("正在启动 Maser…") }
                            SnackbarHost(
                                snackbar,
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 86.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        eventStream.setForeground(true)
    }

    override fun onResume() {
        super.onResume()
        awaitingSystemFlow = false
    }

    override fun onStop() {
        eventStream.setForeground(false)
        if (!isChangingConfigurations && !awaitingSystemFlow) {
            desiredIconSkin?.let { LauncherIconManager.syncLauncherIcon(applicationContext, it) }
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("installer-artifact", installingId)
        super.onSaveInstanceState(outState)
    }
}
