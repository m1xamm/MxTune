@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.player.SleepMode
import mxtune.app.player.SleepTimer
import mxtune.app.theme.motionTween
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val slideHeight = 96.dp

internal val sleepMenuHeight =
    GlassMenuPadding * 2 + GlassMenuRowHeight * 5 + GlassMenuGap * 2 + GlassMenuSeam * 3 + slideHeight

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
    val tick = rememberTickHaptics()
    fun start(mode: SleepMode, duration: Int = settings.minutes) {
        SleepTimer.start(settings.copy(mode = mode, minutes = duration))
        onDismiss()
    }

    Column(Modifier.fillMaxSize().padding(GlassMenuPadding).verticalScroll(rememberScrollState())) {
        GlassMenuRow(sleepMenuLabel(), true, true, onBack, iconRes = R.drawable.ic_arrow_back, morphOnPress = true)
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
                onValueChange = {
                    val next = it.roundToInt()
                    if (next != minutes) {
                        tick()
                        onChoose(next)
                    }
                },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        Spacer(Modifier.height(GlassMenuSeam))
        if (SleepTimer.active) {
            SleepTimerAction(
                active = true,
                modifier = Modifier.fillMaxWidth().height(GlassMenuRowHeight),
                onClick = {
                    SleepTimer.cancel()
                    onDismiss()
                },
            )
        } else {
            SleepQuickActions(minutes) { start(SleepMode.Duration, it) }
        }
        Spacer(Modifier.height(GlassMenuGap))
        Column(verticalArrangement = Arrangement.spacedBy(GlassMenuSeam)) {
            GlassMenuRow(stringResource(R.string.sleep_track), true, false, { start(SleepMode.Track) },
                iconRes = R.drawable.ic_play_arrow, labelMaxLines = 2, morphOnPress = true)
            GlassMenuRow(stringResource(R.string.sleep_playlist), false, false, { start(SleepMode.Playlist) },
                iconRes = R.drawable.ic_nav_playlists, labelMaxLines = 2, morphOnPress = true)
            GlassMenuRow(stringResource(R.string.sleep_advanced), false, true, onAdvanced,
                iconRes = R.drawable.ic_nav_settings, labelMaxLines = 2, morphOnPress = true)
        }
    }
}

@Composable
private fun SleepQuickActions(minutes: Int, start: (Int) -> Unit) {
    val labels = listOf(
        stringResource(R.string.stats_minutes, 5),
        stringResource(R.string.stats_minutes, 10),
        stringResource(R.string.sleep_start),
    )
    val durations = listOf(5, 10, minutes)
    val interactions = remember { List(3) { MutableInteractionSource() } }
    val pressed = interactions.map { it.collectIsPressedAsState().value }.indexOfFirst { it }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            val source = interactions[index]
            val base = if (index == labels.lastIndex) 1.65f else 1f
            val expansion = when {
                pressed == index -> if (index == 1) 0.32f else 0.16f
                pressed >= 0 && abs(index - pressed) == 1 -> -0.16f
                else -> 0f
            }
            val weight by animateFloatAsState(base + expansion, motionTween(170))
            PressHaptics(source)
            Button(
                onClick = { start(durations[index]) },
                modifier = Modifier.weight(weight).height(GlassMenuRowHeight),
                shapes = ButtonDefaults.shapes(),
                interactionSource = source,
                contentPadding = PaddingValues(horizontal = 3.dp),
                colors = if (index == labels.lastIndex) ButtonDefaults.buttonColors()
                else ButtonDefaults.filledTonalButtonColors(),
            ) {
                Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun SleepTimerAction(active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    PressHaptics(source)
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        interactionSource = source,
        shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
        colors = if (active) ButtonDefaults.buttonColors(
            containerColor = scheme.errorContainer,
            contentColor = scheme.onErrorContainer,
        ) else ButtonDefaults.buttonColors(),
    ) {
        Text(stringResource(if (active) R.string.sleep_cancel else R.string.sleep_start))
    }
}
