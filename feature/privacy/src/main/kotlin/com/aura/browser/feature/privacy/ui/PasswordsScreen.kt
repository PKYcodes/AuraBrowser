package com.aura.browser.feature.privacy.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.browser.core.database.crypto.AuraPasswordCrypto
import com.aura.browser.core.database.dao.PasswordDao
import com.aura.browser.core.database.entity.SavedPasswordEntity
import com.aura.browser.core.designsystem.component.GlassCard
import com.aura.browser.core.designsystem.component.GlassPillButton
import com.aura.browser.core.designsystem.component.GlassTopBar
import com.aura.browser.core.designsystem.theme.AuraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PasswordsViewModel @Inject constructor(
    private val passwordDao: PasswordDao,
    private val crypto: AuraPasswordCrypto,
) : ViewModel() {

    val searchQuery = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val passwords: StateFlow<List<SavedPasswordEntity>> = searchQuery
        .flatMapLatest { q ->
            if (q.isBlank()) passwordDao.observePasswords() else passwordDao.searchPasswords(q.trim())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveCredential(siteName: String, origin: String, username: String, plainPassword: String, notes: String = "") {
        val cleanOrigin = origin.trim().ifBlank { siteName.trim().lowercase() }
        val cleanUser = username.trim()
        if (cleanOrigin.isEmpty() || cleanUser.isEmpty() || plainPassword.isEmpty()) return
        val encrypted = crypto.encrypt(plainPassword)
        if (encrypted.isEmpty()) return
        viewModelScope.launch {
            passwordDao.upsertPassword(
                SavedPasswordEntity(
                    siteName = siteName.trim().ifBlank { cleanOrigin },
                    origin = cleanOrigin,
                    username = cleanUser,
                    encryptedPassword = encrypted,
                    notes = notes.trim(),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    fun decryptPassword(entity: SavedPasswordEntity): String = crypto.decrypt(entity.encryptedPassword)

    fun deleteCredential(id: Long) {
        viewModelScope.launch { passwordDao.deletePassword(id) }
    }
}

@Composable
fun PasswordsScreen(
    onBack: () -> Unit = {},
    onOpenSite: (String) -> Unit = {},
    viewModel: PasswordsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val passwords by viewModel.passwords.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddPasswordDialog(
            onDismiss = { showAddDialog = false },
            onSave = { site, origin, user, pass ->
                viewModel.saveCredential(site, origin, user, pass)
                showAddDialog = false
                Toast.makeText(context, "Saved securely with AES-256", Toast.LENGTH_SHORT).show()
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.DeepBackground),
    ) {
        GlassTopBar(
            title = "Password Vault",
            subtitle = "${passwords.size} AES-256 encrypted login(s)",
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = onBack,
            actions = {
                GlassPillButton(
                    text = "Add",
                    icon = Icons.Default.Add,
                    isPrimary = true,
                    onClick = { showAddDialog = true },
                )
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AuraColors.ElevatedBackground)
                .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Search, contentDescription = null, tint = AuraColors.TextSecondary)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search site, Gmail or username...",
                            style = MaterialTheme.typography.bodyMedium.copy(color = AuraColors.TextMuted),
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { viewModel.searchQuery.value = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = AuraColors.TextPrimary),
                        cursorBrush = SolidColor(AuraColors.PrimaryAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (passwords.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "No passwords saved yet. Tap 'Add' above or use the Key button inside any web app to save and 1-tap autofill your logins.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                items(passwords, key = { it.id }) { entry ->
                    var revealed by remember(entry.id) { mutableStateOf(false) }
                    val plain = remember(entry.id, revealed) {
                        if (revealed) viewModel.decryptPassword(entry) else "••••••••••••"
                    }
                    GlassCard(
                        onClick = {
                            val target = if (entry.origin.startsWith("http")) entry.origin else "https://${entry.origin}"
                            onOpenSite(target)
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = AuraColors.PrimaryAccent)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = entry.siteName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(text = entry.username, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = plain,
                                    style = MaterialTheme.typography.labelMedium.copy(color = AuraColors.SecondaryCyan),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { revealed = !revealed }) {
                                Icon(
                                    imageVector = if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle password visibility",
                                    tint = AuraColors.TextSecondary,
                                )
                            }
                            IconButton(onClick = {
                                val decrypted = viewModel.decryptPassword(entry)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Aura password", decrypted))
                                Toast.makeText(context, "Password copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy password", tint = AuraColors.TextPrimary)
                            }
                            IconButton(onClick = { viewModel.deleteCredential(entry.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AuraColors.DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddPasswordDialog(
    onDismiss: () -> Unit,
    onSave: (site: String, origin: String, user: String, pass: String) -> Unit,
) {
    var site by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Login to Vault") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = site, onValueChange = { site = it }, singleLine = true, label = { Text("App / Site Name (e.g. Instagram)") })
                OutlinedTextField(value = origin, onValueChange = { origin = it }, singleLine = true, label = { Text("Domain (e.g. instagram.com)") })
                OutlinedTextField(value = user, onValueChange = { user = it }, singleLine = true, label = { Text("Gmail / Username") })
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    singleLine = true,
                    label = { Text("Password") },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(site, origin, user, pass) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
