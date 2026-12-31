package mxtune.app.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import mxtune.app.history.DailyListening

internal val weekday: DateTimeFormatter
    @Composable get() {
        val locale = LocalConfiguration.current.locales[0]
        return remember(locale) { DateTimeFormatter.ofPattern("EE", locale) }
    }

@Composable
internal fun WeekPlot(
    days: List<DailyListening>,
    selected: Int,
    modifier: Modifier,
    expansion: () -> Float = { 1f },
    plotBounds: (() -> Rect)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val peak = days.maxOfOrNull { it.listenedMs }?.coerceAtLeast(1L) ?: 1L
    Canvas(modifier) {
        if (days.isEmpty()) return@Canvas
        val fraction = expansion()
        val area = plotBounds?.invoke() ?: Rect(Offset.Zero, size)
        if (area.isEmpty) return@Canvas
        inset(area.left, area.top, size.width - area.right, size.height - area.bottom) {
            val slot = size.width / days.size
            val width = minOf(slot * 0.72f, 32.dp.toPx())
            val radius = CornerRadius(width / 2f)
            days.forEachIndexed { index, day ->
                val focused = index == selected
                val x = slot * (index + 0.5f) - width / 2
                val rail = lerp(scheme.surfaceContainerHigh, scheme.onSurface, if (focused) 0.16f else 0.07f)
                drawRoundRect(rail, Offset(x, 0f), Size(width, size.height), radius)
                if (day.listenedMs > 0) {
                    val height = (size.height * day.listenedMs / peak).coerceIn(minOf(6.dp.toPx(), size.height), size.height)
                    val fill = if (focused) scheme.primary else lerp(scheme.onSurfaceVariant, scheme.tertiary, fraction)
                    drawRoundRect(fill, Offset(x, size.height - height), Size(width, height), radius)
                } else {
                    val dot = minOf(width * 0.22f, 4.dp.toPx())
                    drawCircle(
                        if (focused) scheme.primary else lerp(rail, scheme.onSurface, 0.4f),
                    dot, Offset(x + width / 2, size.height - width / 2),
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeekActivity(days: List<DailyListening>, target: StatisticsTransition?) {
    if (days.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    var selected by remember(days.first().date) { mutableIntStateOf(days.lastIndex) }
    val day = days[selected]
    val locale = LocalConfiguration.current.locales[0]
    val dayName = remember(locale) { DateTimeFormatter.ofPattern("d MMMM", locale) }
    val label = dayName.format(day.date)
    val value = listeningTime(day.listenedMs)
    var plot by remember { mutableStateOf(Rect.Zero) }
    fun select(x: Float, width: Int) {
        if (width > 0) selected = (x / width * days.size).toInt().coerceIn(days.indices)
    }
    Column(
        Modifier.fillMaxWidth()
            .pointerInput(days.size) {
                detectTapGestures { select(it.x, size.width) }
            }
            .pointerInput(days.size) {
                detectHorizontalDragGestures { change, _ -> select(change.position.x, size.width) }
            }
            .semantics {
                stateDescription = "$label, $value"
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..days.lastIndex.toFloat(), days.size - 2)
                setProgress {
                    selected = it.roundToInt().coerceIn(days.indices)
                    true
                }
            },
    ) {
        WeekPlot(
            days, selected,
            Modifier.fillMaxWidth().height(88.dp).measureStat { plot = it },
            expansion = target?.progress ?: { 1f },
            plotBounds = target?.let {
                {
                    val origin = it.source.bars
                    val p = it.progress()
                    val area = if (origin.isEmpty) plot else lerp(origin, plot, p)
                    area.translate(-plot.topLeft)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}) {
            days.forEachIndexed { index, item ->
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        weekday.format(item.date),
                        Modifier.fromStat(target, centered = true) {
                            val slot = weekdays.width / days.size
                            Rect(weekdays.left + slot * index, weekdays.top, weekdays.left + slot * (index + 1), weekdays.bottom)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (index == selected) colors.primary else colors.onSurfaceVariant,
                    )
                    Box(
                        Modifier.size(28.dp).revealStat(target).then(
                            if (index == selected) Modifier.background(colors.primary, CircleShape) else Modifier,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (index == selected) colors.onPrimary else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).revealStat(target),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = colors.primary, textAlign = TextAlign.End)
    }
}
