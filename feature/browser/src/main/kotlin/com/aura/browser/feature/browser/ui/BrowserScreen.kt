package com.aura.browser.feature.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.browser.core.database.dao.BookmarkDao
import com.aura.browser.core.database.entity.BookmarkEntity
import com.aura.browser.core.designsystem.component.GlassCard
import com.aura.browser.core.designsystem.component.GlassPillButton
import com.aura.browser.core.designsystem.component.ImmersiveModeEffect
import com.aura.browser.core.designsystem.component.LocalImmersiveMode
import com.aura.browser.core.designsystem.theme.AuraColors
import com.aura.browser.core.network.download.DownloadEvent
import com.aura.browser.feature.browser.engine.AuraGeckoEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BrowserViewModel @Inject constructor(
    val engineManager: AuraGeckoEngineManager,
    private val bookmarkDao: BookmarkDao,
) : ViewModel() {

    val sessionState = engineManager.sessionState

    val openTabCount: StateFlow<Int> = engineManager.tabs
        .map { it.size.coerceAtLeast(1) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val isCurrentUrlBookmarked: StateFlow<Boolean> = sessionState
        .map { it.currentUrl }
        .flatMapLatest { bookmarkDao.observeIsBookmarked(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        // Idempotent: restores tabs on first call, no-op afterwards.
        engineManager.ensureDefaultTabAndLoad()
    }

    fun submitOmniboxInput(input: String) {
        engineManager.loadInputOrUrl(input)
    }

    fun toggleBookmark() {
        val state = sessionState.value
        viewModelScope.launch {
            if (isCurrentUrlBookmarked.value) {
                bookmarkDao.deleteBookmarkByUrl(state.currentUrl)
            } else {
                bookmarkDao.insertBookmark(
                    BookmarkEntity(
                        title = state.pageTitle.ifBlank { state.currentUrl },
                        url = state.currentUrl,
                    )
                )
            }
        }
    }
}

@Composable
fun BrowserScreen(
    onExit: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onRequestPip: () -> Unit,
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val engine = viewModel.engineManager
    val context = LocalContext.current
    val state by viewModel.sessionState.collectAsStateWithLifecycle()
    val tabCount by viewModel.openTabCount.collectAsStateWithLifecycle()
    val isBookmarked by viewModel.isCurrentUrlBookmarked.collectAsStateWithLifecycle()
    val activeSession by engine.activeGeckoSession.collectAsStateWithLifecycle()
    val findState by engine.findState.collectAsStateWithLifecycle()
    val webMedia by engine.webMedia.collectAsStateWithLifecycle()
    val webVideoSize by engine.webVideoSize.collectAsStateWithLifecycle()

    var addressInput by remember(state.currentUrl) { mutableStateOf(state.currentUrl) }
    var findVisible by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }

    val immersive = LocalImmersiveMode.current
    val hideChrome = state.isFullScreenMedia || immersive.inPip
    ImmersiveModeEffect(active = state.isFullScreenMedia)

    BackHandler(enabled = state.isFullScreenMedia || findVisible || state.canGoBack) {
        when {
            state.isFullScreenMedia -> engine.exitFullScreen()
            findVisible -> {
                findVisible = false
                engine.clearFindInPage()
            }
            else -> engine.goBack()
        }
    }

    LaunchedEffect(Unit) {
        engine.downloadEvents.collect { event ->
            snackbarHost.currentSnackbarData?.dismiss()
            when (event) {
                is DownloadEvent.Started ->
                    snackbarHost.showSnackbar("Downloading ${event.fileName}", duration = SnackbarDuration.Short)
                is DownloadEvent.Completed -> {
                    val result = snackbarHost.showSnackbar(
                        message = "Saved ${event.fileName}",
                        actionLabel = "View",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) onOpenDownloads()
                }
                is DownloadEvent.Failed ->
                    snackbarHost.showSnackbar("Download failed: ${event.reason}", duration = SnackbarDuration.Long)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
    ) {
        if (!hideChrome) {
            SiteTopBar(
                title = siteLabel(state.currentUrl),
                isPrivate = state.isPrivate,
                isLoading = state.isLoading,
                progress = state.progress,
                isBookmarked = isBookmarked,
                isDesktopMode = state.isDesktopMode,
                isWebMediaPlaying = state.isWebMediaPlaying,
                tabCount = tabCount,
                onBack = { if (state.canGoBack) engine.goBack() else onExit() },
                onSwipe = engine::switchRelativeTab,
                onReload = engine::reloadOrStop,
                onFind = { findVisible = true },
                onToggleDesktop = engine::toggleDesktopSiteMode,
                onSavePdf = engine::savePageAsPdf,
                onShare = { shareText(context, state.currentUrl) },
                onPip = onRequestPip,
                onToggleBookmark = viewModel::toggleBookmark,
                onOpenTabs = onOpenTabs,
                onOpenDownloads = onOpenDownloads,
                onOpenExtensions = onOpenExtensions,
                onOpenPrivacy = onOpenPrivacy,
                onHome = onExit,
                onOpenLink = engine::loadInputOrUrl,
            )

            if (findVisible) {
                FindBar(
                    query = findQuery,
                    found = findState.found,
                    current = findState.current,
                    total = findState.total,
                    onQueryChange = {
                        findQuery = it
                        engine.findInPage(it)
                    },
                    onNext = { engine.findInPage(findQuery) },
                    onPrevious = { engine.findInPage(findQuery, backwards = true) },
                    onClose = {
                        findVisible = false
                        engine.clearFindInPage()
                    },
                )
            }

            state.securityNotice?.let { notice ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    borderColor = AuraColors.DangerRed,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = AuraColors.DangerRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodyMedium.copy(color = AuraColors.TextPrimary),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            GeckoSessionView(
                session = activeSession,
                gesturesEnabled = state.isFullScreenMedia,
                modifier = Modifier.fillMaxSize(),
                onVideoZoom = engine::setVideoZoom,
            )
            if (immersive.inPip && webMedia.isActive && webVideoSize == null) {
                PipNowPlayingCard(info = webMedia, modifier = Modifier.fillMaxSize())
            }
            SnackbarHost(hostState = snackbarHost, modifier = Modifier.align(Alignment.BottomCenter))
        }

    }

    BrowserDialogHost(engine = engine)
}

@Composable
private fun SiteTopBar(
    title: String,
    isPrivate: Boolean,
    isLoading: Boolean,
    progress: Int,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isWebMediaPlaying: Boolean,
    tabCount: Int,
    onBack: () -> Unit,
    onSwipe: (Int) -> Unit,
    onReload: () -> Unit,
    onFind: () -> Unit,
    onToggleDesktop: () -> Unit,
    onSavePdf: () -> Unit,
    onShare: () -> Unit,
    onPip: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onHome: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var openLinkDialog by remember { mutableStateOf(false) }
    var linkText by remember { mutableStateOf("") }
    if (openLinkDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { openLinkDialog = false },
            title = { Text("Open link or search") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    singleLine = true,
                    placeholder = { Text("Search or type a link") },
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    openLinkDialog = false
                    if (linkText.isNotBlank()) onOpenLink(linkText.trim())
                }) { Text("Go") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { openLinkDialog = false }) { Text("Cancel") }
            },
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AuraColors.GlassSurfaceTranslucent),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = AuraColors.TextPrimary,
                )
            }

            // Site name. Swipe left/right on it to move between the sites you have open.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { _, delta -> total += delta },
                            onDragEnd = {
                                if (total < -80f) onSwipe(1) else if (total > 80f) onSwipe(-1)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = if (isPrivate) AuraColors.PrivatePurple else AuraColors.TextPrimary,
                    ),
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = AuraColors.TextPrimary)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Open link / search") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        onClick = { menuOpen = false; linkText = ""; openLinkDialog = true },
                    )
                    DropdownMenuItem(
                        text = { Text("Reload") },
                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                        onClick = { menuOpen = false; onReload() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isBookmarked) "Remove bookmark" else "Add bookmark") },
                        leadingIcon = {
                            Icon(
                                if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = null,
                            )
                        },
                        onClick = { menuOpen = false; onToggleBookmark() },
                    )
                    DropdownMenuItem(
                        text = { Text("Find in page") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        onClick = { menuOpen = false; onFind() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isDesktopMode) "Request mobile site" else "Request desktop site") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.DesktopWindows,
                                contentDescription = null,
                                tint = if (isDesktopMode) AuraColors.PrimaryAccent else AuraColors.TextSecondary,
                            )
                        },
                        onClick = { menuOpen = false; onToggleDesktop() },
                    )
                    DropdownMenuItem(
                        text = { Text("Save page as PDF") },
                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                        onClick = { menuOpen = false; onSavePdf() },
                    )
                    DropdownMenuItem(
                        text = { Text("Share page") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = { menuOpen = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text("Picture-in-picture") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (isWebMediaPlaying) AuraColors.PrimaryAccent else AuraColors.TextSecondary,
                            )
                        },
                        onClick = { menuOpen = false; onPip() },
                    )
                    DropdownMenuItem(
                        text = { Text("Open sites ($tabCount)") },
                        leadingIcon = { Icon(Icons.Default.Tab, contentDescription = null) },
                        onClick = { menuOpen = false; onOpenTabs() },
                    )
                    DropdownMenuItem(
                        text = { Text("Downloads") },
                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                        onClick = { menuOpen = false; onOpenDownloads() },
                    )
                    DropdownMenuItem(
                        text = { Text("Extensions") },
                        leadingIcon = { Icon(Icons.Default.Extension, contentDescription = null) },
                        onClick = { menuOpen = false; onOpenExtensions() },
                    )
                    DropdownMenuItem(
                        text = { Text("Privacy shield") },
                        leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null) },
                        onClick = { menuOpen = false; onOpenPrivacy() },
                    )
                    DropdownMenuItem(
                        text = { Text("Home") },
                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                        onClick = { menuOpen = false; onHome() },
                    )
                }
            }
        }

        AnimatedVisibility(visible = isLoading) {
            LinearProgressIndicator(
                progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = AuraColors.PrimaryAccent,
                trackColor = AuraColors.ElevatedBackground,
            )
        }
    }
}

@Composable
private fun FindBar(
    query: String,
    found: Boolean,
    current: Int,
    total: Int,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AuraColors.ElevatedBackground)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = AuraColors.TextPrimary),
            cursorBrush = SolidColor(AuraColors.PrimaryAccent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() }),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = when {
                query.isBlank() -> ""
                !found -> "No matches"
                else -> "$current/$total"
            },
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (query.isNotBlank() && !found) AuraColors.WarningAmber else AuraColors.TextSecondary,
            ),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(onClick = onPrevious) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = AuraColors.TextPrimary) }
        IconButton(onClick = onNext) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = AuraColors.TextPrimary) }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close find bar", tint = AuraColors.TextPrimary) }
    }
}
