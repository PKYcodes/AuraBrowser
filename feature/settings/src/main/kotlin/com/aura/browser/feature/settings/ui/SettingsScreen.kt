package com.aura.browser.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.browser.core.common.model.SearchEngine
import com.aura.browser.core.datastore.AuraPreferencesDataSource
import com.aura.browser.core.datastore.AuraUserSettings
import com.aura.browser.core.designsystem.component.GlassCard
import com.aura.browser.core.designsystem.component.GlassPillButton
import com.aura.browser.core.designsystem.component.GlassTopBar
import com.aura.browser.core.designsystem.theme.AuraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesDataSource: AuraPreferencesDataSource,
) : ViewModel() {

    val settings: StateFlow<AuraUserSettings> = preferencesDataSource.userSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuraUserSettings())

    fun selectSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { preferencesDataSource.setSearchEngine(engine) }
    }

    fun setFullScreenAppMode(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setFullScreenAppMode(enabled) }
    }

    fun setYoutubeBackgroundPlay(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setYoutubeBackgroundPlay(enabled) }
    }

    fun setYoutubeHideShorts(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setYoutubeHideShorts(enabled) }
    }

    fun setDesktopDefault(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setDesktopSiteDefault(enabled) }
    }

    fun setAutoPip(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setAutoEnterPip(enabled) }
    }

    fun setClearOnExit(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setClearSessionOnExit(enabled) }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onOpenGoogleSignIn: () -> Unit = {},
    onOpenPasswords: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
    ) {
        GlassTopBar(
            title = "Settings",
            subtitle = "Super-App Mode • Account • Media",
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = onBack,
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                GlassCard {
                    Text(text = "Account & Passwords", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPillButton(
                            text = "Gmail Login",
                            icon = Icons.Default.AccountCircle,
                            isPrimary = true,
                            onClick = onOpenGoogleSignIn,
                            modifier = Modifier.weight(1f),
                        )
                        GlassPillButton(
                            text = "Password Vault",
                            icon = Icons.Default.Key,
                            onClick = onOpenPasswords,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                GlassCard {
                    Text(text = "Full-Screen & Media", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))

                    SettingSwitchRow(
                        title = "Full-Screen App Mode",
                        subtitle = "Run Instagram Reels, YouTube & all sites edge-to-edge without browser bars.",
                        checked = settings.fullScreenAppMode,
                        onCheckedChange = viewModel::setFullScreenAppMode,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "YouTube Background Play",
                        subtitle = "Keep YouTube audio playing when screen is off or app is minimized.",
                        checked = settings.youtubeBackgroundPlayEnabled,
                        onCheckedChange = viewModel::setYoutubeBackgroundPlay,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Hide YouTube Shorts",
                        subtitle = "Removes Shorts shelf from YouTube feed (updates open tabs live).",
                        checked = settings.youtubeHideShortsShelf,
                        onCheckedChange = viewModel::setYoutubeHideShorts,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Automatic Picture-in-Picture",
                        subtitle = "Shrinks fullscreen video to a floating window when leaving Aura.",
                        checked = settings.autoEnterPipOnBackground,
                        onCheckedChange = viewModel::setAutoPip,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Request desktop sites by default",
                        subtitle = "New tabs load the desktop layout of websites.",
                        checked = settings.desktopSiteDefault,
                        onCheckedChange = viewModel::setDesktopDefault,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Clear tabs and data on exit",
                        subtitle = "Closes all tabs and wipes history, cookies & cache on app exit.",
                        checked = settings.clearSessionOnExit,
                        onCheckedChange = viewModel::setClearOnExit,
                    )
                }
            }

            item {
                GlassCard {
                    Text(text = "Search engine", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    SearchEngine.entries.forEach { engine ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = engine.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(text = engine.homeUrl, style = MaterialTheme.typography.bodyMedium)
                            }
                            GlassPillButton(
                                text = if (settings.searchEngine == engine) "Default" else "Choose",
                                isPrimary = settings.searchEngine == engine,
                                onClick = { viewModel.selectSearchEngine(engine) },
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
