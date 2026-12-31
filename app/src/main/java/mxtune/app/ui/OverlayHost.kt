package mxtune.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

class OverlayHost {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalOverlayHost = staticCompositionLocalOf<OverlayHost> { error("OverlayHost not provided") }
