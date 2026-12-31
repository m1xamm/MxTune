package mxtune.app.ui.history

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.BackCancelSpec
import mxtune.app.ui.BackPreview
import mxtune.app.ui.SheetCorner
import mxtune.app.ui.backPreviewOffset
import mxtune.app.ui.displayCornerRadius
import mxtune.app.ui.player.ContainerShape
import mxtune.app.ui.player.PlayerBackdrop
import mxtune.app.ui.player.previewTransform
import mxtune.app.ui.playerMorphSpec
import mxtune.app.ui.topbar.MxTopBar
import mxtune.app.ui.topbar.MxTopBarAction

internal class StatisticsMorph {
    var visible by mutableStateOf(false)
        private set
    var card by mutableStateOf(Rect.Zero)
    var heading by mutableStateOf(Rect.Zero)
    var time by mutableStateOf(Rect.Zero)
    var plays by mutableStateOf(Rect.Zero)
    var bars by mutableStateOf(Rect.Zero)
    var weekdays by mutableStateOf(Rect.Zero)

    fun open() {
        visible = true
    }

    fun dismiss() {
        visible = false
    }
}

internal class StatisticsTransition(val source: StatisticsMorph, val progress: () -> Float)

internal fun Modifier.measureStat(update: (Rect) -> Unit) = onGloballyPositioned {
    update(Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())))
}

@Composable
internal fun Modifier.fromStat(
    transition: StatisticsTransition?,
    centered: Boolean = false,
    origin: StatisticsMorph.() -> Rect,
): Modifier {
    if (transition == null) return this
    var destination by remember { mutableStateOf(Rect.Zero) }
    return measureStat { destination = it }.drawWithContent {
        val p = transition.progress()
        val start = transition.source.origin()
        if (p == 1f || start.isEmpty || destination.isEmpty) {
            drawContent()
        } else {
            val ratio = start.height / destination.height
            val left = if (centered) start.center.x - destination.width * ratio / 2f else start.left
            val pos = lerp(Offset(left, start.top), destination.topLeft, p) - destination.topLeft
            val factor = lerp(ratio, 1f, p)
            translate(pos.x, pos.y) {
                scale(factor, Offset.Zero) { this@drawWithContent.drawContent() }
            }
        }
    }
}

internal fun Modifier.revealStat(transition: StatisticsTransition?, start: Float = 0.55f): Modifier =
    if (transition == null) this else graphicsLayer {
        alpha = ((transition.progress() - start) / (1f - start)).coerceIn(0f, 1f)
    }

@Composable
internal fun StatisticsOverlay(origin: StatisticsMorph, backdrop: HazeState, backEnabled: Boolean) {
    val motion = remember { Animatable(0f) }
    val transition = remember { StatisticsTransition(origin) { motion.value } }
    var closing by remember { mutableStateOf(false) }
    var root by remember { mutableStateOf(Rect.Zero) }
    val preview = remember { mutableFloatStateOf(0f) }
    var displacement by remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    val density = LocalDensity.current
    val corner = remember(context) { displayCornerRadius(context) }
    val colors = MaterialTheme.colorScheme
    val close = { closing = true }

    LaunchedEffect(closing) {
        if (closing) {
            val start = preview.floatValue
            val offset = displacement
            val spec = playerMorphSpec(motion.value)
            coroutineScope {
                if (start != 0f) launch {
                    animate(1f, 0f, animationSpec = spec) { fraction, _ ->
                        preview.floatValue = start * fraction
                        displacement = offset * fraction
                    }
                }
                motion.animateTo(0f, spec)
            }
            origin.dismiss()
        } else {
            motion.animateTo(1f, playerMorphSpec())
        }
    }
    PredictiveBackHandler(enabled = backEnabled && !closing) { events ->
        val gesture = BackPreview()
        try {
            events.collect { event ->
                gesture.update(event)
                preview.floatValue = gesture.progress
                displacement = backPreviewOffset(
                    gesture.progress, gesture.fromRight, gesture.verticalDrag, root.width, root.height, density,
                )
            }
            close()
        } catch (_: CancellationException) {
            val start = preview.floatValue
            val offset = displacement
            animate(1f, 0f, animationSpec = BackCancelSpec) { fraction, _ ->
                preview.floatValue = start * fraction
                displacement = offset * fraction
            }
        }
    }
    BackHandler(enabled = backEnabled && !closing && Build.VERSION.SDK_INT < 34, onBack = close)

    Box(Modifier.fillMaxSize().measureStat { root = it }) {
        val p = motion.value
        PlayerBackdrop(p, preview, backdrop, fromMini = false, sharesMiniSurface = false)
        Box(
            Modifier.fillMaxSize().previewTransform(preview, p, corner, displacement.x, displacement.y)
                .graphicsLayer {
                    val rect = lerp(origin.card.translate(-root.topLeft), Rect(Offset.Zero, size), p)
                    val top = lerp(4.dp.toPx(), corner.toPx(), p)
                    val bottom = lerp(20.dp.toPx(), corner.toPx(), p)
                    shape = ContainerShape(rect, top, top, bottom, bottom)
                    clip = p < 1f
                }
                .background(lerp(colors.surfaceContainerHigh, colors.surfaceDim, FastOutSlowInEasing.transform(p))),
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.revealStat(transition, 0.84f)) {
                    MxTopBar(
                        title = stringResource(R.string.settings_statistics),
                        leftAction = MxTopBarAction(R.drawable.ic_arrow_back, stringResource(R.string.search_back), onClick = close),
                        rightActions = emptyList(),
                    )
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f)
                        .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)),
                ) {
                    Box(Modifier.matchParentSize().revealStat(transition)
                        .themedBackground(colors.surfaceContainer, GradientArea.Surfaces))
                    StatisticsScreen(transition)
                }
            }
        }
    }
}
