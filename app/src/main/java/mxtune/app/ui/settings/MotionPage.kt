package mxtune.app.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.theme.Curve
import mxtune.app.theme.Effects
import mxtune.app.theme.MotionPreset
import mxtune.app.theme.MotionSettings
import mxtune.app.theme.motionTween
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.movingBlur

@Composable
internal fun MotionPage() {
    val motion = Effects.motion
    SettingsList {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EffectGroup(R.string.effects_motion, motion.enabled, { Effects.update(motion.copy(enabled = it)) }) {
                NavbarSlider(
                    stringResource(R.string.effects_speed), stringResource(R.string.effects_factor, motion.factor),
                    motion.speed, 200, minimum = 50,
                ) { Effects.update(motion.copy(speed = it)) }
            }
            if (motion.enabled) {
                CurveEditor(motion)
                PlayerTiles(
                    options = MotionPreset.entries,
                    current = motion.preset,
                    label = { stringResource(it.label()) },
                    graphic = { preset, color -> CurveIcon(preset.curve ?: motion.custom, color) },
                    columns = 3,
                    onChoose = { Effects.update(motion.copy(preset = it)) },
                )
            }
            NavbarReset(motion, MotionSettings(), Effects::update)
        }
    }
}

private fun MotionPreset.label() = when (this) {
    MotionPreset.Original -> R.string.effects_curve_original
    MotionPreset.Smooth -> R.string.effects_curve_smooth
    MotionPreset.Quick -> R.string.effects_curve_quick
    MotionPreset.Elastic -> R.string.effects_curve_elastic
    MotionPreset.Linear -> R.string.effects_curve_linear
    MotionPreset.Custom -> R.string.effects_curve_custom
}

private fun curvePath(start: Offset, first: Offset, second: Offset, end: Offset) = Path().apply {
    moveTo(start.x, start.y)
    cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
}

