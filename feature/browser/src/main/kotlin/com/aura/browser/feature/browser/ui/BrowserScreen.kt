package com.aura.browser.feature.browser.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.browser.core.database.crypto.AuraPasswordCrypto
import com.aura.browser.core.database.dao.BookmarkDao
import com.aura.browser.core.database.dao.PasswordDao
import com.aura.browser.core.database.entity.BookmarkEntity
import com.aura.browser.core.database.entity.SavedPasswordEntity
import com.aura.browser.core.datastore.AuraPreferencesDataSource
import com.aura.browser.core.datastore.AuraUserSettings
import com.aura.browser.core.designsystem.component.GlassCard
import com.aura.browser.core.designsystem.component.GlassPillButton
import com.aura.browser.core.designsystem.component.ImmersiveModeEffect
import com.aura.browser.core.designsystem.component.LocalImmersiveMode
import com.aura.browser.core.designsystem.theme.AuraColors
import com.aura.browser.core.network.download.DownloadEvent
import com.aura.browser.feature.browser.engine.AuraGeckoEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BrowserViewModel @Inject constructor(
    val engineManager: AuraGeckoEngineManager,
    private val bookmarkDao: BookmarkDao,
    private val passwordDao: PasswordDao,
    private val passwordCrypto: AuraPasswordCrypto,
    private val preferencesDataSource: AuraPreferencesDataSource,
) : ViewModel() {

    val sessionState = engineManager.sessionState

    val settings: StateFlow<AuraUserSettings> = preferencesDataSource.userSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuraUserSettings())

    val openTabCount: StateFlow<Int> = engineManager.tabs
        .map { it.size.coerceAtLeast(1) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val isCurrentUrlBookmarked: StateFlow<Boolean> = sessionState
        .map { it.currentUrl }
        .flatMapLatest { bookmarkDao.observeIsBookmarked(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _matchingPasswords = MutableStateFlow<List<SavedPasswordEntity>>(emptyList())
    val matchingPasswords: StateFlow<List<SavedPasswordEntity>> = _matchingPasswords.asStateFlow()

    init {
        engineManager.ensureDefaultTabAndLoad()
    }

    fun toggleFullScreenAppMode() {
        viewModelScope.launch {
            preferencesDataSource.setFullScreenAppMode(!settings.value.fullScreenAppMode)
        }
    }

    fun refreshMatchingPasswords(url: String) {
        val host = (Uri.parse(url).host ?: "").removePrefix("www.").removePrefix("m.")
        viewModelScope.launch {
            _matchingPasswords.value = if (host.isBlank()) emptyList() else passwordDao.findByHost(host)
        }
    }

    fun autofillCredential(entry: SavedPasswordEntity): Boolean {
        val plain = passwordCrypto.decrypt(entry.encryptedPassword)
        return engineManager.fillCredentialsOnActivePage(entry.username, plain)
    }

    fun saveCredentialForCurrentSite(username: String, plainPassword: String) {
        val url = sessionState.value.currentUrl
        val host = (Uri.parse(url).host ?: "").removePrefix("www.").removePrefix("m.")
        if (host.isBlank() || username.isBlank() || plainPassword.isBlank()) return
        val enc = passwordCrypto.encrypt(plainPassword)
        if (enc.isEmpty()) return
        viewModelScope.launch {
            passwordDao.upsertPassword(
                SavedPasswordEntity(
                    siteName = siteLabel(url),
                    origin = host,
                    username = username.trim(),
                    encryptedPassword = enc,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            refreshMatchingPasswords(url)
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    onExit: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPasswords: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestPip: () -> Unit,
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val engine = viewModel.engineManager
    val context = LocalContext.current
    val state by viewModel.sessionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabCount by viewModel.openTabCount.collectAsStateWithLifecycle()
    val isBookmarked by viewModel.isCurrentUrlBookmarked.collectAsStateWithLifecycle()
    val matchingPasswords by viewModel.matchingPasswords.collectAsStateWithLifecycle()
    val activeSession by engine.activeGeckoSession.collectAsStateWithLifecycle()
    val findState by engine.findState.collectAsStateWithLifecycle()
    val webMedia by engine.webMedia.collectAsStateWithLifecycle()
    val webVideoSize by engine.webVideoSize.collectAsStateWithLifecycle()

    var findVisible by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var showCommandSheet by remember { mutableStateOf(false) }
    var showAutofillDialog by remember { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }

    val immersive = LocalImmersiveMode.current
    val fullScreenApp = settings.fullScreenAppMode
    val hideChrome = state.isFullScreenMedia || immersive.inPip || fullScreenApp
    ImmersiveModeEffect(active = state.isFullScreenMedia || fullScreenApp)

    BackHandler(enabled = showCommandSheet || state.isFullScreenMedia || findVisible || state.canGoBack) {
        when {
            showCommandSheet -> showCommandSheet = false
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

    // 1-Tap Autofill & Quick Save Password Dialog
    if (showAutofillDialog) {
        var newUser by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAutofillDialog = false },
            title = { Text("Passwords for ${siteLabel(state.currentUrl)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (matchingPasswords.isNotEmpty()) {
                        Text("Tap a saved login to autofill:", style = MaterialTheme.typography.labelMedium)
                        matchingPasswords.forEach { entry ->
                            GlassCard(
                                onClick = {
                                    val filled = viewModel.autofillCredential(entry)
                                    showAutofillDialog = false
                                    Toast.makeText(
                                        context,
                                        if (filled) "Autofilled ${entry.username}" else "Open the login form first, then tap Autofill",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            ) {
                                Text(entry.username, style = MaterialTheme.typography.titleMedium)
                                Text(entry.origin, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    } else {
                        Text("No saved login for this site yet.", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Save new login for this site:", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(value = newUser, onValueChange = { newUser = it }, singleLine = true, label = { Text("Gmail / Username") })
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        singleLine = true,
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newUser.isNotBlank() && newPass.isNotBlank()) {
                        viewModel.saveCredentialForCurrentSite(newUser, newPass)
                        Toast.makeText(context, "Saved to Vault", Toast.LENGTH_SHORT).show()
                    }
                    showAutofillDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAutofillDialog = false; onOpenPasswords() }) { Text("Open Vault") }
            },
        )
    }

    // Glass Quick Command Sheet (replaces cramped top bar in Full-Screen App Mode)
    if (showCommandSheet) {
        var urlDraft by remember(state.currentUrl) { mutableStateOf(state.currentUrl) }
        ModalBottomSheet(
            onDismissRequest = { showCommandSheet = false },
            containerColor = AuraColors.ElevatedBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Tappable Omnibox with HTTPS lock
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuraColors.GlassSurface)
                        .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (state.isSecureHttps) AuraColors.SecureGreen else AuraColors.WarningAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = AuraColors.TextPrimary),
                        cursorBrush = SolidColor(AuraColors.PrimaryAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                showCommandSheet = false
                                if (urlDraft.isNotBlank()) engine.loadInputOrUrl(urlDraft.trim())
                            },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        showCommandSheet = false
                        if (urlDraft.isNotBlank()) engine.loadInputOrUrl(urlDraft.trim())
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "Go", tint = AuraColors.PrimaryAccent)
                    }
                }

                // Core Nav Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SheetActionIcon("Home", Icons.Default.Home) { showCommandSheet = false; onExit() }
                    SheetActionIcon("Back", Icons.AutoMirrored.Filled.ArrowBack, enabled = state.canGoBack) {
                        showCommandSheet = false; engine.goBack()
                    }
                    SheetActionIcon("Forward", Icons.AutoMirrored.Filled.ArrowForward, enabled = state.canGoForward) {
                        showCommandSheet = false; engine.goForward()
                    }
                    SheetActionIcon("Reload", Icons.Default.Refresh) { showCommandSheet = false; engine.reloadOrStop() }
                    SheetActionIcon("Apps ($tabCount)", Icons.Default.Tab) { showCommandSheet = false; onOpenTabs() }
                }

                // Super-App Quick Actions Row 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SheetActionIcon("Autofill", Icons.Default.Key) {
                        showCommandSheet = false
                        viewModel.refreshMatchingPasswords(state.currentUrl)
                        showAutofillDialog = true
                    }
                    SheetActionIcon("PiP", Icons.Default.PictureInPictureAlt) { showCommandSheet = false; onRequestPip() }
                    SheetActionIcon(
                        if (fullScreenApp) "Show Bar" else "Full Screen",
                        if (fullScreenApp) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    ) { showCommandSheet = false; viewModel.toggleFullScreenAppMode() }
                    SheetActionIcon(
                        if (isBookmarked) "Saved" else "Bookmark",
                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    ) { showCommandSheet = false; viewModel.toggleBookmark() }
                    SheetActionIcon("Share", Icons.Default.Share) { showCommandSheet = false; shareText(context, state.currentUrl) }
                }

                // Super-App Quick Actions Row 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SheetActionIcon(if (state.isDesktopMode) "Mobile" else "Desktop", Icons.Default.DesktopWindows) {
                        showCommandSheet = false; engine.toggleDesktopSiteMode()
                    }
                    SheetActionIcon("Find", Icons.Default.Search) { showCommandSheet = false; findVisible = true }
                    SheetActionIcon("PDF", Icons.Default.PictureAsPdf) { showCommandSheet = false; engine.savePageAsPdf() }
                    SheetActionIcon("Add-ons", Icons.Default.Extension) { showCommandSheet = false; onOpenExtensions() }
                    SheetActionIcon("Settings", Icons.Default.Settings) { showCommandSheet = false; onOpenSettings() }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassPillButton(text = "Downloads", icon = Icons.Default.Download, onClick = { showCommandSheet = false; onOpenDownloads() }, modifier = Modifier.weight(1f))
                    GlassPillButton(text = "Privacy", icon = Icons.Default.Shield, onClick = { showCommandSheet = false; onOpenPrivacy() }, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
    ) {
        if (!hideChrome) {
            CompactTopBar(
                title = siteLabel(state.currentUrl),
                isPrivate = state.isPrivate,
                isSecure = state.isSecureHttps,
                isLoading = state.isLoading,
                progress = state.progress,
                onBack = { if (state.canGoBack) engine.goBack() else onExit() },
                onSwipe = engine::switchRelativeTab,
                onOpenSheet = { showCommandSheet = true },
            )
        }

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
                    Text(text = notice, style = MaterialTheme.typography.bodyMedium.copy(color = AuraColors.TextPrimary))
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

            // Subtle translucent Floating Edge Pill when in Full-Screen App Mode (swipe left/right to switch apps, tap for menu)
            if (fullScreenApp && !state.isFullScreenMedia && !immersive.inPip) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .alpha(0.55f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(AuraColors.GlassSurfaceTranslucent)
                        .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(22.dp))
                        .pointerInput(Unit) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onHorizontalDrag = { _, delta -> total += delta },
                                onDragEnd = {
                                    if (total < -50f) engine.switchRelativeTab(1)
                                    else if (total > 50f) engine.switchRelativeTab(-1)
                                },
                            )
                        }
                        .clickable { showCommandSheet = true }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = "Aura Menu",
                        tint = AuraColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (immersive.inPip && webMedia.isActive && webVideoSize == null) {
                PipNowPlayingCard(info = webMedia, modifier = Modifier.fillMaxSize())
            }
            SnackbarHost(hostState = snackbarHost, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    BrowserDialogHost(engine = engine)
}

@Composable
private fun SheetActionIcon(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AuraColors.GlassSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = AuraColors.TextPrimary, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactTopBar(
    title: String,
    isPrivate: Boolean,
    isSecure: Boolean,
    isLoading: Boolean,
    progress: Int,
    onBack: () -> Unit,
    onSwipe: (Int) -> Unit,
    onOpenSheet: () -> Unit,
) {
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
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AuraColors.TextPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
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
                    }
                    .clickable { onOpenSheet() },
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (isSecure) AuraColors.SecureGreen else AuraColors.WarningAmber,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = if (isPrivate) AuraColors.PrivatePurple else AuraColors.TextPrimary,
                    ),
                )
            }
            IconButton(onClick = onOpenSheet) {
                Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = AuraColors.TextPrimary)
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
        IconButton(onClick = onPrevious) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous", tint = AuraColors.TextPrimary) }
        IconButton(onClick = onNext) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next", tint = AuraColors.TextPrimary) }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close", tint = AuraColors.TextPrimary) }
    }
}
