@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import mxtune.app.R
import mxtune.app.player.*
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val axes = listOf(Offset(-0.8660254f, 0.5f), Offset(0f, -1f), Offset(0.8660254f, 0.5f))
private infix fun Offset.dotProduct(other: Offset) = x * other.x + y * other.y
private val fineRanges = bandFrequencies.indices.map { it..it }

private fun valueText(steps: Int, fine: Boolean): String =
    (if (steps > 0) "+" else if (steps < 0) "−" else "") +
        (if (fine) abs(steps) / 2 else abs(steps)) + if (fine && steps % 2 != 0) ",5" else ""

@Composable
internal fun EqualizerEditor(fine: Boolean, settings: EqualizerSettings, prefs: SoundPreferences) {
    val ranges = if (fine) fineRanges else toneRanges
    val names = if (fine) bandFrequencies.map {
        if (it < 1000) stringResource(R.string.eq_hz, it) else stringResource(R.string.eq_khz, it / 1000)
    } else listOf(stringResource(R.string.eq_bass), stringResource(R.string.eq_middle), stringResource(R.string.eq_treble))
    var selected by rememberSaveable(fine) { mutableIntStateOf(if (fine) 5 else 0) }
    var dragging by remember { mutableStateOf(false) }
    var liveCurve by remember { mutableStateOf<EqualizerCurve?>(null) }
    val curve = liveCurve ?: settings.curve
    val limit = if (fine) MaxGainSteps else MaxToneLevel
    val values = if (fine) curve.steps else toneRanges.map { curve.toneLevel(it) }
    val resources = LocalResources.current
    val display = remember(fine, resources) {
        (-limit..limit).map { if (fine) resources.getString(R.string.eq_db, valueText(it, true)) else valueText(it, false) }
    }
    val labels = values.map { display[it + limit] }
    val rendered = values.map {
        if (dragging) rememberUpdatedState(it.toFloat())
        else animateFloatAsState(it.toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec())
    }
    val density = LocalDensity.current
    val inset = with(density) { 14.dp.toPx() }
    val gutter = with(density) { 18.dp.toPx() }
    val click = rememberClickHaptics()
    val tick = rememberTickHaptics()
    fun select(index: Int) {
        selected = index
        tick()
    }
    fun change(index: Int, steps: Int) {
        val next = if (fine) curve.adjust(ranges[index], steps) else curve.adjustTone(ranges[index], steps)
        if (next == curve) return
        click()
        prefs.save(settings.copy(enabled = true, curve = next, selectedName = null))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val plot = Modifier.widthIn(max = 480.dp).fillMaxWidth().height(288.dp)
            .padding(vertical = if (fine) 10.dp else 0.dp)
            .pointerInput(fine, inset) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val original = prefs.state.value.curve
                    val center = size.toSize().center + Offset(0f, if (fine) 0f else 4.dp.toPx())
                    val radius = minOf(size.width.toFloat(), 268.dp.toPx()) * 0.35f
                    val point = down.position - center
                    val index = if (fine) {
                        val x = (down.position.x - inset - gutter) / (size.width - inset * 2 - gutter)
                        (x * ranges.lastIndex).roundToInt().coerceIn(ranges.indices)
                    } else {
                        if (point.getDistance() < 12.dp.toPx()) return@awaitEachGesture
                        axes.indices.maxBy { axes[it] dotProduct point }
                    }
                    val range = ranges[index]
                    val initial = if (fine) original.level(range) else original.toneLevel(range)
                    val axis = if (fine) Offset(0f, -1f) else axes[index]
                    val travel = if (fine) size.height * 0.36f else radius * 0.38f
                    val origin = if (fine) 10.dp.toPx() else radius * 0.62f
                    val distance = abs((point dotProduct axis) - origin - travel * initial / limit)
                    val canDrag = if (fine) distance < 32.dp.toPx()
                        else (point - axis * (point dotProduct axis)).getDistance() < 28.dp.toPx() &&
                            point.getDistance() < radius + 20.dp.toPx()
                    if (canDrag) down.consume()
                    var moved = false
                    var lastStep = initial
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            val delta = pointer.position - down.position
                            if (!pointer.pressed) {
                                if (!moved) select(index)
                                pointer.consume()
                                break
                            }
                            if (!moved && delta.getDistance() > viewConfiguration.touchSlop) {
                                if (!canDrag) break
                                selected = index
                                moved = true
                                dragging = true
                            }
                            if (moved) {
                                val step = (initial + ((delta dotProduct axis) * limit / travel).roundToInt())
                                    .coerceIn(-limit, limit)
                                pointer.consume()
                                if (step == lastStep) continue
                                if (step == 0 || abs(step) == limit || lastStep * step < 0) click() else tick()
                                lastStep = step
                                val next = if (fine) original.adjust(range, step) else original.adjustTone(range, step)
                                liveCurve = next
                                prefs.preview(next)
                            }
                            if (!moved && canDrag) pointer.consume()
                        }
                    } finally {
                        if (moved) {
                            prefs.finishDrag()
                            liveCurve = null
                            dragging = false
                        }
                    }
                }
            }
        Box(plot) {
            if (fine) FineCurve(rendered, selected, dragging, settings.enabled, inset, gutter)
            else ToneWheel(rendered, selected, dragging, settings.enabled, names, labels)
            Row(Modifier.fillMaxSize()) {
                ranges.indices.forEach { index ->
                    Box(Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = names[index]
                        stateDescription = labels[index]
                        val divisor = if (fine) 2f else 1f
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            values[index] / divisor, -limit / divisor..limit / divisor, limit * 2 - 1,
                        )
                        setProgress {
                            change(index, (it * divisor).roundToInt())
                            true
                        }
                        onClick {
                            select(index)
                            true
                        }
                    })
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GainButton(false, fine, values[selected] > -limit) { change(selected, values[selected] - 1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val frequency = if (fine) names[selected] else stringResource(when (selected) {
                    0 -> R.string.eq_bass_range
                    1 -> R.string.eq_mid_range
                    else -> R.string.eq_high_range
                })
                Text(labels[selected], style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(frequency, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GainButton(true, fine, values[selected] < limit) { change(selected, values[selected] + 1) }
        }
    }
}

@Composable
private fun GainButton(plus: Boolean, fine: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val size = IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
    val pressedWidth = 60.dp
    val width by animateDpAsState(
        if (pressed) pressedWidth else size.width, MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val label = stringResource(when {
        fine && plus -> R.string.eq_increase
        fine -> R.string.eq_decrease
        plus -> R.string.eq_step_up
        else -> R.string.eq_step_down
    })
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shapes = IconButtonDefaults.shapes(pressedShape = RoundedCornerShape(16.dp)),
        modifier = Modifier.width(pressedWidth)
            .wrapContentWidth(if (plus) Alignment.End else Alignment.Start)
            .minimumInteractiveComponentSize()
            .size(width, size.height)
            .semantics { contentDescription = label },
    ) {
        val ink = LocalContentColor.current
        Canvas(Modifier.size(24.dp)) {
            val half = 7.dp.toPx()
            val stroke = 2.dp.toPx()
            drawLine(ink, center - Offset(half, 0f), center + Offset(half, 0f), stroke, StrokeCap.Round)
            if (plus) drawLine(ink, center - Offset(0f, half), center + Offset(0f, half), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun ToneWheel(
    levels: List<State<Float>>,
    selected: Int,
    dragging: Boolean,
    enabled: Boolean,
    names: List<String>,
    labels: List<String>,
) {
    val colors = MaterialTheme.colorScheme
    val focus = axes.indices.map {
        animateFloatAsState(if (selected == it) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec())
    }
    val pressed by animateFloatAsState(if (dragging) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec())
    val contour = remember { Path() }
    val contourLevels = levels.map {
        animateFloatAsState(it.value / MaxToneLevel, MaterialTheme.motionScheme.fastSpatialSpec())
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val hub = center + Offset(0f, 4.dp.toPx())
            val radius = minOf(size.width, 268.dp.toPx()) * 0.35f
            val track = androidx.compose.ui.graphics.lerp(colors.surfaceContainerHigh, colors.onSurfaceVariant, 0.14f)
            val surface = if (enabled) colors.primaryContainer else
                androidx.compose.ui.graphics.lerp(track, colors.secondary, 0.32f)
            val order = intArrayOf(1, 2, 0)
            contour.reset()
            for (i in order.indices) {
                val a = order[i]
                val b = order[(i + 1) % 3]
                val from = axes[a]
                val to = axes[b]
                val tangentA = Offset(-from.y, from.x)
                val tangentB = Offset(-to.y, to.x)
                val gainA = contourLevels[a].value.coerceIn(-1f, 1f)
                val gainB = contourLevels[b].value.coerceIn(-1f, 1f)
                val tipA = hub + from * (radius * (0.62f + 0.38f * gainA) + 23.dp.toPx())
                val tipB = hub + to * (radius * (0.62f + 0.38f * gainB) + 23.dp.toPx())
                val bulgeA = (43f + 15f * gainA + 3f * focus[a].value).dp.toPx()
                val bulgeB = (43f + 15f * gainB + 3f * focus[b].value).dp.toPx()
                val neck = hub + (from + to) * (radius * (0.51f + 0.10f * (gainA + gainB)))
                val slope = (to - from) * (radius * (0.18f + 0.025f * (gainA + gainB)))
                val first = tipA + tangentA * bulgeA
                val second = neck - slope
                val third = neck + slope
                val fourth = tipB - tangentB * bulgeB
                if (i == 0) contour.moveTo(tipA.x, tipA.y)
                contour.cubicTo(first.x, first.y, second.x, second.y, neck.x, neck.y)
                contour.cubicTo(third.x, third.y, fourth.x, fourth.y, tipB.x, tipB.y)
            }
            contour.close()
            drawPath(contour, surface)
            for (axis in axes) {
                drawLine(track, hub, hub + axis * radius, 24.dp.toPx(), StrokeCap.Round)
            }
            axes.forEachIndexed { index, axis ->
                val level = levels[index].value.coerceIn(-MaxToneLevel.toFloat(), MaxToneLevel.toFloat())
                val zero = hub + axis * (radius * 0.62f)
                val node = zero + axis * (radius * 0.38f * level / MaxToneLevel)
                val emphasis = focus[index].value.coerceIn(0f, 1f)
                val ink = if (enabled) androidx.compose.ui.graphics.lerp(colors.secondary, colors.primary, emphasis)
                    else colors.onSurfaceVariant
                val handle = (13f + 3f * emphasis + 2f * emphasis * pressed).dp.toPx()
                drawLine(ink, zero, node, 12.dp.toPx(), StrokeCap.Round)
                for (tick in -MaxToneLevel..MaxToneLevel) {
                    val mark = zero + axis * (radius * 0.38f * tick / MaxToneLevel)
                    val filled = tick * level >= 0 && abs(tick) <= abs(level)
                    val tint = if (filled) track else colors.onSurfaceVariant
                    drawCircle(tint, if (tick == 0) 2.dp.toPx() else 1.dp.toPx(), mark)
                }
                drawCircle(track, handle + 2.dp.toPx(), node)
                drawCircle(ink, handle, node)
            }
        }
        names.forEachIndexed { index, name ->
            val color = if (index == selected && enabled) colors.primary else colors.onSurface
            if (index == 1) {
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, style = MaterialTheme.typography.labelLarge, color = color)
                    Text(labels[index], style = MaterialTheme.typography.labelLarge, color = color)
                }
            } else {
                val align = if (index == 0) Alignment.BottomStart else Alignment.BottomEnd
                Column(
                    Modifier.align(align).fillMaxWidth(0.4f).padding(bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(name, style = MaterialTheme.typography.labelLarge, color = color)
                    Text(labels[index], style = MaterialTheme.typography.labelLarge, color = color)
                }
            }
        }
    }
}

@Composable
private fun FineCurve(
    levels: List<State<Float>>,
    selected: Int,
    dragging: Boolean,
    enabled: Boolean,
    inset: Float,
    gutter: Float,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (enabled) colors.primary else colors.onSurfaceVariant
    FineGrid(selected, ink, inset, gutter)
    val activeSize by animateFloatAsState(if (dragging) 12f else 9f, MaterialTheme.motionScheme.fastSpatialSpec())
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val y = center.y - 10.dp.toPx()
        val half = size.height * 0.36f
        val dx = (size.width - 2 * inset - gutter) / levels.lastIndex
        val steps = levels.map { it.value.coerceIn(-24f, 24f) }
        translate(left = gutter) {
            drawResponse(steps, ink, inset, MaxGainSteps.toFloat(), y, half, dx)
        }
        steps.forEachIndexed { i, step ->
            val point = Offset(gutter + inset + dx * i, y - half * step / MaxGainSteps)
            val radius = if (i == selected) activeSize.dp.toPx() else 5.dp.toPx()
            drawCircle(colors.surfaceContainerHigh, radius + 2.dp.toPx(), point)
            drawCircle(ink, radius, point)
            if (i == selected) drawCircle(colors.surfaceContainerHigh, 3.dp.toPx(), point)
        }
    }
}

@Composable
private fun FineGrid(selected: Int, ink: Color, inset: Float, gutter: Float) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val frequencies = bandFrequencies.map { if (it < 1000) it.toString() else stringResource(R.string.eq_k, it / 1000) }
    val scale = (-2..2).map { if (it == 0) it.toString() else stringResource(R.string.eq_axis, it * -6) }
    val labels = remember(measurer, style, frequencies) { frequencies.map { measurer.measure(it, style) } }
    val scaleLabels = remember(measurer, style, scale) { scale.map { measurer.measure(it, style) } }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val y = center.y - 10.dp.toPx()
        val half = size.height * 0.36f
        val dx = (size.width - 2 * inset - gutter) / labels.lastIndex
        val grid = colors.onSurfaceVariant.copy(alpha = 0.16f)
        for (line in -2..2) {
            val h = y + line * half / 2
            drawLine(if (line == 0) colors.onSurfaceVariant.copy(alpha = 0.42f) else grid,
                Offset(inset + gutter, h), Offset(size.width - inset, h), 1.dp.toPx())
            val tick = scaleLabels[line + 2]
            drawText(tick, colors.onSurfaceVariant, Offset(gutter - tick.size.width, h - tick.size.height / 2f))
        }
        labels.forEachIndexed { i, label ->
            val x = gutter + inset + dx * i
            if (i == selected) drawLine(ink, Offset(x, y - half), Offset(x, y + half), 1.dp.toPx())
            if (label.size.width > dx - 2.dp.toPx() && i % 2 != 0 && i != selected) return@forEachIndexed
            drawText(label, if (i == selected) ink else colors.onSurfaceVariant,
                Offset(x - label.size.width / 2f, y + half + 14.dp.toPx()))
        }
    }
}

internal fun DrawScope.drawResponse(
    levels: List<Number>,
    ink: Color,
    inset: Float,
    scale: Float,
    y: Float = center.y,
    half: Float = center.y - 1.dp.toPx(),
    dx: Float = (size.width - 2 * inset) / levels.lastIndex,
) {
    fun height(i: Int) = y - half * (levels[i].toFloat() / scale).coerceIn(-1f, 1f)
    fun slope(i: Int): Float {
        if (i == 0 || i == levels.lastIndex) return 0f
        val left = height(i) - height(i - 1)
        val right = height(i + 1) - height(i)
        return if (left * right <= 0) 0f else 2 * left * right / (left + right)
    }
    val path = Path()
    path.moveTo(inset, height(0))
    for (i in 1..levels.lastIndex) {
        val x = inset + i * dx
        path.cubicTo(x - 2 * dx / 3, height(i - 1) + slope(i - 1) / 3,
            x - dx / 3, height(i) - slope(i) / 3, x, height(i))
    }
    drawPath(path, ink, style = Stroke(if (size.height < 32.dp.toPx()) 2.dp.toPx() else 3.dp.toPx(), cap = StrokeCap.Round))
    if (size.height >= 32.dp.toPx()) {
        path.lineTo(inset + dx * levels.lastIndex, y)
        path.lineTo(inset, y)
        path.close()
        drawPath(path, ink.copy(alpha = 0.12f))
    }
}
