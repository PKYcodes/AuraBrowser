package com.aura.browser.feature.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aura.browser.core.designsystem.theme.AuraColors
import com.aura.browser.feature.browser.engine.WebMediaInfo

/**
 * What the Picture-in-Picture window shows for audio-only web playback (there is no picture to show):
 * the title and artist, so you can see what is playing. The play/pause button comes from the PiP window itself.
 */
@Composable
fun PipNowPlayingCard(info: WebMediaInfo, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF0B1220))
            .padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = AuraColors.PrimaryAccent,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = info.title.ifBlank { "Playing" },
            style = MaterialTheme.typography.titleSmall.copy(color = AuraColors.TextPrimary, fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (info.artist.isNotBlank()) {
            Text(
                text = info.artist,
                style = MaterialTheme.typography.labelMedium.copy(color = AuraColors.TextSecondary),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (info.isPlaying) "Playing" else "Paused",
            style = MaterialTheme.typography.labelSmall.copy(color = AuraColors.TextMuted),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
