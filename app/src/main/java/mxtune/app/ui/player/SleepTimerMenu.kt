package mxtune.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.player.SleepMode
import mxtune.app.player.SleepTimer
import kotlin.math.roundToInt

private val slideHeight = 96.dp

internal fun sleepMenuHeight(active: Boolean) =
    GlassMenuPadding * 2 + GlassMenuRowHeight * 5 + GlassMenuGap * 2 + GlassMenuSeam * 3 +
        slideHeight + (if (active) GlassMenuRowHeight + GlassMenuGap else 0.dp)

private fun timeLeft() = mxtune.app.search.formatDuration(SleepTimer.remainingMs)

@Composable
internal fun sleepMenuLabel(): String {
    val title = stringResource(R.string.sleep_title)
    return when {
        !SleepTimer.active -> title
        SleepTimer.finishing -> stringResource(R.string.sleep_finishing)
        else -> stringResource(R.string.library_copy_detail, title, timeLeft())
    }
}

@Composable
internal fun SleepCountdown(modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(R.drawable.ic_bedtime),
            stringResource(if (SleepTimer.finishing) R.string.sleep_finishing else R.string.sleep_title),
            Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        if (!SleepTimer.finishing) {
            Text(timeLeft(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun SleepTimerMenu(
    chosen: Int?,
    onChoose: (Int) -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onAdvanced: () -> Unit,
) {
    val settings = SleepTimer.settings
    val minutes = chosen ?: ((settings.minutes / 15f).roundToInt().coerceIn(1, 8) * 15)
    val slider = rememberSliderState(value = minutes.toFloat(), trackRange = 15f..120f, steps = 6)
    LaunchedEffect(minutes) {
        if (slider.value != minutes.toFloat()) slider.value = minutes.toFloat()
    }
    val label = stringResource(R.string.sleep_title)
    fun start(mode: SleepMode, duration: Int = settings.minutes) {
        SleepTimer.start(settings.copy(mode = mode, minutes = duration))
        onDismiss()
    }

    Column(Modifier.fillMaxSize().padding(GlassMenuPadding).verticalScroll(rememberScrollState())) {
        GlassMenuRow(sleepMenuLabel(), true, true, onBack, iconRes = R.drawable.ic_arrow_back)
        Spacer(Modifier.height(GlassMenuGap))
        Column(
            Modifier.fillMaxWidth().height(slideHeight)
                .background(glassMenuRowColor(), RoundedCornerShape(GlassMenuOuterCorner))
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.stats_minutes, minutes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
                state = slider,
                onValueChange = { onChoose(it.roundToInt()) },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        Spacer(Modifier.height(GlassMenuSeam))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GlassMenuSeam)) {
            listOf(5, 10, minutes).forEachIndexed { index, duration ->
                Button(
                    onClick = { start(SleepMode.Duration, duration) },
                    modifier = Modifier.weight(if (index == 2) 1.6f else 1f).height(GlassMenuRowHeight),
                    shape = RoundedCornerShape(
                        if (index == 0) GlassMenuOuterCorner else GlassMenuInnerCorner,
                        if (index == 2) GlassMenuOuterCorner else GlassMenuInnerCorner,
                        if (index == 2) GlassMenuOuterCorner else GlassMenuInnerCorner,
                        if (index == 0) GlassMenuOuterCorner else GlassMenuInnerCorner,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                    colors = if (index == 2) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(if (index == 2) stringResource(R.string.sleep_start) else stringResource(R.string.stats_minutes, duration))
                }
            }
        }
        Spacer(Modifier.height(GlassMenuGap))
        Column(verticalArrangement = Arrangement.spacedBy(GlassMenuSeam)) {
            GlassMenuRow(stringResource(R.string.sleep_track), true, false, { start(SleepMode.Track) },
                iconRes = R.drawable.ic_play_arrow, labelMaxLines = 2)
            GlassMenuRow(stringResource(R.string.sleep_playlist), false, false, { start(SleepMode.Playlist) },
                iconRes = R.drawable.ic_nav_playlists, labelMaxLines = 2)
            GlassMenuRow(stringResource(R.string.sleep_advanced), false, true, onAdvanced,
                iconRes = R.drawable.ic_nav_settings, labelMaxLines = 2)
        }
        if (SleepTimer.active) {
            Spacer(Modifier.height(GlassMenuGap))
            GlassMenuRow(
                stringResource(R.string.sleep_cancel), true, true,
                { SleepTimer.cancel(); onDismiss() },
                iconRes = R.drawable.ic_close, tint = MaterialTheme.colorScheme.error, labelMaxLines = 2,
            )
        }
    }
}
