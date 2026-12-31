package mxtune.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import mxtune.app.R
import mxtune.app.history.HistoryPeriod
import mxtune.app.history.ListeningHistory
import mxtune.app.history.ListeningStats
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import mxtune.app.ui.settings.ConnectedToggleButton
import mxtune.app.ui.settings.LibraryHeading
import mxtune.app.ui.settings.libraryPosition
import mxtune.app.ui.settings.libraryShape

@Composable
internal fun StatisticsScreen(target: StatisticsTransition? = null) {
    val locale = LocalConfiguration.current.locales[0]
    val listenDate = remember(locale) { DateTimeFormatter.ofPattern("d MMM, HH:mm", locale) }
    val history = ListeningHistory.get(LocalContext.current)
    val options by history.options.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.Week) }
    val list = rememberLazyListState()
    val atTop by remember { derivedStateOf { !list.canScrollBackward } }
    val shared = target.takeIf { period == HistoryPeriod.Week && atTop }
    val stats = key(period) {
        val initial = if (shared != null) history.summary.value.takeIf { it.days.isNotEmpty() } else null
        remember(history, period) { history.stats(period) }.collectAsStateWithLifecycle(initialValue = initial).value
    }
    val zone = ZoneId.systemDefault()
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().revealStat(target.takeIf { shared == null }, 0f),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp + LocalMiniPlayerBottomSpace.current,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Box(Modifier.revealStat(shared)) { PeriodButtons(period) { period = it } }
        }
        if (stats == null) return@LazyColumn
        item {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ListeningOverview(stats, period, shared)
                Box(Modifier.revealStat(shared)) { ListeningMetrics(stats, period) }
            }
        }
        if (!options.recording || stats.plays == 0) {
            item { Column(Modifier.revealStat(shared)) { HistoryNotice(options) } }
        }
        if (stats.tracks.isNotEmpty()) {
            item { LibraryHeading(R.string.stats_tracks) }
            itemsIndexed(stats.tracks) { index, track ->
                ListeningRow(index, stats.tracks.lastIndex, track.title, track.artist, track.plays)
            }
        }
        if (stats.artists.isNotEmpty()) {
            item { LibraryHeading(R.string.stats_artists) }
            itemsIndexed(stats.artists) { index, artist ->
                ListeningRow(
                    index, stats.artists.lastIndex,
                    artist.artist.ifBlank { stringResource(R.string.artist_unknown) }, plays = artist.plays,
                )
            }
        }
        if (stats.recent.isNotEmpty()) {
            item { LibraryHeading(R.string.stats_recent) }
            itemsIndexed(stats.recent) { index, listen ->
                ListeningRow(index, stats.recent.lastIndex, listen.title, listen.artist) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            listenDate.format(Instant.ofEpochMilli(listen.startedAt).atZone(zone)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            listeningTime(listen.listenedMs),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodButtons(period: HistoryPeriod, select: (HistoryPeriod) -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (value in HistoryPeriod.entries) {
                val first = value == HistoryPeriod.entries.first()
                val last = value == HistoryPeriod.entries.last()
                val label = when (value) {
                    HistoryPeriod.Day -> R.string.stats_day
                    HistoryPeriod.Week -> R.string.history_week
                    HistoryPeriod.Month -> R.string.history_month
                    HistoryPeriod.Year -> R.string.stats_year
                    HistoryPeriod.All -> R.string.stats_all
                }
                ConnectedToggleButton(
                    label = stringResource(label),
                    selected = value == period,
                    topStartOuter = first,
                    bottomStartOuter = first,
                    topEndOuter = last,
                    bottomEndOuter = last,
                    modifier = Modifier.widthIn(min = 48.dp),
                    onClick = { select(value) },
                )
            }
        }
    }
}

@Composable
internal fun listeningTime(ms: Long, compact: Boolean = false): String = when {
    ms >= 3_600_000 -> stringResource(R.string.stats_hours, ms / 3_600_000, ms / 60_000 % 60)
    !compact && ms >= 60_000 && ms / 1_000 % 60 > 0 ->
        stringResource(R.string.stats_minutes_seconds, ms / 60_000, ms / 1_000 % 60)
    ms in 1..59_999 -> stringResource(R.string.library_seconds, (ms / 1_000).coerceAtLeast(1))
    else -> stringResource(R.string.stats_minutes, ms / 60_000)
}

@Composable
private fun ListeningRow(
    index: Int,
    last: Int,
    title: String,
    artist: String? = null,
    plays: Int? = null,
    trailing: @Composable () -> Unit = {},
) {
    val position = libraryPosition(index, last)
    val scheme = MaterialTheme.colorScheme
    ClusterRow(position, shape = libraryShape(position), modifier = Modifier.semantics(mergeDescendants = true) {}) {
        if (plays != null) {
            Box(
                Modifier.size(36.dp).background(if (index == 0) scheme.primary else scheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (index == 0) scheme.onPrimary else scheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, color = scheme.onSurface,
            )
            if (artist != null) {
                Text(
                    artist.ifBlank { stringResource(R.string.artist_unknown) },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
        if (plays != null) {
            val description = pluralStringResource(R.plurals.stats_plays, plays, plays)
            Text(
                stringResource(R.string.stats_repeat, plays),
                Modifier.clearAndSetSemantics { contentDescription = description },
                style = MaterialTheme.typography.labelLarge, color = scheme.primary,
            )
        } else trailing()
    }
}
