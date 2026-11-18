package com.aura.browser.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Shared flag that lets any screen request an immersive (system bars + app chrome hidden) layout,
 * e.g. fullscreen web video or the fullscreen local video player. The host activity reads [enabled].
 */
@Stable
class ImmersiveModeState {
    var enabled: Boolean by mutableStateOf(false)

    /** True while the activity is shown in a Picture-in-Picture window; screens hide their chrome. */
    var inPip: Boolean by mutableStateOf(false)

    /** Lets a screen (e.g. YouTube) use the whole window instead of sharing it with the bottom navigation bar. */
    var hideBottomNav: Boolean by mutableStateOf(false)
}

val LocalImmersiveMode = compositionLocalOf { ImmersiveModeState() }

/** Requests immersive mode while [active] is true and the caller stays in composition. */
@Composable
fun ImmersiveModeEffect(state: ImmersiveModeState = LocalImmersiveMode.current, active: Boolean) {
    DisposableEffect(state, active) {
        state.enabled = active
        onDispose { state.enabled = false }
    }
}

/** Hides the app's bottom navigation bar while [active] is true and the caller stays in composition. */
@Composable
fun HideBottomNavEffect(state: ImmersiveModeState = LocalImmersiveMode.current, active: Boolean = true) {
    DisposableEffect(state, active) {
        state.hideBottomNav = active
        onDispose { state.hideBottomNav = false }
    }
}
