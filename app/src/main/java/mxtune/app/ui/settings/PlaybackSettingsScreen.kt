@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mxtune.app.R
import mxtune.app.player.PlaybackPreferences
import mxtune.app.player.PlaybackSettings
import mxtune.app.ui.ClusterPosition
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun PlaybackSettingsScreen() {
    val preferences = PlaybackPreferences.get(LocalContext.current)
    val options by preferences.state.collectAsStateWithLifecycle()
    SettingsList(contentPadding = PaddingValues(horizontal = 16.dp)) {
        LibraryHeading(R.string.playback_transitions)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TransitionControls(options, preferences::update)
            LibrarySwitch(R.string.playback_smooth_pause, options.smoothPause, ClusterPosition.Bottom, R.string.playback_smooth_hint) {
                preferences.update(options.copy(smoothPause = it))
            }
        }
        LibraryHeading(R.string.playback_behavior)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LibrarySwitch(R.string.playback_remember, options.rememberPosition, ClusterPosition.Top) {
                preferences.update(options.copy(rememberPosition = it))
            }
            LibrarySwitch(R.string.playback_connect, options.resumeHeadphones, ClusterPosition.Middle) {
                preferences.update(options.copy(resumeHeadphones = it))
            }
            LibrarySwitch(R.string.playback_disconnect, options.pauseDisconnect, ClusterPosition.Middle) {
                preferences.update(options.copy(pauseDisconnect = it))
            }
            LibrarySwitch(R.string.playback_duck, options.pauseOnDuck, ClusterPosition.Bottom, R.string.playback_duck_hint) {
                preferences.update(options.copy(pauseOnDuck = it))
            }
        }
        LibraryHeading(R.string.playback_queue)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LibrarySwitch(R.string.playback_save_queue, options.saveQueue, ClusterPosition.Top, R.string.playback_save_hint) {
                preferences.update(options.copy(saveQueue = it))
            }
            LibrarySwitch(R.string.playback_continue, options.continueLibrary, ClusterPosition.Middle, R.string.playback_continue_hint) {
                preferences.update(options.copy(continueLibrary = it))
            }
            LibrarySwitch(R.string.playback_avoid_recent, options.avoidRecent, ClusterPosition.Bottom, R.string.playback_recent_hint) {
                preferences.update(options.copy(avoidRecent = it))
            }
        }
    }
}

@Composable
private fun TransitionControls(options: PlaybackSettings, update: (PlaybackSettings) -> Unit) {
    SettingsCard(bottomPadding = 12.dp, shape = libraryShape(ClusterPosition.Top)) {
        TransitionWaveforms(if (options.crossfade) options.seconds else 0)
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (crossfade in listOf(false, true)) {
                ConnectedToggleButton(
                    label = stringResource(if (crossfade) R.string.playback_crossfade else R.string.playback_gapless),
                    selected = options.crossfade == crossfade,
                    topStartOuter = !crossfade,
                    bottomStartOuter = !crossfade,
                    topEndOuter = crossfade,
                    bottomEndOuter = crossfade,
                    modifier = Modifier.weight(1f),
                    onClick = { update(options.copy(crossfade = crossfade)) },
                )
            }
        }
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            visible = options.crossfade,
            enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) +
                fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) +
                fadeOut(motion.fastEffectsSpec()),
        ) {
            Column(Modifier.padding(top = 12.dp)) {
                NavbarSlider(
                    title = stringResource(R.string.playback_duration),
                    reading = stringResource(R.string.playback_seconds, options.seconds),
                    value = options.seconds,
                    maximum = 12,
                    minimum = 1,
                ) { update(options.copy(seconds = it)) }
            }
        }
    }
}

@Composable
private fun TransitionWaveforms(seconds: Int) {
    val overlap by animateFloatAsState(
        targetValue = if (seconds == 0) 0f else 0.1f + seconds * 0.05f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "waveform-overlap",
    )
    val first = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(64.dp)) {
        val width = overlap.coerceIn(0f, 0.8f)
        val bars = (size.width / 5.dp.toPx()).toInt().coerceAtLeast(2)
        val spacing = size.width / bars
        val split = (width * 6f).coerceAtMost(1f)
        for (index in 0 until bars) {
            val x = (index + 0.5f) * spacing
            val fraction = x / size.width
            val t = if (width == 0f) {
                if (fraction < 0.5f) 0f else 1f
            } else {
                ((fraction - 0.5f) / width + 0.5f).coerceIn(0f, 1f)
            }
            for (track in 0..1) {
                val gain = sin((if (track == 0) 1f - t else t) * PI / 2).toFloat()
                if (gain < 0.02f) continue
                val phase = index + track * 37f
                val amplitude = 0.61f + 0.19f * sin(phase * 0.54f) + 0.16f * sin(phase * 2.34f)
                val height = size.height * amplitude * gain * (0.47f - 0.21f * split)
                val y = center.y + (track - 0.5f) * split * size.height * 0.48f
                drawLine(
                    if (track == 0) first else second,
                    Offset(x, y - height), Offset(x, y + height), spacing * 0.6f, StrokeCap.Round,
                )
            }
        }
    }
}
