package mxtune.app.ui.nav

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun navbarPressScale(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) pressTarget(0.94f) else 1f,
        animationSpec = motionTween(if (pressed) 95 else 220, easing = FastOutSlowInEasing, overshoot = true),
        label = "navbar-tab-press",
    ).value
}

internal suspend fun AwaitPointerEventScope.awaitNavbarDrag(
    down: PointerInputChange,
    onStart: () -> Unit,
    onMove: (Float) -> Unit,
): Boolean {
    val grabbed = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
        ?: return false
    onStart()
    onMove(grabbed.position.x)
    return horizontalDrag(grabbed.id) { change ->
        onMove(change.position.x)
        change.consume()
    }
}

internal class NavbarDragMagnet(
    start: MainTab,
    private val onCapture: () -> Unit,
) {
    private var captured: MainTab? = start

    fun pull(position: Float, center: Float, tab: MainTab, tabSpacing: Float): Float {
        if (tabSpacing <= 0f) return position
        val radius = tabSpacing * 0.36f
        val offset = center - position
        val distance = abs(offset)
        val captureRadius = radius * 0.625f
        if (captured != tab || distance > radius * 1.15f) captured = null
        if (captured == null && distance <= captureRadius) {
            captured = tab
            onCapture()
        }
        val closeness = ((radius - distance) / (radius - captureRadius)).coerceIn(0f, 1f)
        val attraction = closeness * closeness * (3f - 2f * closeness)
        return position + offset * attraction
    }
}

@Composable
internal fun animateNavbarBounds(target: Rect?, direct: Boolean, dragPosition: Rect? = null): State<Rect> {
    var previous by remember { mutableStateOf<Rect?>(null) }
    val animated = animateRectAsState(
        targetValue = dragPosition ?: target ?: previous ?: Rect.Zero,
        animationSpec = if (previous == null || direct) snap()
        else motionSpring(dampingRatio = 0.88f, stiffness = 510f),
        label = "navbar-indicator-bounds",
    )
    SideEffect { if (target != null) previous = target }
    return animated
}

@Composable
internal fun SlidingNavbarIndicator(
    selected: MainTab,
    flow: Boolean,
    enabled: Boolean,
    onSelect: (MainTab) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable ((MainTab, LayoutCoordinates) -> Unit, (MainTab) -> Boolean, Boolean) -> Unit,
) {
    var owner by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val bounds = remember { mutableStateMapOf<MainTab, Rect>() }
    var dragged by remember { mutableStateOf<Rect?>(null) }
    val currentTab by rememberUpdatedState(selected)
    val selectTab by rememberUpdatedState(onSelect)
    val tick = rememberTickHaptics()
    val dragPosition = if (flow && enabled) dragged else null
    val target = if (flow) bounds[selected] else null
    val animatedPosition by animateNavbarBounds(target, direct = dragPosition != null, dragPosition = dragPosition)
    val opacity by animateFloatAsState(
        targetValue = if (flow && target != null) 1f else 0f,
        animationSpec = motionTween(150, easing = FastOutSlowInEasing),
        label = "navbar-indicator-opacity",
    )
    val gesture = if (enabled && flow) Modifier.pointerInput(tick) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = currentTab
            val startingBounds = bounds[start] ?: return@awaitEachGesture
            if (startingBounds.width <= 0f || !startingBounds.inflate(8.dp.toPx()).contains(down.position)) {
                return@awaitEachGesture
            }
            val destinations = bounds.toMap()
            val tabSpacing = destinations.mapValues { (tab, slot) ->
                destinations.entries.asSequence().filter { it.key != tab }
                    .minOfOrNull { abs(it.value.center.x - slot.center.x) } ?: slot.width
            }
            val grip = down.position.x - startingBounds.center.x
            val width = startingBounds.width
            val magnet = NavbarDragMagnet(start, tick)
            var destination = start
            try {
                val finished = awaitNavbarDrag(down, onStart = tick) { x ->
                    val center = x - grip
                    val nearest = destinations.minBy { (_, slot) -> abs(slot.center.x - center) }
                    destination = nearest.key
                    val pulled = magnet.pull(center, nearest.value.center.x, destination, tabSpacing.getValue(destination))
                    val left = (pulled - width / 2).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
                    dragged = Rect(left, startingBounds.top, left + width, startingBounds.bottom)
                }
                if (finished && currentTab == start && destination != start) selectTab(destination)
            } finally {
                dragged = null
            }
        }
    } else Modifier
    Box(modifier.onGloballyPositioned { owner = it }.then(gesture)) {
        if (flow || opacity > 0f) {
            NavbarIndicator(color, Modifier.matchParentSize().graphicsLayer { alpha = opacity }) {
                dragPosition ?: animatedPosition
            }
        }
        content(
            { tab, coordinates ->
                owner?.takeIf { it.isAttached && coordinates.isAttached }?.let {
                    bounds[tab] = it.localBoundingBoxOf(coordinates, clipBounds = false)
                }
            },
            { tab -> dragPosition?.let { pill -> bounds[tab]?.center?.let(pill::contains) == true } ?: (tab == selected) },
            dragPosition != null,
        )
    }
}

@Composable
internal fun NavbarIndicator(color: Color, modifier: Modifier, bounds: () -> Rect) {
    Layout(
        content = { Box(Modifier.clip(CircleShape).themedBackground(color, GradientArea.Accents)) },
        modifier = modifier,
    ) { measurables, constraints ->
        val position = bounds()
        val left = position.left.roundToInt().coerceIn(0, constraints.maxWidth)
        val top = position.top.roundToInt().coerceIn(0, constraints.maxHeight)
        val right = position.right.roundToInt().coerceIn(left, constraints.maxWidth)
        val bottom = position.bottom.roundToInt().coerceIn(top, constraints.maxHeight)
        val indicator = measurables.single().measure(Constraints.fixed(right - left, bottom - top))
        layout(constraints.maxWidth, constraints.maxHeight) { indicator.place(left, top) }
    }
}
