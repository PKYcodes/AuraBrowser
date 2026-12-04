package com.aura.browser

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import com.aura.browser.core.datastore.AuraPreferencesDataSource
import com.aura.browser.core.designsystem.component.ImmersiveModeState
import com.aura.browser.core.designsystem.component.LocalImmersiveMode
import com.aura.browser.core.designsystem.theme.AuraBrowserTheme
import com.aura.browser.core.designsystem.theme.AuraColors
import com.aura.browser.feature.browser.engine.AuraGeckoEngineManager
import com.aura.browser.feature.pip.AuraPipController
import com.aura.browser.intent.YouTubeIntentResolver
import com.aura.browser.navigation.AuraNavHost
import com.aura.browser.navigation.openBrowser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var pipController: AuraPipController

    @Inject
    lateinit var geckoEngineManager: AuraGeckoEngineManager

    @Inject
    lateinit var youTubeIntentResolver: YouTubeIntentResolver

    @Inject
    lateinit var preferencesDataSource: AuraPreferencesDataSource

    private data class IncomingLink(val url: String, val isYouTube: Boolean)

    private var incomingLink by mutableStateOf<IncomingLink?>(null)
    private var autoPipEnabled by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pipController.registerActionReceiver()
        pipController.playPauseHandler = geckoEngineManager::toggleWebMedia
        pipController.previousHandler = geckoEngineManager::webPreviousTrack
        pipController.nextHandler = geckoEngineManager::webNextTrack

        if (savedInstanceState == null) incomingLink = extractIncomingLink(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                preferencesDataSource.userSettings
                    .map { it.autoEnterPipOnBackground }
                    .collect { autoPipEnabled = it }
            }
        }

        setContent {
            AuraBrowserTheme {
                val navController = rememberNavController()
                val immersive = remember { ImmersiveModeState() }
                val inPipMode by pipController.isInPipMode.collectAsStateWithLifecycle()
                val browserState by geckoEngineManager.sessionState.collectAsStateWithLifecycle()
                val webMedia by geckoEngineManager.webMedia.collectAsStateWithLifecycle()
                val webVideoSize by geckoEngineManager.webVideoSize.collectAsStateWithLifecycle()

                LaunchedEffect(incomingLink) {
                    incomingLink?.let { link ->
                        geckoEngineManager.openSite(link.url)
                        navController.openBrowser()
                        incomingLink = null
                    }
                }

                SideEffect { immersive.inPip = inPipMode }

                LaunchedEffect(immersive.enabled) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (immersive.enabled) {
                        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }

                val webVideoPlaying = browserState.isFullScreenMedia && webMedia.isPlaying
                LaunchedEffect(webVideoPlaying, webVideoSize, autoPipEnabled) {
                    val width = webVideoSize?.first ?: 16
                    val height = webVideoSize?.second ?: 9
                    pipController.updateParams(
                        activity = this@MainActivity,
                        width = width,
                        height = height,
                        isPlaying = webVideoPlaying,
                        autoEnter = autoPipEnabled && webVideoPlaying,
                    )
                }

                DisposableEffect(webVideoPlaying) {
                    if (webVideoPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                }

                CompositionLocalProvider(LocalImmersiveMode provides immersive) {
                    Scaffold(containerColor = AuraColors.DeepBackground) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AuraColors.DeepBackground)
                                .padding(if (immersive.enabled) PaddingValues(0.dp) else innerPadding),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                AuraNavHost(
                                    navController = navController,
                                    onOpenUrl = geckoEngineManager::loadInputOrUrl,
                                    onOpenSite = geckoEngineManager::openSite,
                                    onRequestPip = ::requestPipFromUi,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun requestPipFromUi() {
        val web = geckoEngineManager.webMedia.value
        if (!web.isPlaying) {
            Toast.makeText(this, "Start a video first, then enter Picture-in-Picture", Toast.LENGTH_SHORT).show()
            return
        }
        val webSize = geckoEngineManager.webVideoSize.value
        val width = webSize?.first ?: 16
        val height = webSize?.second ?: 9

        lifecycleScope.launch {
            if (webSize != null && geckoEngineManager.setWebPipLayout(true)) {
                delay(250)
            }
            val entered = pipController.enterPipNow(
                activity = this@MainActivity,
                width = width,
                height = height,
                isPlaying = true,
            )
            if (!entered) {
                geckoEngineManager.setWebPipLayout(false)
                Toast.makeText(this@MainActivity, "Picture-in-Picture isn’t available on this device", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingLink(intent)?.let { incomingLink = it }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || !autoPipEnabled) return
        val webFullScreen = geckoEngineManager.sessionState.value.isFullScreenMedia
        val webVideo = webFullScreen && geckoEngineManager.webMedia.value.isPlaying
        if (webVideo) {
            val webSize = geckoEngineManager.webVideoSize.value
            pipController.enterPipNow(
                activity = this,
                width = webSize?.first ?: 16,
                height = webSize?.second ?: 9,
                isPlaying = true,
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipController.onPictureInPictureModeChanged(isInPictureInPictureMode)
        if (!isInPictureInPictureMode) geckoEngineManager.setWebPipLayout(false)
    }

    override fun onStop() {
        geckoEngineManager.persistSessionStates()
        super.onStop()
    }

    override fun onDestroy() {
        pipController.playPauseHandler = null
        pipController.previousHandler = null
        pipController.nextHandler = null
        pipController.unregisterActionReceiver()
        if (isFinishing) geckoEngineManager.onAppExit()
        super.onDestroy()
    }

    private fun extractIncomingLink(intent: Intent?): IncomingLink? {
        if (intent == null) return null
        val raw = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }?.takeIf { it.isNotBlank() } ?: return null

        val youTube = youTubeIntentResolver.extractAndNormalize(raw)
        return if (youTube != null) {
            IncomingLink(youTube.canonicalHttpsUrl, isYouTube = youTube.isYouTubeUrl)
        } else {
            IncomingLink(raw, isYouTube = false)
        }
    }
}
