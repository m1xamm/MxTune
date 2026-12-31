package mxtune.app.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.roundToInt
import mxtune.app.R
import mxtune.app.history.DailyListening
import mxtune.app.history.HistoryPeriod
import mxtune.app.history.ListeningStats

private val hourLabels = List(24) { LocalTime.of(it, 0).toString() }

@Composable
internal fun PeriodActivity(stats: ListeningStats, period: HistoryPeriod) {
    if (stats.days.isEmpty()) return
    val today = stats.days.last().date
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(today, period, locale) {
        val calendarDate = DateTimeFormatter.ofPattern("d MMMM", locale)
        val calendarMonth = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
        when (period) {
            HistoryPeriod.Day -> hourLabels
            HistoryPeriod.Month -> stats.days.map { calendarDate.format(it.date) }
            HistoryPeriod.Year -> stats.days.map { YearMonth.from(it.date) }.distinct().map(calendarMonth::format)
            else -> emptyList()
        }
    }
    if (labels.isEmpty()) return
    val durations = remember(stats, period) {
        when (period) {
            HistoryPeriod.Day -> stats.hours
            HistoryPeriod.Month -> stats.days.map { it.listenedMs }
            HistoryPeriod.Year -> stats.days.groupBy { YearMonth.from(it.date) }.values.map { month ->
                month.sumOf { it.listenedMs }
            }
            else -> emptyList()
        }
    }
    var selected by remember(period, today) { mutableIntStateOf(-1) }
    val peak = durations.maxOrNull() ?: 0L
    val focus = when {
        selected in durations.indices -> selected
        period == HistoryPeriod.Month -> durations.lastIndex
        peak > 0L -> durations.indexOfLast { it == peak }
        period == HistoryPeriod.Day -> LocalTime.now().hour
        else -> durations.lastIndex
    }
    val time = listeningTime(durations[focus])
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (period == HistoryPeriod.Month) {
            ActivityCalendar(stats.days, labels, focus, peak) { selected = it }
        } else {
            val detail = stringResource(R.string.stats_point, labels[focus], time)
            ActivityHistogram(durations, labels, focus, peak, detail) { selected = it }
        }
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                labels[focus], Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
            )
            Text(time, style = MaterialTheme.typography.titleSmall, color = scheme.primary)
        }
    }
}

@Composable
private fun ActivityCalendar(
    days: List<DailyListening>,
    labels: List<String>,
    selected: Int,
    peak: Long,
    select: (Int) -> Unit,
) {
    val offset = days.first().date.dayOfWeek.value - 1
    val activityLocale = LocalConfiguration.current.locales[0]
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics {}) {
            for (day in DayOfWeek.values()) {
                Text(
                    day.getDisplayName(TextStyle.SHORT, activityLocale),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        for (week in 0 until days.size + offset step 7) {
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val index = week + column - offset
                    val day = days.getOrNull(index)
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                        return@repeat
                    }
                    val focused = index == selected
                    val today = index == days.lastIndex
                    val active = day.listenedMs > 0L
                    val color = when {
                        focused -> scheme.primary
                        active -> lerp(
                            scheme.surfaceContainerHighest, scheme.primaryContainer,
                            0.35f + 0.65f * day.listenedMs / peak,
                        )
                        else -> scheme.surfaceContainerHighest
                    }
                    val text = when {
                        focused -> scheme.onPrimary
                        today -> scheme.primary
                        active -> scheme.onPrimaryContainer
                        else -> scheme.onSurfaceVariant
                    }
                    val shape = if (focused) CircleShape else RoundedCornerShape(12.dp)
                    val description = stringResource(R.string.stats_point, labels[index], listeningTime(day.listenedMs))
                    Box(
                        modifier = Modifier.weight(1f).height(44.dp)
                            .clip(shape)
                            .selectable(focused, role = Role.RadioButton, onClick = { select(index) })
                            .semantics { contentDescription = description },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(40.dp).background(color, shape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                day.date.dayOfMonth.toString(), Modifier.clearAndSetSemantics {},
                                color = text, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (focused || today) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityHistogram(
    durations: List<Long>,
    labels: List<String>,
    selected: Int,
    peak: Long,
    detail: String,
    select: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val count = durations.size
    val onSelect by rememberUpdatedState(select)
    fun selectBar(x: Float, width: Int) {
        if (width > 0) onSelect((x / width * count).toInt().coerceIn(durations.indices))
    }
    Column(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(112.dp)
                .pointerInput(count) { detectTapGestures { selectBar(it.x, size.width) } }
                .pointerInput(count) { detectHorizontalDragGestures { change, _ -> selectBar(change.position.x, size.width) } }
                .semantics {
                    stateDescription = detail
                    progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..durations.lastIndex.toFloat(), count - 2)
                    setProgress {
                        select(it.roundToInt().coerceIn(durations.indices))
                        true
                    }
                },
        ) {
            val slot = size.width / count
            val width = minOf(20.dp.toPx(), slot * 0.72f)
            val radius = CornerRadius(width / 2)
            durations.forEachIndexed { index, value ->
                val left = slot * (index + 0.5f) - width / 2
                val focused = selected == index
                val rail = if (focused) scheme.primaryContainer else scheme.surfaceContainerHighest
                drawRoundRect(rail, Offset(left, 0f), Size(width, size.height), radius)
                if (value > 0L || focused) {
                    val bar = if (focused) scheme.primary else scheme.secondary
                    val height = if (value == 0L) 4.dp.toPx() else maxOf(6.dp.toPx(), size.height * value / peak)
                    drawRoundRect(bar, Offset(left, size.height - height), Size(width, height), radius)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val ticks = if (count == 24) listOf(0, 6, 12, 18, 23) else listOf(0, durations.lastIndex)
            for (index in ticks) {
                Text(
                    labels[index], style = MaterialTheme.typography.labelSmall,
                    color = if (index == selected) scheme.primary else scheme.onSurfaceVariant,
                )
            }
        }
    }
}