@Composable
private fun CurveIcon(curve: Curve, color: Color) {
    Canvas(Modifier.size(34.dp, 22.dp)) {
        fun point(x: Float, y: Float) = Offset(x * size.width, (0.91f - 0.76f * y) * size.height)
        drawPath(
            curvePath(point(0f, 0f), point(curve.x1, curve.y1), point(curve.x2, curve.y2), point(1f, 1f)),
            color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun CurveEditor(motion: MotionSettings) {
    var draft by remember { mutableStateOf<Curve?>(null) }
    val curve = draft ?: motion.curve
    val current by rememberUpdatedState(motion)
    val colors = MaterialTheme.colorScheme
    val time = remember { Animatable(1f) }
    var replay by remember { mutableIntStateOf(0) }
    val dragging = draft != null
    LaunchedEffect(motion, replay, dragging) {
        if (dragging) return@LaunchedEffect
        time.snapTo(0f)
        time.animateTo(1f, tween(motion.duration(720), easing = LinearEasing))
    }
    fun edit(first: Boolean, x: Float, y: Float) {
        val next = if (first) current.curve.copy(x1 = x, y1 = y) else current.curve.copy(x2 = x, y2 = y)
        Effects.update(current.copy(preset = MotionPreset.Custom, custom = next))
    }
    val actions = buildList {
        for (first in listOf(true, false)) {
            val name = stringResource(if (first) R.string.effects_curve_start else R.string.effects_curve_end)
            for ((i, label) in listOf(R.string.effects_left, R.string.effects_right, R.string.effects_up, R.string.effects_down).withIndex()) {
                add(CustomAccessibilityAction(name + " " + stringResource(label)) {
                    val x = if (first) curve.x1 else curve.x2
                    val y = if (first) curve.y1 else curve.y2
                    val dx = if (i == 0) -0.05f else if (i == 1) 0.05f else 0f
                    val dy = if (i == 2) 0.05f else if (i == 3) -0.05f else 0f
                    edit(first, (x + dx).coerceIn(0f, 1f), (y + dy).coerceIn(-0.4f, 1.4f))
                    true
                })
            }
        }
    }
    SettingsCard(bottomPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.effects_curve), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
            )
            MxIconButton(R.drawable.ic_play_arrow, stringResource(R.string.effects_replay), { replay++ }, emphasized = true)
        }
        Canvas(
            Modifier.fillMaxWidth().height(148.dp)
                .semantics { customActions = actions }
                .pointerInput(Unit) {
                    val pad = 18.dp.toPx()
                    val width = size.width - 2 * pad
                    val height = (size.height - 2 * pad) / 1.8f
                    fun point(x: Float, y: Float) = Offset(pad + x * width, pad + (1.4f - y) * height)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val c = current.curve
                        val a = point(c.x1, c.y1)
                        val b = point(c.x2, c.y2)
                        val first = (a - down.position).getDistanceSquared() <= (b - down.position).getDistanceSquared()
                        val start = if (first) a else b
                        if ((start - down.position).getDistance() > 26.dp.toPx()) return@awaitEachGesture
                        down.consume()
                        val finished = drag(down.id) { change ->
                            change.consume()
                            val position = start + (change.position - down.position)
                            val x = ((position.x - pad) / width).coerceIn(0f, 1f)
                            val y = (1.4f - (position.y - pad) / height).coerceIn(-0.4f, 1.4f)
                            draft = if (first) c.copy(x1 = x, y1 = y) else c.copy(x2 = x, y2 = y)
                        }
                        if (finished) {
                            draft?.let { Effects.update(current.copy(preset = MotionPreset.Custom, custom = it)) }
                            replay++
                        }
                        draft = null
                    }
                },
        ) {
            val pad = 18.dp.toPx()
            fun point(x: Float, y: Float) = Offset(
                pad + x * (size.width - pad * 2f),
                pad + (1.4f - y) * (size.height - pad * 2f) / 1.8f,
            )
            val a = point(0f, 0f)
            val b = point(1f, 1f)
            val c = point(curve.x1, curve.y1)
            val d = point(curve.x2, curve.y2)
            for (i in 0..4) {
                val v = i / 4f
                drawLine(colors.outlineVariant, point(v, 0f), point(v, 1f), 0.5.dp.toPx())
                drawLine(colors.outlineVariant, point(0f, v), point(1f, v), 0.5.dp.toPx())
            }
            drawLine(colors.secondary, a, c, 1.5.dp.toPx())
            drawLine(colors.secondary, b, d, 1.5.dp.toPx())
            drawPath(curvePath(a, c, d, b), colors.primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            for (control in listOf(c, d)) {
                drawCircle(colors.secondary, 9.dp.toPx(), control)
                drawCircle(colors.surface, 4.dp.toPx(), control)
            }
            val t = if (dragging) 0.5f else time.value
            val y = curve.easing.transform(t)
            drawCircle(colors.primary, 5.dp.toPx(), point(t, y))
            val rail = size.height - 5.dp.toPx()
            val inset = size.width * 0.12f
            drawLine(colors.secondaryContainer, Offset(inset, rail), Offset(size.width - inset, rail), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(colors.primary, 5.dp.toPx(), Offset(inset + (size.width - inset * 2f) * y, rail))
        }
        Text(
            stringResource(R.string.effects_curve_hint), Modifier.padding(top = 10.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun TrackEffectPreview(track: Track?) {
    val details = Effects.details
    var replay by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(details, replay) {
        progress.snapTo(0f)
        progress.animateTo(1f, motionTween(380))
    }
    val offset = with(LocalDensity.current) { 96.dp.toPx() } * (1f - progress.value)
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))) {
                key(details, replay) {
                    Row(
                        Modifier.graphicsLayer { translationY = offset }.movingBlur(offset = offset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))) {
                            TrackArtwork(
                                track,
                                Modifier.size(48.dp).graphicsLayer {
                                    if (details.parallax.enabled) {
                                        val zoom = details.parallax.strength * 0.0028f
                                        scaleX = 1f + zoom
                                        scaleY = scaleX
                                        translationY = -zoom * size.height * (0.5f - progress.value)
                                    }
                                },
                                iconSize = 24.dp,
                            )
                        }
                        Text(
                            track?.title ?: stringResource(R.string.font_preview),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            MxIconButton(R.drawable.ic_play_arrow, stringResource(R.string.effects_replay), { replay++ }, emphasized = true)
        }
    }
}
