@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package mxtune.app.ui.player

import android.os.SystemClock
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.drop
import mxtune.app.R
import mxtune.app.player.SleepMode
import mxtune.app.player.SleepSettings
import mxtune.app.player.SleepTimer
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.rememberTickHaptics
import mxtune.app.ui.settings.ConnectedToggleButton
import mxtune.app.ui.settings.EffectGroup
import mxtune.app.ui.settings.LibrarySwitch
import mxtune.app.ui.settings.NavbarSlider
import mxtune.app.ui.settings.SettingsCard
import mxtune.app.ui.settings.libraryShape

@Composable
internal fun SleepTimerScreen(initialMinutes: Int?, onBack: () -> Unit, onStarted: () -> Unit) {
    var options by remember {
        val saved = SleepTimer.settings
        mutableStateOf(
            if (initialMinutes == null) saved
            else saved.copy(mode = SleepMode.Duration, minutes = initialMinutes),
        )
    }
    val clock = rememberTimePickerState(options.hour, options.minute)
    val tick = rememberSleepSettingTick()
    val selected = options.copy(hour = clock.hour, minute = clock.minute)
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize()
            .themedBackground(scheme.background, GradientArea.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MxIconButton(R.drawable.ic_arrow_back, stringResource(R.string.queue_back), onBack, morphOnPress = true)
            Text(stringResource(R.string.sleep_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
        }
        Column(
            Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SleepModeSelector(options.mode) { options = options.copy(mode = it) }
            Spacer(Modifier.height(12.dp))
            when (options.mode) {
                SleepMode.Clock -> {
                    LaunchedEffect(clock) {
                        snapshotFlow { clock.hour to clock.minute }.drop(1).collect { tick() }
                    }
                    TimePicker(state = clock, layoutType = TimePickerLayoutType.Vertical)
                    Spacer(Modifier.height(16.dp))
                }
                SleepMode.Duration -> {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        SleepDuration(options.minutes) { options = options.copy(minutes = it) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                else -> Unit
            }
            SleepControls(selected) { options = it }
        }
        val height = ButtonDefaults.MediumContainerHeight
        val active = SleepTimer.active
        SleepTimerAction(
            active = active,
            onClick = {
                if (active) SleepTimer.cancel() else SleepTimer.start(selected)
                onStarted()
            },
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                .heightIn(min = height),
        )
    }
}

@Composable
private fun SleepModeSelector(mode: SleepMode, select: (SleepMode) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (item in SleepMode.entries) {
            val title = when (item) {
                SleepMode.Duration -> R.string.playback_duration
                SleepMode.Clock -> R.string.sleep_clock
                SleepMode.Track -> R.string.sleep_track
                SleepMode.Playlist -> R.string.sleep_playlist
            }
            val requester = remember { BringIntoViewRequester() }
            LaunchedEffect(mode) {
                if (item == mode) requester.bringIntoView()
            }
            ConnectedToggleButton(
                label = stringResource(title),
                selected = mode == item,
                topStartOuter = item == SleepMode.entries.first(),
                bottomStartOuter = item == SleepMode.entries.first(),
                topEndOuter = item == SleepMode.entries.last(),
                bottomEndOuter = item == SleepMode.entries.last(),
                modifier = Modifier.bringIntoViewRequester(requester),
                onClick = { select(item) },
            )
        }
    }
}

@Composable
private fun SleepDuration(total: Int, change: (Int) -> Unit) {
    val hours = total / 60
    val minutes = total % 60
    val tick = rememberSleepSettingTick()
    SettingsCard(bottomPadding = 8.dp) {
        NavbarSlider(stringResource(R.string.sleep_duration_hours), hours.toString(), hours, 24) {
            tick()
            change((it * 60 + minutes).coerceIn(1, 1440))
        }
        key(hours == 0) {
            NavbarSlider(
                stringResource(R.string.sleep_duration_minutes), minutes.toString(), minutes, 59,
                minimum = if (hours == 0) 1 else 0,
                enabled = hours < 24,
            ) {
                tick()
                change(hours * 60 + it)
            }
        }
    }
}

@Composable
private fun SleepControls(options: SleepSettings, change: (SleepSettings) -> Unit) {
    val tick = rememberSleepSettingTick()
    Column(
        Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SettingsCard(bottomPadding = 8.dp, shape = libraryShape(ClusterPosition.Top)) {
            SleepFadeSlider(options) {
                tick()
                change(options.copy(fadeSeconds = it))
            }
        }
        if (options.timed) {
            LibrarySwitch(R.string.sleep_pause, options.pauseWithMusic, ClusterPosition.Middle) {
                change(options.copy(pauseWithMusic = it))
            }
            LibrarySwitch(R.string.sleep_finish, options.finishTrack, ClusterPosition.Middle) {
                change(options.copy(finishTrack = it))
            }
        }
        LibrarySwitch(R.string.sleep_show, options.showCountdown, ClusterPosition.Middle) {
            change(options.copy(showCountdown = it))
        }
        LibrarySwitch(R.string.sleep_remember, options.remember, ClusterPosition.Bottom) {
            change(options.copy(remember = it))
        }
        if (options.timed) {
            Spacer(Modifier.height(8.dp))
            EffectGroup(R.string.sleep_shake, options.shake, { change(options.copy(shake = it)) }) {
                NavbarSlider(
                    stringResource(R.string.sleep_extension),
                    stringResource(R.string.stats_minutes, options.shakeMinutes),
                    options.shakeMinutes, 60, minimum = 1,
                ) {
                    tick()
                    change(options.copy(shakeMinutes = it))
                }
                val sensitivity = when (options.sensitivity) {
                    1 -> R.string.sleep_low
                    3 -> R.string.sleep_high
                    else -> R.string.sleep_medium
                }
                NavbarSlider(
                    stringResource(R.string.sleep_sensitivity), stringResource(sensitivity),
                    options.sensitivity, 3, minimum = 1,
                ) {
                    tick()
                    change(options.copy(sensitivity = it))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun rememberSleepSettingTick(): () -> Unit {
    val tick = rememberTickHaptics()
    return remember(tick) {
        var last = 0L
        val pulse: () -> Unit = {
            val now = SystemClock.uptimeMillis()
            if (now - last >= 40L) {
                last = now
                tick()
            }
        }
        pulse
    }
}

@Composable
private fun SleepFadeSlider(options: SleepSettings, change: (Int) -> Unit) {
    val maximum = remember(options.mode, options.minutes, options.hour, options.minute) {
        if (options.timed) ((options.durationMs(ZonedDateTime.now()) + 59999) / 60000).toInt().coerceIn(1, 1440) * 60
        else 86400
    }
    val intervals = remember(maximum) {
        buildList {
            addAll(0..60)
            addAll(120..minOf(maximum, 3600) step 60)
            addAll(3900..maximum step 300)
            if (last() != maximum) add(maximum)
        }
    }
    val seconds = options.fadeSeconds.coerceAtMost(maximum)
    val reading = when {
        seconds < 60 -> stringResource(R.string.playback_seconds, seconds)
        seconds < 3600 -> stringResource(R.string.stats_minutes, seconds / 60)
        else -> stringResource(R.string.stats_hours, seconds / 3600, seconds % 3600 / 60)
    }
    key(maximum) {
        NavbarSlider(
            stringResource(R.string.sleep_fade), reading, intervals.indexOfFirst { it >= seconds }, intervals.lastIndex,
        ) { change(intervals[it]) }
    }
}
