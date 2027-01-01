package mxtune.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.interfaceSource
import mxtune.app.ui.nav.FloatingMiniHint
import mxtune.app.ui.nav.MiniAction
import mxtune.app.ui.nav.MiniBinding
import mxtune.app.ui.nav.MiniGesture
import mxtune.app.ui.nav.MiniGestureFeedback
import mxtune.app.ui.nav.MiniGestures
import mxtune.app.ui.nav.MiniHint
import mxtune.app.ui.nav.MiniHintColor
import mxtune.app.ui.nav.MiniPlayerPosition
import mxtune.app.ui.nav.MxMiniPlayer
import mxtune.app.ui.nav.NavbarAppearance

@Composable
internal fun MiniGestureSettings(
    settings: MiniGestures,
    track: Track?,
    appearance: NavbarAppearance,
    position: MiniPlayerPosition,
    change: (MiniGestures) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<MiniGesture?>(null) }
    PlayerSettingsList(preview = { GesturePreview(settings, track, appearance, position) }) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (gesture in MiniGesture.entries) {
                val binding = settings[gesture]
                val first = gesture == MiniGesture.Left
                val last = gesture == MiniGesture.Hold
                ClusterRow(
                    position = when {
                        first -> ClusterPosition.Top
                        last -> ClusterPosition.Bottom
                        else -> ClusterPosition.Middle
                    },
                    shape = cardClusterShape(first, last),
                    onClick = { editing = gesture },
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(gesture.label), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface)
                        val action = stringResource(binding.action.label)
                        Text(
                            if (binding.action == MiniAction.Off) action
                            else stringResource(R.string.mini_summary, action, thresholdText(gesture, binding.threshold)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GestureSwitch(R.string.mini_fast, settings.fast, true) { change(settings.copy(fast = it)) }
            GestureSwitch(R.string.mini_vibrate, settings.vibrate, false) { change(settings.copy(vibrate = it)) }
        }
        Spacer(Modifier.height(16.dp))
        NavbarChoices(
            stringResource(R.string.mini_hint), listOf(false, true), settings.inside,
            { stringResource(if (it) R.string.mini_inside else R.string.mini_above) },
        ) { change(settings.copy(inside = it)) }
        Spacer(Modifier.height(12.dp))
        NavbarChoices(
            stringResource(R.string.mini_color), MiniHintColor.entries, settings.color,
            { stringResource(it.label) },
        ) { change(settings.copy(color = it)) }
        Spacer(Modifier.height(12.dp))
        GestureSwitch(R.string.mini_text, settings.text, null) { change(settings.copy(text = it)) }
        Spacer(Modifier.height(16.dp))
        NavbarSlider(stringResource(R.string.mini_size), stringResource(R.string.player_settings_dp_value, settings.size),
            settings.size, 32, 18) { change(settings.copy(size = it)) }
        NavbarSlider(stringResource(R.string.mini_shift), stringResource(R.string.player_settings_dp_value, settings.shift),
            settings.shift, 24) { change(settings.copy(shift = it)) }
        Spacer(Modifier.height(12.dp))
        NavbarReset(settings, MiniGestures(), change)
    }
    editing?.let { gesture ->
        BindingDialog(gesture, settings[gesture], dismiss = { editing = null }) {
            change(settings.bind(gesture, it))
            editing = null
        }
    }
}

@Composable
private fun GestureSwitch(label: Int, checked: Boolean, top: Boolean?, change: (Boolean) -> Unit) {
    ClusterRow(
        position = when (top) {
            true -> ClusterPosition.Top
            false -> ClusterPosition.Bottom
            null -> ClusterPosition.Single
        },
        shape = cardClusterShape(top != false, top != true),
        modifier = Modifier.semantics {
            role = Role.Switch
            toggleableState = ToggleableState(checked)
        },
        onClick = { change(!checked) },
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        AccentSwitch(checked, onCheckedChange = change, tapOnSwitch = false)
    }
}

@Composable
private fun thresholdText(gesture: MiniGesture, amount: Int) =
    stringResource(if (gesture.swipe) R.string.player_settings_dp_value else R.string.mini_ms, amount)

@Composable
private fun BindingDialog(gesture: MiniGesture, original: MiniBinding, dismiss: () -> Unit, save: (MiniBinding) -> Unit) {
    var action by rememberSaveable(gesture) { mutableStateOf(original.action) }
    var threshold by rememberSaveable(gesture) { mutableStateOf(original.threshold) }
    MxDialog(
        title = stringResource(gesture.label),
        onDismissRequest = dismiss,
        buttons = {
            MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, dismiss)
            MxDialogButton(stringResource(R.string.action_save), DialogButtonPosition.End,
                { save(MiniBinding(action, threshold)) }, enabled = original != MiniBinding(action, threshold))
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Column(Modifier.selectableGroup()) {
                MiniAction.entries.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(item == action, role = Role.RadioButton, onClick = { action = item }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(item == action, onClick = null)
                        Text(stringResource(item.label), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            NavbarSlider(
                stringResource(when (gesture) {
                    MiniGesture.DoubleTap -> R.string.mini_interval
                    MiniGesture.Hold -> R.string.mini_duration
                    else -> R.string.mini_distance
                }),
                thresholdText(gesture, threshold), threshold, gesture.range.last, gesture.range.first,
                enabled = action != MiniAction.Off,
            ) { threshold = it }
        }
    }
}

@Composable
private fun GesturePreview(settings: MiniGestures, track: Track?, appearance: NavbarAppearance, position: MiniPlayerPosition) {
    val feedback = remember { MiniGestureFeedback() }
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Job?>(null) }
    fun showAction(action: MiniAction) {
        result?.cancel()
        val hint = MiniHint(action, 1f)
        feedback.hint = hint
        result = scope.launch {
            delay(650)
            if (feedback.hint === hint) feedback.hint = null
        }
    }
    val haze = remember { HazeState() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var playing by remember { mutableStateOf(false) }
    var favorite by remember { mutableStateOf(false) }
    val expanded = position == MiniPlayerPosition.Above
    Box(
        Modifier.fillMaxWidth().height(148.dp).clip(RoundedCornerShape(28.dp))
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        Box(Modifier.fillMaxSize().interfaceSource(haze).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp, start = 12.dp, end = 12.dp),
            propagateMinConstraints = true) {
            MxMiniPlayer(
                hazeState = haze,
                isPlaying = playing,
                loading = false,
                progress = 0.42f,
                art = { TrackArtwork(track, Modifier.fillMaxSize(), iconSize = 12.dp) },
                onBounds = { bounds = it },
                onCoverBounds = {},
                onOpen = { showAction(MiniAction.Open) },
                onPlayPause = { playing = !playing },
                onClose = { showAction(MiniAction.Hide) },
                expanded = expanded,
                title = track?.title ?: stringResource(R.string.player_settings_sample_track),
                artist = track?.artist ?: stringResource(R.string.artist_unknown),
                onPrevious = { showAction(MiniAction.Previous) },
                onNext = { showAction(MiniAction.Next) },
                appearance = appearance,
                gestures = settings,
                feedback = feedback,
                favorite = favorite,
                onFavorite = { favorite = !favorite },
                modifier = if (expanded) Modifier.fillMaxWidth() else Modifier,
            )
        }
        FloatingMiniHint(feedback, settings, bounds?.translate(-origin), haze, playing, favorite, expanded)
    }
}
