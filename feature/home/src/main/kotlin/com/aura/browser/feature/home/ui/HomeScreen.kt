package com.aura.browser.feature.home.ui

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.browser.core.datastore.AuraPreferencesDataSource
import com.aura.browser.core.datastore.AuraUserSettings
import com.aura.browser.core.designsystem.component.GlassCard
import com.aura.browser.core.designsystem.component.GlassPillButton
import com.aura.browser.core.designsystem.theme.AuraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

data class SiteShortcut(
    val title: String,
    val url: String,
    val color: Color,
) {
    val letter: String get() = title.trim().firstOrNull()?.uppercase() ?: "?"
}

private val PALETTE = listOf(
    0xFF1E66D0, 0xFF8E24AA, 0xFF00897B, 0xFFEF6C00, 0xFFC2185B, 0xFF3949AB, 0xFF558B2F, 0xFF00838F,
)

private const val GOOGLE_SIGNIN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmail.google.com%2Fmail%2Fu%2F0%2F"

private fun defaultSites() = listOf(
    SiteShortcut("YouTube", "https://m.youtube.com", Color(0xFFE53935)),
    SiteShortcut("Instagram", "https://www.instagram.com/reels/", Color(0xFFC2185B)),
    SiteShortcut("Gmail", "https://mail.google.com", Color(0xFFEA4335)),
    SiteShortcut("WhatsApp", "https://web.whatsapp.com", Color(0xFF25A244)),
    SiteShortcut("X / Twitter", "https://x.com", Color(0xFF263238)),
    SiteShortcut("Facebook", "https://m.facebook.com", Color(0xFF1E66D0)),
    SiteShortcut("Reddit", "https://www.reddit.com", Color(0xFFFF5700)),
    SiteShortcut("Telegram", "https://web.telegram.org/a/", Color(0xFF229ED9)),
    SiteShortcut("LinkedIn", "https://www.linkedin.com", Color(0xFF0A66C2)),
    SiteShortcut("Discord", "https://discord.com/app", Color(0xFF5865F2)),
    SiteShortcut("GitHub", "https://github.com", Color(0xFF455A64)),
    SiteShortcut("Google", "https://www.google.com", Color(0xFF4285F4)),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val preferencesDataSource: AuraPreferencesDataSource,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("aura_home_shortcuts_v2", Context.MODE_PRIVATE)

    val settings: StateFlow<AuraUserSettings> = preferencesDataSource.userSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuraUserSettings())

    private val _sites = MutableStateFlow(load())
    val sites: StateFlow<List<SiteShortcut>> = _sites

    private fun load(): List<SiteShortcut> {
        val raw = prefs.getString("sites", null) ?: return defaultSites()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SiteShortcut(o.getString("title"), o.getString("url"), Color(o.getLong("color")))
            }
        }.getOrElse { defaultSites() }
    }

    private fun save(list: List<SiteShortcut>) {
        _sites.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("title", it.title)
                    .put("url", it.url)
                    .put("color", it.color.toArgb().toLong() and 0xFFFFFFFFL),
            )
        }
        prefs.edit().putString("sites", arr.toString()).apply()
    }

    fun addSite(title: String, rawUrl: String) {
        val name = title.trim()
        var url = rawUrl.trim()
        if (name.isEmpty() || url.isEmpty()) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        val color = Color(PALETTE[(name.hashCode() and 0x7fffffff) % PALETTE.size])
        save(_sites.value + SiteShortcut(name, url, color))
    }

    fun removeSite(index: Int) {
        if (index !in _sites.value.indices) return
        save(_sites.value.toMutableList().also { it.removeAt(index) })
    }

    fun moveSite(index: Int, delta: Int) {
        val target = index + delta
        val list = _sites.value.toMutableList()
        if (index !in list.indices || target !in list.indices) return
        list.add(target, list.removeAt(index))
        save(list)
    }

    fun saveGoogleEmail(email: String) {
        viewModelScope.launch { preferencesDataSource.setGoogleAccountEmail(email) }
    }
}

