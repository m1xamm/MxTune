package mxtune.app.ui.nav

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val NavbarTabs = MainTab.entries.filter { it.inNav }

@Composable
internal fun StandardNavbarTabs(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    enabled: Boolean,
    height: Dp,
    labelSpacing: Dp,
    motion: NavbarSelectionMotion,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val labelLines = if (LocalDensity.current.fontScale >= 1.3f) 2 else 1
    SlidingNavbarIndicator(
        selected = selected,
        flow = motion == NavbarSelectionMotion.Flow,
        enabled = enabled,
        onSelect = onSelect,
        color = scheme.secondaryContainer,
        modifier = modifier,
    ) { record, highlighted, dragging ->
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            NavbarTabs.forEach { tab ->
                val active = tab == selected
                val interaction = remember { MutableInteractionSource() }
                PressHaptics(interaction)
                val pressScale = navbarPressScale(interaction)
                val indicator by animateFloatAsState(
                    if (active && motion == NavbarSelectionMotion.Appear) 1f else 0f,
                    motionTween(if (active) 280 else 160, easing = FastOutSlowInEasing),
                    label = "standard-tab-indicator",
                )
                val iconColor by animateColorAsState(
                    if (highlighted(tab)) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    if (dragging) snap() else motionTween(185),
                    label = "standard-tab-icon",
                )
                val labelColor by animateColorAsState(
                    if (active) scheme.onSurface else scheme.onSurfaceVariant,
                    motionTween(185),
                    label = "standard-tab-label",
                )
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = height)
                        .selectable(
                            selected = active,
                            interactionSource = interaction,
                            indication = null,
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        )
                        .graphicsLayer {
                            scaleX = pressScale
                            scaleY = pressScale
                        }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(labelSpacing, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(56.dp).height(32.dp).onGloballyPositioned { record(tab, it) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.matchParentSize().graphicsLayer {
                                scaleX = indicator
                                alpha = indicator
                            }.clip(CircleShape).background(scheme.secondaryContainer),
                        )
                        Icon(
                            painterResource(tab.iconRes),
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        stringResource(tab.labelRes),
                        color = labelColor,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        minLines = labelLines,
                        maxLines = labelLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class CapsulePull(val position: Float, val stretch: Float, val grip: Float)

private data class CapsuleRelease(val pull: CapsulePull, val target: Int)

@Composable
internal fun CapsuleNavbarTabs(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    enabled: Boolean,
    height: Dp,
    options: NavbarStyleOptions,
    barShape: Shape,
) {
    val selectedIndex = NavbarTabs.indexOf(selected)
    val currentIndex by rememberUpdatedState(selectedIndex)
    val selectTab by rememberUpdatedState(onSelect)
    val tick = rememberTickHaptics()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf<Float?>(null) }
    var release by remember { mutableStateOf<CapsuleRelease?>(null) }
    val settling = release
    val rebound = remember(settling) { Animatable(0f) }
    LaunchedEffect(settling) {
        if (settling != null) {
            rebound.animateTo(1f, motionSpring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 430f))
            release = null
        }
    }
    val restingPosition = selectedIndex.coerceAtLeast(0).toFloat()
    val indicator by animateFloatAsState(
        targetValue = restingPosition,
        animationSpec = if (dragging != null || settling != null) snap() else motionTween(240, easing = FastOutSlowInEasing),
        label = "capsule-indicator",
    )
    val dragTail by animateFloatAsState(
        targetValue = dragging ?: restingPosition,
        animationSpec = if (dragging == null) snap() else motionSpring(stiffness = 300f),
        label = "capsule-drag-tail",
    )
    val dragGrip by animateFloatAsState(
        targetValue = if (dragging == null) 0f else 1f,
        animationSpec = motionTween(110, easing = FastOutSlowInEasing),
        label = "capsule-drag-grip",
    )
    val pullAt by rememberUpdatedState { position: Float ->
        CapsulePull(
            position = position,
            stretch = ((position - dragTail) * 0.42f).coerceIn(-0.22f, 0.22f),
            grip = 0.35f + dragGrip * 0.65f,
        )
    }
    val highlightedIndex = dragging?.roundToInt()?.coerceIn(NavbarTabs.indices) ?: selectedIndex
    val traveling = options.motion == NavbarSelectionMotion.Flow
    val travelingOpacity by animateFloatAsState(
        if (traveling && highlightedIndex >= 0) 1f else 0f,
        if (dragging == null) motionTween(150, easing = FastOutSlowInEasing) else snap(),
        label = "capsule-indicator-opacity",
    )
    val gesture = if (enabled && traveling) Modifier.pointerInput(rtl, tick) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = currentIndex
            val itemWidth = size.width.toFloat() / NavbarTabs.size
            if (start < 0 || itemWidth <= 0f) return@awaitEachGesture
            val downX = if (rtl) size.width - down.position.x else down.position.x
            if ((downX / itemWidth).toInt() != start) return@awaitEachGesture
            val anchor = downX - start * itemWidth
            val magnet = NavbarDragMagnet(NavbarTabs[start], tick)
            var target = start
            fun move(x: Float) {
                val logicalX = if (rtl) size.width - x else x
                val position = (logicalX - anchor) / itemWidth
                val bounded = position.coerceIn(0f, NavbarTabs.lastIndex.toFloat())
                target = bounded.roundToInt()
                val pulled = magnet.pull(logicalX - anchor, target * itemWidth, NavbarTabs[target], itemWidth) / itemWidth
                val resisted = pulled.coerceIn(0f, NavbarTabs.lastIndex.toFloat())
                dragging = resisted + ((position - bounded) * 0.25f).coerceIn(-0.18f, 0.18f)
            }
            var finished = false
            try {
                finished = awaitNavbarDrag(
                    down,
                    onStart = {
                        release = null
                        tick()
                    },
                    onMove = ::move,
                )
                if (finished && target != start) selectTab(NavbarTabs[target])
            } finally {
                dragging?.let { release = CapsuleRelease(pullAt(it), if (finished) target else start) }
                dragging = null
            }
        }
    } else Modifier
    val scheme = MaterialTheme.colorScheme
    val labelLines = if (LocalDensity.current.fontScale >= 1.3f) 2 else 1
    Box(Modifier.fillMaxWidth().then(gesture)) {
        BoxWithConstraints(Modifier.matchParentSize().clip(barShape)) {
            val tabWidth = maxWidth / NavbarTabs.size
            val normalWidth = (tabWidth - options.spacingDp.dp * 2).coerceAtLeast(tabWidth * 0.5f)
            val normalHeight = (maxHeight - options.indicatorVerticalInsetDp.dp * 2).coerceAtLeast(0.dp)
            val indicatorShape = RoundedCornerShape(options.indicatorRounding / 2)
            if (traveling || travelingOpacity > 0f) {
                val pull = dragging?.let(pullAt) ?: settling?.let {
                    val remaining = 1f - rebound.value
                    CapsulePull(
                        position = it.target + (it.pull.position - it.target) * remaining,
                        stretch = it.pull.stretch * remaining,
                        grip = it.pull.grip * remaining,
                    )
                } ?: CapsulePull(indicator, 0f, 0f)
                val width = (normalWidth * (1f - 0.08f * pull.grip) + tabWidth * abs(pull.stretch))
                    .coerceIn(0.dp, maxWidth)
                val indicatorHeight = (normalHeight * (1f - 0.16f * pull.grip - 0.3f * abs(pull.stretch)))
                    .coerceIn(0.dp, maxHeight)
                val center = tabWidth * (pull.position + 0.5f - pull.stretch * 0.5f)
                val left = (center - width / 2).coerceIn(0.dp, maxWidth - width)
                Box(
                    Modifier.align(Alignment.CenterStart).offset(x = left).size(width, indicatorHeight)
                        .graphicsLayer { alpha = travelingOpacity }
                        .clip(indicatorShape)
                        .themedBackground(scheme.secondaryContainer, GradientArea.Accents),
                )
            }
            if (options.motion == NavbarSelectionMotion.Appear) {
                NavbarTabs.indices.forEach { index ->
                    val localIndicator by animateFloatAsState(
                        if (index == selectedIndex && !traveling) 1f else 0f,
                        motionTween(if (index == selectedIndex) 280 else 160, easing = FastOutSlowInEasing),
                        label = "capsule-local-indicator",
                    )
                    if (localIndicator > 0f) {
                        Box(
                            Modifier.align(Alignment.CenterStart)
                                .offset(x = tabWidth * index + (tabWidth - normalWidth) / 2)
                                .size(normalWidth, normalHeight)
                                .graphicsLayer {
                                    scaleX = localIndicator
                                    alpha = localIndicator
                                }
                                .clip(indicatorShape)
                                .themedBackground(scheme.secondaryContainer, GradientArea.Accents),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            NavbarTabs.forEachIndexed { index, tab ->
                val interaction = remember { MutableInteractionSource() }
                PressHaptics(interaction)
                val pressScale = navbarPressScale(interaction)
                val content by animateColorAsState(
                    if (index == highlightedIndex) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    motionTween(160),
                    label = "capsule-tab-color",
                )
                Box(Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(min = height)
                            .selectable(
                                selected = index == selectedIndex,
                                interactionSource = interaction,
                                indication = null,
                                enabled = enabled,
                                role = Role.Tab,
                                onClick = {
                                    release = null
                                    onSelect(tab)
                                },
                            )
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(painterResource(tab.iconRes), null, Modifier.size(24.dp), tint = content)
                        Text(
                            stringResource(tab.labelRes),
                            color = content,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            minLines = labelLines,
                            maxLines = labelLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
