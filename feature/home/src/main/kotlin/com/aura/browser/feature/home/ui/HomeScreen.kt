package com.aura.browser.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.aura.browser.core.designsystem.theme.AuraColors
import android.content.Context
import androidx.compose.ui.graphics.toArgb
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** A home-screen shortcut. It opens full screen; the top bar then shows only [title]. */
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

private fun defaultSites() = listOf(
    SiteShortcut("YouTube", "https://m.youtube.com", Color(0xFFE53935)),
    SiteShortcut("Instagram", "https://www.instagram.com", Color(0xFFC2185B)),
    SiteShortcut("Twitter", "https://x.com", Color(0xFF263238)),
    SiteShortcut("Facebook", "https://m.facebook.com", Color(0xFF1E66D0)),
    SiteShortcut("Reddit", "https://www.reddit.com", Color(0xFFFF5700)),
    SiteShortcut("Telegram", "https://web.telegram.org/a/", Color(0xFF229ED9)),
    SiteShortcut("WhatsApp", "https://web.whatsapp.com", Color(0xFF25A244)),
    SiteShortcut("LinkedIn", "https://www.linkedin.com", Color(0xFF0A66C2)),
    SiteShortcut("Discord", "https://discord.com/app", Color(0xFF5865F2)),
    SiteShortcut("Pinterest", "https://www.pinterest.com", Color(0xFFD32F2F)),
    SiteShortcut("GitHub", "https://github.com", Color(0xFF455A64)),
    SiteShortcut("Wikipedia", "https://www.wikipedia.org", Color(0xFF616161)),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    preferencesDataSource: AuraPreferencesDataSource,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("aura_home_shortcuts", Context.MODE_PRIVATE)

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

    fun resetSites() = save(defaultSites())
}

@Composable
fun HomeScreen(
    onLaunchUrl: (String) -> Unit,
    onOpenSite: (String) -> Unit,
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

    editIndex?.let { idx ->
        val site = sites.getOrNull(idx)
        if (site != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editIndex = null },
                title = { Text(site.title) },
                text = { Text("Move or remove this shortcut.") },
                confirmButton = {
                    androidx.compose.foundation.layout.Row {
                        androidx.compose.material3.TextButton(onClick = { viewModel.moveSite(idx, -1); editIndex = null }) { Text("Earlier") }
                        androidx.compose.material3.TextButton(onClick = { viewModel.moveSite(idx, 1); editIndex = null }) { Text("Later") }
                        androidx.compose.material3.TextButton(onClick = { viewModel.removeSite(idx); editIndex = null }) { Text("Remove") }
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { editIndex = null }) { Text("Cancel") }
                },
            )
        }
    }
    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add site") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text("Name") },
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = url, onValueChange = { url = it }, singleLine = true,
                        label = { Text("Link, e.g. example.com") },
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.addSite(name, url)
                    showAdd = false
                }) { Text("Add") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showAdd = false }) { Text("Cancel") }
            },
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Search / address box: type a search or a link, it opens in the full-screen browser.
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(AuraColors.ElevatedBackground.copy(alpha = 0.9f))
                    .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row2 {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = AuraColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search or type a link",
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
                label = "Add",
                background = AuraColors.ElevatedBackground,
                onClick = { showAdd = true },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add site", tint = AuraColors.PrimaryAccent, modifier = Modifier.size(26.dp))
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(modifier = Modifier.height(4.dp)) }

        item { ToolTile("Files", Icons.Default.Folder, onNavigateFileManager) }
        item { ToolTile("Downloads", Icons.Default.Download, onNavigateDownloads) }
        item { ToolTile("Bookmarks", Icons.Default.Bookmark, onNavigateBookmarks) }
        item { ToolTile("History", Icons.Default.History, onNavigateHistory) }
        item { ToolTile("Privacy", Icons.Default.Security, onNavigatePrivacy) }
        item { ToolTile("Settings", Icons.Default.Settings, onNavigateSettings) }
    }
}

@Composable
private fun Row2(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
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
