package com.aura.browser.feature.youtube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.browser.core.designsystem.component.HideBottomNavEffect
import com.aura.browser.core.designsystem.component.ImmersiveModeEffect
import com.aura.browser.core.designsystem.component.LocalImmersiveMode
import com.aura.browser.core.designsystem.theme.AuraColors
import com.aura.browser.feature.browser.engine.AuraGeckoEngineManager
import com.aura.browser.feature.browser.ui.BrowserDialogHost
import com.aura.browser.feature.browser.ui.GeckoSessionView
import com.aura.browser.feature.browser.ui.PipNowPlayingCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class YouTubeScreenViewModel @Inject constructor(
    val engineManager: AuraGeckoEngineManager,
) : ViewModel()

/**
 * The YouTube tab: YouTube's mobile site fills the whole window like an app. Aura's own bottom bar and any
 * header are hidden; a small floating button opens Aura's controls (back, home, reload, PiP, settings, exit).
 * Chrome also disappears in fullscreen video and Picture-in-Picture; pinch-zoom and brightness/volume swipes
 * work in fullscreen.
 */
@Composable
fun YouTubeScreen(
    onRequestPip: () -> Unit,
    onExit: () -> Unit,
    viewModel: YouTubeScreenViewModel = hiltViewModel(),
) {
    val engine = viewModel.engineManager
    val session by engine.youTubeSession.collectAsStateWithLifecycle()
    val state by engine.youTubeState.collectAsStateWithLifecycle()
    val webMedia by engine.webMedia.collectAsStateWithLifecycle()
    val webVideoSize by engine.webVideoSize.collectAsStateWithLifecycle()
    val immersive = LocalImmersiveMode.current
    var showSettings by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { engine.openYouTube() }

    HideBottomNavEffect(active = true)
    ImmersiveModeEffect(active = state.isFullScreen)

    BackHandler(enabled = state.isFullScreen || state.canGoBack) {
        if (state.isFullScreen) engine.exitYouTubeFullScreen() else engine.youTubeGoBack()
    }

    val hideChrome = state.isFullScreen || immersive.inPip

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        GeckoSessionView(
            session = session,
            gesturesEnabled = state.isFullScreen,
            modifier = Modifier.fillMaxSize(),
        )

        if (immersive.inPip && webMedia.isActive && webVideoSize == null) {
            // Audio-only playback: the PiP window shows what is playing instead of a blank page.
            PipNowPlayingCard(info = webMedia, modifier = Modifier.fillMaxSize())
        }

        if (!hideChrome) {
            AnimatedVisibility(visible = state.isLoading, modifier = Modifier.align(Alignment.TopCenter)) {
                LinearProgressIndicator(
                    progress = { (state.progress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = Color(0xFFFF0033),
                    trackColor = Color.Transparent,
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 84.dp),
            ) {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "YouTube controls", tint = Color.White)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Back") },
                        enabled = state.canGoBack,
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                        onClick = { menuOpen = false; engine.youTubeGoBack() },
                    )
                    DropdownMenuItem(
                        text = { Text("YouTube home") },
                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                        onClick = { menuOpen = false; engine.youTubeGoHome() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.isLoading) "Stop loading" else "Reload") },
                        leadingIcon = {
                            Icon(if (state.isLoading) Icons.Default.Close else Icons.Default.Refresh, contentDescription = null)
                        },
                        onClick = { menuOpen = false; engine.youTubeReload() },
                    )
                    DropdownMenuItem(
                        text = { Text("Picture-in-picture") },
                        leadingIcon = { Icon(Icons.Default.PictureInPictureAlt, contentDescription = null) },
                        onClick = { menuOpen = false; onRequestPip() },
                    )
                    DropdownMenuItem(
                        text = { Text("YouTube settings") },
                        leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        onClick = { menuOpen = false; showSettings = true },
                    )
                    DropdownMenuItem(
                        text = { Text("Back to Aura") },
                        leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null) },
                        onClick = { menuOpen = false; onExit() },
                    )
                }
            }
        }
    }

    if (showSettings) {
        Dialog(
            onDismissRequest = { showSettings = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = AuraColors.DeepBackground,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    YouTubeIntegrationScreen(
                        onOpenInBrowser = { url ->
                            engine.openYouTube(url)
                            showSettings = false
                        },
                        onRequestPip = {
                            showSettings = false
                            onRequestPip()
                        },
                    )
                    IconButton(
                        onClick = { showSettings = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(AuraColors.ElevatedBackground),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close settings", tint = AuraColors.TextPrimary)
                    }
                }
            }
        }
    }

    BrowserDialogHost(engine = engine)
}