@Composable
fun HomeScreen(
    onLaunchUrl: (String) -> Unit,
    onOpenSite: (String) -> Unit,
    onNavigateTabs: () -> Unit = {},
    onNavigatePasswords: () -> Unit = {},
    onNavigateExtensions: () -> Unit = {},
    onNavigateBookmarks: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateDownloads: () -> Unit,
    onNavigateFileManager: () -> Unit,
    onNavigatePrivacy: () -> Unit,
    onNavigateSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sites by viewModel.sites.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    var editIndex by remember { mutableStateOf<Int?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var showGmailDialog by remember { mutableStateOf(false) }

    if (showGmailDialog) {
        var emailInput by remember(settings.googleAccountEmail) { mutableStateOf(settings.googleAccountEmail) }
        AlertDialog(
            onDismissRequest = { showGmailDialog = false },
            title = { Text("Gmail & Google Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sign in once with your Gmail inside Aura so YouTube, Gmail, Drive, and 'Sign in with Google' stay logged in everywhere.")
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        singleLine = true,
                        label = { Text("Your Gmail (optional label)") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveGoogleEmail(emailInput)
                    showGmailDialog = false
                    onOpenSite(GOOGLE_SIGNIN_URL)
                }) { Text("Open Google Login") }
            },
            dismissButton = {
                TextButton(onClick = { showGmailDialog = false }) { Text("Cancel") }
            },
        )
    }

    editIndex?.let { idx ->
        val site = sites.getOrNull(idx)
        if (site != null) {
            AlertDialog(
                onDismissRequest = { editIndex = null },
                title = { Text(site.title) },
                text = { Text("Move or remove this web app shortcut.") },
                confirmButton = {
                    Row {
                        TextButton(onClick = { viewModel.moveSite(idx, -1); editIndex = null }) { Text("Earlier") }
                        TextButton(onClick = { viewModel.moveSite(idx, 1); editIndex = null }) { Text("Later") }
                        TextButton(onClick = { viewModel.removeSite(idx); editIndex = null }) { Text("Remove") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editIndex = null }) { Text("Cancel") }
                },
            )
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Web App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("App Name") })
                    OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true, label = { Text("URL, e.g. instagram.com") })
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.addSite(name, url); showAdd = false }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel") }
            },
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Gmail / Google Account Hub Banner
        item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(
                isHighlighted = settings.googleAccountEmail.isNotBlank(),
                onClick = { showGmailDialog = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = AuraColors.PrimaryAccent,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.googleAccountEmail.isBlank()) "Sign in with Gmail" else settings.googleAccountEmail,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (settings.fullScreenAppMode) "Full-Screen Web Apps • Vault Ready" else "Tap to sync Google & YouTube session",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassPillButton(
                        text = if (settings.googleAccountEmail.isBlank()) "Login" else "Gmail",
                        isPrimary = true,
                        onClick = {
                            if (settings.googleAccountEmail.isBlank()) showGmailDialog = true
                            else onOpenSite("https://mail.google.com")
                        },
                    )
                }
            }
        }

        // Omnibox / Search bar
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(AuraColors.ElevatedBackground.copy(alpha = 0.92f))
                    .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = AuraColors.TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search or open any site full-screen...",
                                style = MaterialTheme.typography.bodyLarge.copy(color = AuraColors.TextMuted),
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = AuraColors.TextPrimary),
                            cursorBrush = SolidColor(AuraColors.PrimaryAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    onLaunchUrl(searchQuery.ifBlank { settings.homePageUrl })
                                    searchQuery = ""
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Web Apps Launcher Grid
        itemsIndexed(sites) { index, site ->
            IconTile(
                label = site.title,
                background = site.color,
                onClick = { onOpenSite(site.url) },
                onLongClick = { editIndex = index },
            ) {
                Text(
                    text = site.letter,
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                    ),
                )
            }
        }

        item {
            IconTile(
                label = "Add App",
                background = AuraColors.ElevatedBackground,
                onClick = { showAdd = true },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add site", tint = AuraColors.PrimaryAccent, modifier = Modifier.size(26.dp))
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = "Tools & Vault",
                style = MaterialTheme.typography.labelMedium.copy(color = AuraColors.TextMuted),
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        item { ToolTile("Passwords", Icons.Default.Key, onNavigatePasswords) }
        item { ToolTile("Open Apps", Icons.Default.Tab, onNavigateTabs) }
        item { ToolTile("Extensions", Icons.Default.Extension, onNavigateExtensions) }
        item { ToolTile("Downloads", Icons.Default.Download, onNavigateDownloads) }
        item { ToolTile("Bookmarks", Icons.Default.Bookmark, onNavigateBookmarks) }
        item { ToolTile("History", Icons.Default.History, onNavigateHistory) }
        item { ToolTile("Files", Icons.Default.Folder, onNavigateFileManager) }
        item { ToolTile("Privacy", Icons.Default.Security, onNavigatePrivacy) }
        item { ToolTile("Settings", Icons.Default.Settings, onNavigateSettings) }
    }
}

@Composable
private fun ToolTile(label: String, icon: ImageVector, onClick: () -> Unit) {
    IconTile(label = label, background = AuraColors.ElevatedBackground, onClick = onClick) {
        Icon(imageVector = icon, contentDescription = label, tint = AuraColors.PrimaryAccent, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IconTile(
    label: String,
    background: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center,
        ) { content() }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium.copy(color = AuraColors.TextPrimary),
        )
    }
}
