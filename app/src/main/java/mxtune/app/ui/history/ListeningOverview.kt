@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mxtune.app.R
import mxtune.app.history.HistoryOptions
import mxtune.app.history.HistoryPeriod
import mxtune.app.history.ListenThreshold
import mxtune.app.history.ListeningHistory
import mxtune.app.history.ListeningStats
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.settings.SettingsCard

private fun playLabel(options: HistoryOptions) =
    if (!options.enabled) R.string.stats_paused else R.string.history_private

@Composable
private fun WeekHeading(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_statistics), null, Modifier.size(20.dp), colors.primary)
        Text(
            stringResource(R.string.stats_week), Modifier.weight(1f).padding(start = 8.dp),
            color = colors.onSurface, style = MaterialTheme.typography.labelLarge,
        )
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp), colors.onSurfaceVariant)
    }
}

@Composable
internal fun StatisticsCard(origin: StatisticsMorph) {
    val history = ListeningHistory.get(LocalContext.current)
    val stats by history.summary.collectAsStateWithLifecycle()
    val options by history.options.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.settings_statistics)
    ClusterRow(
        position = ClusterPosition.Bottom,
        modifier = Modifier.measureStat { origin.card = it }.semantics { contentDescription = label },
        onClick = origin::open,
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            WeekHeading(Modifier.measureStat { origin.heading = it })
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    DurationValue(stats.listenedMs, compact = true, Modifier.measureStat { origin.time = it })
                    Text(
                        pluralStringResource(R.plurals.stats_plays, stats.plays, stats.plays),
                        Modifier.measureStat { origin.plays = it },
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    )
                }
                BoxWithConstraints(Modifier.fillMaxWidth(0.4f)) {
                    val showDays = maxWidth >= 105.dp * LocalDensity.current.fontScale
                    Column {
                        WeekPlot(
                            stats.days, stats.days.lastIndex,
                            Modifier.fillMaxWidth().height(if (showDays) 40.dp else 56.dp).measureStat { origin.bars = it },
                            expansion = { 0f },
                        )
                        if (showDays) {
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp).measureStat { origin.weekdays = it }.clearAndSetSemantics {}) {
                                stats.days.forEach { day ->
                                    Text(
                                        weekday.format(day.date), Modifier.weight(1f), textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (!options.recording) {
                Text(
                    stringResource(playLabel(options)), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DurationValue(ms: Long, compact: Boolean, modifier: Modifier, progress: Float = if (compact) 0f else 1f) {
    val colors = MaterialTheme.colorScheme
    val value = listeningTime(ms, compact)
    val type = MaterialTheme.typography
    val style = when {
        compact && value.length > 7 -> type.headlineSmall
        compact -> type.headlineLarge
        value.length > 11 -> type.displaySmall
        else -> type.displayMedium
    }
    val unit = SpanStyle(fontSize = 0.55.em, fontWeight = FontWeight.Medium)
    val tint = lerp(colors.onSurface, colors.onSecondaryContainer, progress)
    val showSeconds = ms in 60_000L until 3_600_000L && !compact
    Text(
        buildAnnotatedString {
            value.split(" ").forEachIndexed { index, word ->
                if (index > 0) withStyle(unit) { append(" ") }
                val style = if (word.firstOrNull()?.isDigit() == true) SpanStyle() else unit
                if (showSeconds && index >= 2 && progress < 1f) {
                    withStyle(style.copy(color = tint.copy(alpha = progress))) { append(word) }
                } else {
                    withStyle(style) { append(word) }
                }
            }
        },
        modifier = modifier,
        style = style,
        color = tint,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
internal fun ListeningOverview(stats: ListeningStats, period: HistoryPeriod, target: StatisticsTransition?) {
    val colors = MaterialTheme.colorScheme
    val week = period == HistoryPeriod.Week
    val p = target?.progress?.invoke() ?: 1f
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .background(colors.secondaryContainer.copy(alpha = p), RoundedCornerShape(24.dp, 24.dp, 4.dp, 4.dp))
            .padding(16.dp),
    ) {
        val showIcon = maxWidth >= 280.dp * LocalDensity.current.fontScale && stats.listenedMs < 360_000_000L
        if (showIcon) {
            Box(
                Modifier.align(Alignment.CenterEnd).size(64.dp).revealStat(target, 0.35f)
                    .background(colors.primary, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_headphones), null, Modifier.size(32.dp), colors.onPrimary)
            }
        }
        Column {
            Box(Modifier.fillMaxWidth().fromStat(target) { heading }) {
                if (target != null && p < 1f) {
                    WeekHeading(Modifier.matchParentSize().clearAndSetSemantics {}.graphicsLayer {
                        alpha = (1f - p * 2f).coerceIn(0f, 1f)
                    })
                }
                Text(
                    stringResource(R.string.stats_time),
                    Modifier.padding(end = if (showIcon) 72.dp else 0.dp).revealStat(target, 0.5f),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer,
                )
            }
            Spacer(Modifier.height(4.dp))
            DurationValue(
                stats.listenedMs, compact = false,
                Modifier.padding(end = if (showIcon) 72.dp else 0.dp).fromStat(target) { time }, p,
            )
            Text(
                pluralStringResource(R.plurals.stats_plays, stats.plays, stats.plays),
                Modifier.padding(end = if (showIcon) 72.dp else 0.dp).fromStat(target) { plays },
                style = MaterialTheme.typography.bodyMedium, color = lerp(colors.onSurfaceVariant, colors.onSecondaryContainer, p),
            )
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surfaceContainerHigh.copy(alpha = p), RoundedCornerShape(4.dp)).padding(16.dp),
    ) {
        if (week || period == HistoryPeriod.All) {
            if (!week) {
                Text(
                    stringResource(R.string.stats_chart_week), Modifier.padding(bottom = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.primary,
                )
            }
            WeekActivity(stats.days, target)
        } else {
            PeriodActivity(stats, period)
        }
    }
}

@Composable
internal fun ListeningMetrics(stats: ListeningStats, period: HistoryPeriod) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val colors = MaterialTheme.colorScheme
        Metric(
            R.drawable.ic_music_note, R.string.stats_unique_tracks, stats.uniqueTracks, colors.primary,
            Modifier.weight(1f).clip(RoundedCornerShape(4.dp, 4.dp, 4.dp, 24.dp)),
        )
        Metric(
            R.drawable.ic_artist, R.string.stats_unique_artists, stats.uniqueArtists, colors.tertiary,
            Modifier.weight(1f).clip(RoundedCornerShape(4.dp)),
        )
        val hourly = period == HistoryPeriod.Day
        Metric(
            R.drawable.ic_calendar_month,
            if (hourly) R.string.stats_active_hours else R.string.stats_active_days,
            if (hourly) stats.hours.count { it > 0 } else stats.activeDays,
            colors.secondary,
            Modifier.weight(1f).clip(RoundedCornerShape(4.dp, 4.dp, 24.dp, 4.dp)),
        )
    }
}

@Composable
private fun Metric(icon: Int, label: Int, count: Int, tint: Color, modifier: Modifier) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.background(colors.surfaceContainerHigh).padding(vertical = 10.dp, horizontal = 8.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint)
        Text(count.toString(), style = type.titleLarge, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
        Text(stringResource(label), style = type.labelMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun HistoryNotice(options: HistoryOptions) {
    val colors = MaterialTheme.colorScheme
    val description = when {
        !options.recording -> playLabel(options)
        options.threshold == ListenThreshold.Half -> R.string.stats_empty_half
        options.threshold == ListenThreshold.Full -> R.string.stats_empty_full
        else -> R.string.stats_empty_time
    }
    Spacer(Modifier.height(10.dp))
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(if (options.recording) R.drawable.ic_info else R.drawable.ic_do_not_disturb_on),
                    null, Modifier.size(24.dp), colors.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(if (options.recording) R.string.stats_empty else description),
                    style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                )
                if (options.recording) {
                    Text(
                        stringResource(description), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
