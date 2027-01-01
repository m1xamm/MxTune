package mxtune.app.ui.nav

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import mxtune.app.R
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val NavMiniGap = 2.dp
private val NavAboveGap = 8.dp
private val NavbarOuterCorner = 28.dp
internal val NavVerticalPadding = 8.dp
private val ExpandedPlayerMargin = 16.dp
private val ExpandedPlayerMaxWidth = 420.dp
internal val ExpandedMiniPlayerBottomSpace = MiniExpandedHeight + NavAboveGap
private val ActiveSlotPadding = 8.dp
private val InactiveSlotPadding = 10.dp
private val ActivePillPadding = 10.dp
private val IconLabelGap = 6.dp
private val NavIconSize = 24.dp
private val BarEndPadding = 6.dp
private const val ColorMillis = 220
private const val MiniRevealMillis = 260
private const val SpatialStiffness = 260f
private const val StyleMotionMillis = 340
internal const val PreviewTrackMotionMillis = 320

private fun spatialSpring() =
    motionSpring<Dp>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = SpatialStiffness)

@Composable
internal fun MxBottomNav(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    miniPlayer: (@Composable (Shape?) -> Unit)? = null,
    miniVisible: Boolean = miniPlayer != null,
    miniPosition: MiniPlayerPosition = MiniPlayerPosition.Right,
    miniStyle: MiniPlayerStyle = MiniPlayerStyle.Separate,
    appearance: NavbarAppearance = NavbarAppearance(),
    navbarLayout: NavbarLayoutSettings = NavbarLayoutSettings(),
    preview: Boolean = false,
    previewTabsInteractive: Boolean = false,
    previewReferenceWidth: Dp? = null,
    animatePreviewPosition: Boolean = false,
    previewDragCenter: () -> Offset = { Offset.Zero },
    previewDragFraction: () -> Float = { 0f },
) {
    val style = navbarLayout.style
    val options = navbarLayout.options
    val docked = style == NavbarStyle.Docked
    val styleTransition = updateTransition(style, label = "navbar-style")
    val dockedFraction by styleTransition.animateFloat(
        transitionSpec = { motionTween(StyleMotionMillis, easing = FastOutSlowInEasing) },
        label = "navbar-docking",
    ) { if (it == NavbarStyle.Docked) 1f else 0f }
    val modernFraction by styleTransition.animateFloat(
        transitionSpec = { motionTween(StyleMotionMillis, easing = FastOutSlowInEasing) },
        label = "navbar-compact-width",
    ) { if (it == NavbarStyle.Modern) 1f else 0f }
    val systemInsets = WindowInsets.navigationBars
    val systemBottom = if (preview) 0.dp else systemInsets.asPaddingValues().calculateBottomPadding()
    val surfaceInset = systemBottom * dockedFraction
    val topPadding by animateDpAsState(
        navbarLayout.topPadding, motionTween(StyleMotionMillis, easing = FastOutSlowInEasing), label = "navbar-top",
    )
    val bottomPadding by animateDpAsState(
        navbarLayout.bottomPadding, motionTween(StyleMotionMillis, easing = FastOutSlowInEasing), label = "navbar-bottom",
    )
    val barHeight by animateDpAsState(
        options.heightDp.dp, motionTween(StyleMotionMillis, easing = FastOutSlowInEasing), label = "navbar-height",
    )
    val outerCorner by styleTransition.animateDp(
        transitionSpec = { motionTween(StyleMotionMillis, easing = FastOutSlowInEasing) },
        label = "navbar-corners",
    ) { variant ->
        when (variant) {
            NavbarStyle.Docked -> 0.dp
            NavbarStyle.Floating -> 20.dp
            else -> (navbarLayout.profiles[variant] ?: variant.defaults).heightDp.dp / 2
        }
    }
    val floatingFraction by animateFloatAsState(
        targetValue = if (style == NavbarStyle.Floating || style == NavbarStyle.Capsule) {
            options.width / 100f
        } else NavbarStyle.Floating.defaults.width / 100f,
        animationSpec = motionTween(StyleMotionMillis, easing = FastOutSlowInEasing),
        label = "navbar-floating-width",
    )
    val buttonsEnabled = !preview || previewTabsInteractive
    var modernDragging by remember { mutableStateOf(false) }
    val startEdgePadding by
        animateDpAsState(
            targetValue = if (selected == MainTab.Home && !modernDragging) 0.dp else BarEndPadding,
            animationSpec = spatialSpring(),
            label = "nav-start-edge",
        )
    val endEdgePadding by
        animateDpAsState(
            targetValue = if (selected == MainTab.Search && !modernDragging) 0.dp else BarEndPadding,
            animationSpec = spatialSpring(),
            label = "nav-end-edge",
        )
    val modernOptions = navbarLayout.profiles[NavbarStyle.Modern] ?: NavbarStyle.Modern.defaults
    val textMeasurer = rememberTextMeasurer()
    val currentLabel = if (selected.inNav) stringResource(selected.labelRes) else ""
    val labelWidth = if (currentLabel.isEmpty()) 0.dp else with(LocalDensity.current) {
        textMeasurer.measure(AnnotatedString(currentLabel), MaterialTheme.typography.labelMedium).size.width.toDp()
    }
    val naturalModernWidth = 132.dp + modernOptions.spacingDp.dp * 2 + modernOptions.width.dp +
        startEdgePadding + endEdgePadding + if (selected.inNav) labelWidth + 22.dp else 0.dp
    val miniShown = miniVisible && miniPlayer != null
    val reveal by
        animateFloatAsState(
            targetValue = if (miniShown) 1f else 0f,
            animationSpec = motionTween(MiniRevealMillis, easing = FastOutSlowInEasing),
            label = "mini-reveal",
        )
    val positionMotion = if (animatePreviewPosition) {
        motionTween<Float>(PreviewTrackMotionMillis, easing = FastOutSlowInEasing)
    } else {
        MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    }
    val side by animateFloatAsState(
        targetValue = miniPosition.bias,
        animationSpec = positionMotion,
        label = "mini-side",
    )
    val above by animateFloatAsState(
        targetValue = if (miniPosition == MiniPlayerPosition.Above) 1f else 0f,
        animationSpec = positionMotion,
        label = "mini-above",
    )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (preview || docked) Modifier else Modifier.windowInsetsPadding(systemInsets.only(WindowInsetsSides.Horizontal)))
                .padding(top = topPadding, bottom = bottomPadding + systemBottom - surfaceInset),
        propagateMinConstraints = preview,
    ) {
        SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
            val maxWidth = constraints.maxWidth
            val hasMini = miniPlayer != null && (miniShown || reveal > 0f)
            val unified = hasMini && miniStyle == MiniPlayerStyle.Unified
            val clustered = hasMini && miniStyle == MiniPlayerStyle.Cluster
            val gap = if (unified) 0.dp else NavMiniGap
            val aboveGap = when {
                unified -> 0.dp
                clustered -> NavMiniGap
                else -> NavAboveGap
            }.roundToPx()
            val raised = above.coerceIn(0f, 1f)
            val sideFraction = (1f - raised) * reveal
            val leftJoint = (-side).coerceIn(0f, 1f) * (1f - raised)
            val rightJoint = side.coerceIn(0f, 1f) * (1f - raised)
            val navOuter = outerCorner.coerceAtMost(NavbarOuterCorner)
            val navShape = if (clustered) AbsoluteRoundedCornerShape(
                    topLeft = clusterCorner(leftJoint + raised, navOuter),
                    topRight = clusterCorner(rightJoint + raised, navOuter),
                    bottomLeft = clusterCorner(leftJoint, navOuter),
                    bottomRight = clusterCorner(rightJoint, navOuter),
                ) else RoundedCornerShape(outerCorner)
            val miniShape = when {
                unified -> null
                clustered -> AbsoluteRoundedCornerShape(
                    topLeft = clusterCorner(rightJoint),
                    topRight = clusterCorner(leftJoint),
                    bottomLeft = clusterCorner(rightJoint + raised),
                    bottomRight = clusterCorner(leftJoint + raised),
                )
                else -> CircleShape
            }
            val compactWidth = MiniWidth.roundToPx().coerceAtMost(maxWidth)
            val regularExpandedWidth = (maxWidth - 2 * ExpandedPlayerMargin.roundToPx())
                .coerceIn(compactWidth, ExpandedPlayerMaxWidth.roundToPx().coerceAtLeast(compactWidth))
            val wrapModern = style == NavbarStyle.Modern && !styleTransition.isRunning &&
                styleTransition.currentState == styleTransition.targetState
            val floatingWidth = ((previewReferenceWidth ?: maxWidth.toDp()) - 32.dp)
                .coerceIn(0.dp, 448.dp).toPx() * floatingFraction
            val preferredWidth = if (wrapModern) 0 else (
                naturalModernWidth.toPx() * modernFraction + maxWidth * dockedFraction +
                    floatingWidth * (1f - modernFraction - dockedFraction).coerceAtLeast(0f)
                ).roundToInt().coerceIn(0, maxWidth)
            val expandedWidth = when {
                docked && miniStyle != MiniPlayerStyle.Separate ->
                    (regularExpandedWidth + (maxWidth - regularExpandedWidth) * dockedFraction).roundToInt()
                (unified || clustered) && !wrapModern ->
                    preferredWidth.coerceIn(272.dp.roundToPx().coerceAtMost(maxWidth), maxWidth)
                else -> regularExpandedWidth
            }
            val reservedWidth = ((compactWidth + gap.roundToPx()) * sideFraction).roundToInt()
            val maxNavWidth = (maxWidth - reservedWidth).coerceAtLeast(0)
            val connectedWidth = if (clustered) (expandedWidth * raised * reveal).roundToInt() else 0
            val minNavWidth = maxOf(preferredWidth, connectedWidth).coerceAtMost(maxNavWidth)
            val navWidthLimit = if (wrapModern) maxNavWidth else minNavWidth
            val navPlaceable = subcompose("navbar") {
                Box(
                    modifier =
                        Modifier.heightIn(min = barHeight + surfaceInset),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!unified) NavbarSurface(hazeState, appearance, navShape, dockedFraction)
                    styleTransition.AnimatedContent(
                        modifier = Modifier.padding(bottom = surfaceInset)
                            .then(if (wrapModern) Modifier.navbarExtraWidth(options.width.dp) else Modifier),
                        transitionSpec = {
                            fadeIn(motionTween(220, delayMillis = 90, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(motionTween(95, easing = FastOutSlowInEasing))
                        },
                        contentAlignment = Alignment.Center,
                    ) { variant ->
                        val variantOptions = navbarLayout.profiles[variant] ?: variant.defaults
                        val interactive = buttonsEnabled && variant == style
                        when (variant) {
                            NavbarStyle.Modern -> ModernNavbarTabs(
                                selected = selected,
                                flow = variantOptions.motion == NavbarSelectionMotion.Flow,
                                enabled = interactive,
                                onSelect = onSelect,
                                spacing = variantOptions.spacingDp.dp,
                                onDragFrameChange = { modernDragging = it },
                                modifier = Modifier.padding(
                                    start = startEdgePadding,
                                    end = endEdgePadding,
                                    top = 4.dp,
                                    bottom = 4.dp,
                                ).height(48.dp),
                            )
                            NavbarStyle.Docked, NavbarStyle.Floating -> StandardNavbarTabs(
                                selected = selected,
                                onSelect = onSelect,
                                enabled = interactive,
                                height = barHeight,
                                labelSpacing = variantOptions.spacingDp.dp,
                                motion = variantOptions.motion,
                                modifier = Modifier.fillMaxWidth(if (variant == NavbarStyle.Docked) variantOptions.width / 100f else 1f),
                            )
                            NavbarStyle.Capsule -> CapsuleNavbarTabs(
                                selected = selected,
                                onSelect = onSelect,
                                enabled = interactive,
                                height = barHeight,
                                options = variantOptions,
                                barShape = navShape,
                            )
                        }
                    }
                }
            }.single().measure(
                Constraints(minWidth = minNavWidth, maxWidth = navWidthLimit, maxHeight = constraints.maxHeight),
            )
            val miniPlaceable = if (hasMini) {
                subcompose("mini-player") {
                    Box(Modifier.graphicsLayer { alpha = reveal }, propagateMinConstraints = true) {
                        miniPlayer(miniShape)
                    }
                }.single().measure(
                    Constraints.fixed(
                        width = (compactWidth + (expandedWidth - compactWidth) * raised).roundToInt(),
                        height = (MiniHeight.toPx() + (MiniExpandedHeight - MiniHeight).toPx() * raised).roundToInt(),
                    ),
                )
            } else null
            val extraHeight = miniPlaceable?.let { ((it.height + aboveGap) * raised * reveal).roundToInt() } ?: 0
            val height = (navPlaceable.height + extraHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
            val navTop = height - navPlaceable.height
            val navLeft = ((maxWidth - navPlaceable.width) / 2f - side * reservedWidth / 2f)
                .roundToInt().coerceIn(0, maxWidth - navPlaceable.width)
            if (miniPlaceable == null) {
                layout(maxWidth, height) { navPlaceable.place(navLeft, navTop) }
            } else {
                val miniX = maxWidth / 2f + side * (navPlaceable.width + gap.roundToPx()) / 2f * (1f - raised)
                val miniY = navTop + navPlaceable.height / 2f -
                    (navPlaceable.height / 2f + aboveGap + miniPlaceable.height / 2f) * raised
                val dragFraction = previewDragFraction().coerceIn(0f, 1f)
                val dragCenter = previewDragCenter()
                val miniLeft = (miniX + (dragCenter.x - miniX) * dragFraction - miniPlaceable.width / 2f)
                    .roundToInt().coerceIn(0, maxWidth - miniPlaceable.width)
                val miniTop = (miniY + (dragCenter.y - miniY) * dragFraction - miniPlaceable.height / 2f)
                    .roundToInt().coerceIn(0, (height - miniPlaceable.height).coerceAtLeast(0))
                val sharedLeft = (navLeft + (minOf(navLeft, miniLeft) - navLeft) * reveal).roundToInt()
                val sharedTop = (navTop + (minOf(navTop, miniTop) - navTop) * reveal).roundToInt()
                val navRight = navLeft + navPlaceable.width
                val sharedRight = (navRight + (maxOf(navRight, miniLeft + miniPlaceable.width) - navRight) * reveal).roundToInt()
                val sharedSurface = if (unified) {
                    subcompose("shared-glass") {
                        Box {
                            NavbarSurface(hazeState, appearance, RoundedCornerShape(navOuter), dockedFraction)
                        }
                    }.single().measure(Constraints.fixed(sharedRight - sharedLeft, height - sharedTop))
                } else null
                layout(maxWidth, height) {
                    sharedSurface?.place(sharedLeft, sharedTop)
                    navPlaceable.place(navLeft, navTop)
                    miniPlaceable.place(miniLeft, miniTop)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.NavbarSurface(
    hazeState: HazeState,
    appearance: NavbarAppearance,
    shape: Shape,
    dockedFraction: Float,
) {
    if (dockedFraction < 1f) Box(Modifier.matchParentSize().navbarGlass(hazeState, appearance, shape))
    if (dockedFraction > 0f) {
        Box(
            Modifier.matchParentSize().clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = dockedFraction)),
        )
    }
}

private fun clusterCorner(joint: Float, outer: Dp = NavbarOuterCorner): Dp = outer - (outer - 4.dp) * joint

private fun Modifier.navbarExtraWidth(extra: Dp): Modifier =
    if (extra == 0.dp) this else layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        val width = (content.width + extra.roundToPx()).coerceAtMost(constraints.maxWidth)
        layout(width, content.height) { content.placeRelative((width - content.width) / 2, 0) }
    }

@Composable
private fun ModernNavbarTabs(
    selected: MainTab,
    flow: Boolean,
    enabled: Boolean,
    onSelect: (MainTab) -> Unit,
    spacing: Dp,
    onDragFrameChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val tabs = remember { MainTab.entries.filter { it.inNav } }
    var previousTab by remember { mutableStateOf(selected) }
    val fromSettings = remember(selected) { previousTab == MainTab.Settings && selected.inNav }
    SideEffect { previousTab = selected }
    val lastIndex = tabs.lastIndex
    val selectedIndex = tabs.indexOf(selected)
    val target = selectedIndex.coerceAtLeast(0).toFloat()
    var expanded by remember { mutableStateOf(selected) }
    var owner by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val itemBounds = remember { mutableStateMapOf<MainTab, Rect>() }
    val iconBounds = remember { mutableStateMapOf<MainTab, Rect>() }
    var draggedTo by remember { mutableStateOf<Float?>(null) }
    var releasedIndex by remember { mutableStateOf<Float?>(null) }
    val releasePosition = remember(releasedIndex) { Animatable(releasedIndex ?: target) }
    val dragFrame = draggedTo != null || releasedIndex != null
    val currentTab by rememberUpdatedState(selected)
    val selectTab by rememberUpdatedState(onSelect)
    val tick = rememberTickHaptics()
    val radius = with(LocalDensity.current) { 20.dp.toPx() }
    LaunchedEffect(releasePosition, target) {
        if (releasedIndex != null && selectedIndex >= 0 && releasePosition.value != target) {
            releasePosition.animateTo(target, motionTween(260, easing = FastOutSlowInEasing))
        }
    }
    val position = (draggedTo ?: if (releasedIndex != null) releasePosition.value else target)
        .coerceIn(0f, lastIndex.toFloat())
    val moving = dragFrame && selectedIndex >= 0 && (draggedTo != null || position != target)

    val collapsed = moving || !selected.inNav
    val openness by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = motionTween(if (collapsed) 100 else 190, easing = FastOutSlowInEasing),
        label = "modern-navbar-indicator-width",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = motionTween(if (collapsed) 75 else 150, delayMillis = if (collapsed) 0 else 65),
        label = "modern-navbar-label",
    )
    val leftIndex = position.toInt()
    val firstIcon = iconBounds[tabs[leftIndex]]
    val secondIcon = iconBounds[tabs[(leftIndex + 1).coerceAtMost(lastIndex)]]
    val center = if (firstIcon != null && secondIcon != null) {
        lerp(firstIcon.center, secondIcon.center, position - leftIndex)
    } else firstIcon?.center
    val labelTab = if (moving) expanded else selected
    val fullPill = itemBounds[labelTab]
    val distance = abs(position - tabs.indexOf(labelTab))
    val widthFraction = openness.coerceAtMost((1f - 2f * distance).coerceIn(0f, 1f))
    val compactCircle = center?.let {
        Rect(it.x - radius, it.y - radius, it.x + radius, it.y + radius)
    }
    val fullCoversCompact = compactCircle?.let { compact ->
        fullPill?.let { full ->
            full.left <= compact.left + 0.5f && full.right >= compact.right - 0.5f
        }
    } == true
    val compactPill = compactCircle?.let { compact ->
        fullPill?.let { full ->
            val expansion = full.copy(left = minOf(compact.left, full.left), right = maxOf(compact.right, full.right))
            lerp(compact, expansion, widthFraction)
        } ?: compact
    } ?: fullPill
    SideEffect { onDragFrameChange(dragFrame) }
    DisposableEffect(Unit) {
        onDispose { onDragFrameChange(false) }
    }
    SideEffect {
        if (!moving) {
            expanded = selected
            if (selectedIndex < 0 || (openness == 1f && fullCoversCompact)) releasedIndex = null
        }
    }
    var previousPill by remember { mutableStateOf<Rect?>(null) }
    val tapStart = remember(selected) { previousPill.takeIf { flow && selected.inNav && !fromSettings && !dragFrame } }
    val tapProgress = remember(selected) { Animatable(if (tapStart == null) 1f else 0f) }
    LaunchedEffect(tapProgress) {
        if (tapStart != null) tapProgress.animateTo(1f, motionTween(310, easing = FastOutSlowInEasing, overshoot = true))
    }
    val destinationPill = itemBounds[selected]
    val widePill = if (tapStart != null && destinationPill != null) {
        lerp(tapStart, destinationPill, tapProgress.value)
    } else destinationPill ?: tapStart
    val restoring = fromSettings && !dragFrame && (openness < 1f || labelAlpha < 1f || !fullCoversCompact)
    val pill = if (dragFrame || restoring) compactPill else widePill
    SideEffect { if (pill != null) previousPill = pill }
    val gesture = if (flow && enabled) Modifier.pointerInput(radius, spacing, tick) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = currentTab
            val startIndex = tabs.indexOf(start)
            val startBounds = itemBounds[start] ?: return@awaitEachGesture
            if (!startBounds.inflate(8.dp.toPx()).contains(down.position)) return@awaitEachGesture
            val centers = tabs.map { tab -> iconBounds[tab]?.center?.x ?: return@awaitEachGesture }
            val grip = (down.position.x - centers[startIndex]).coerceIn(-radius, radius)
            val magnet = NavbarDragMagnet(start, tick)
            val tabSpacing = (NavIconSize + InactiveSlotPadding * 2 + spacing).toPx()
            var destination = startIndex
            try {
                val finished = awaitNavbarDrag(down, onStart = {
                    releasedIndex = null
                    tick()
                }) { x ->
                    val currentCenters = tabs.mapIndexed { index, tab -> iconBounds[tab]?.center?.x ?: centers[index] }
                    val center = x - grip
                    destination = modernNavbarIndexAt(center, currentCenters).roundToInt()
                    val pulled = magnet.pull(center, currentCenters[destination], tabs[destination], tabSpacing)
                    draggedTo = modernNavbarIndexAt(pulled, currentCenters)
                }
                if (finished && currentTab == start && destination != startIndex) selectTab(tabs[destination])
            } finally {
                draggedTo?.let { releasedIndex = it }
                draggedTo = null
            }
        }
    } else Modifier
    fun record(tab: MainTab, coordinates: LayoutCoordinates, bounds: MutableMap<MainTab, Rect>) {
        owner?.takeIf { it.isAttached && coordinates.isAttached }?.let {
            bounds[tab] = it.localBoundingBoxOf(coordinates, clipBounds = false)
        }
    }
    Box(modifier.onGloballyPositioned { owner = it }.then(gesture)) {
        if ((flow || restoring) && selectedIndex >= 0 && pill != null) {
            NavbarIndicator(MaterialTheme.colorScheme.primary, Modifier.matchParentSize()) { pill }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { tab ->
                FloatingNavItem(
                    tab = tab,
                    selected = tab == selected,
                    highlighted = if (moving) iconBounds[tab]?.center?.let { pill?.contains(it) } == true
                    else tab == selected,
                    moving = moving,
                    enabled = enabled,
                    appearanceIndicator = !flow,
                    restoring = restoring && tab == selected,
                    expanded = !moving && tab == selected,
                    labelAlpha = when {
                        !dragFrame && !restoring -> 1f
                        tab == labelTab -> labelAlpha.coerceAtMost(widthFraction)
                        else -> 0f
                    },
                    onIndicatorLayout = { record(tab, it, itemBounds) },
                    onIconLayout = { record(tab, it, iconBounds) },
                    onClick = {
                        if (tab != selected) releasedIndex = null
                        onSelect(tab)
                    },
                )
            }
        }
    }
}

private fun modernNavbarIndexAt(x: Float, centers: List<Float>): Float {
    for (index in 0 until centers.lastIndex) {
        val first = centers[index]
        val second = centers[index + 1]
        if (first != second && x in minOf(first, second)..maxOf(first, second)) {
            return index + (x - first) / (second - first)
        }
    }
    return if (abs(x - centers.first()) <= abs(x - centers.last())) 0f else centers.lastIndex.toFloat()
}

@Composable
private fun FloatingNavItem(
    tab: MainTab,
    selected: Boolean,
    highlighted: Boolean,
    enabled: Boolean,
    appearanceIndicator: Boolean,
    restoring: Boolean,
    moving: Boolean = false,
    expanded: Boolean = selected,
    labelAlpha: Float = 1f,
    onIndicatorLayout: ((LayoutCoordinates) -> Unit)? = null,
    onIconLayout: ((LayoutCoordinates) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val container by
        animateColorAsState(
            targetValue = if (selected && appearanceIndicator) MaterialTheme.colorScheme.primary else Color.Transparent,
            animationSpec = motionTween(ColorMillis, easing = FastOutSlowInEasing),
            label = "nav-container-${tab.name}",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (highlighted) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = if (moving) snap() else motionTween(ColorMillis, easing = FastOutSlowInEasing),
            label = "nav-content-${tab.name}",
        )
    val itemPadding by
        animateDpAsState(
            targetValue = if (expanded) ActiveSlotPadding else InactiveSlotPadding,
            animationSpec = spatialSpring(),
            label = "nav-item-padding-${tab.name}",
        )
    val targetPillPadding = if (expanded) ActivePillPadding else 0.dp
    val animatedPillPadding by animateDpAsState(
        targetPillPadding,
        spatialSpring(),
        label = "modern-navbar-pill-padding",
    )
    val pillPadding = if (appearanceIndicator && !restoring) targetPillPadding else animatedPillPadding
    val label = stringResource(tab.labelRes)
    val interactionSource = remember { MutableInteractionSource() }
    PressHaptics(interactionSource)
    val pressScale = navbarPressScale(interactionSource)

    Box(
        modifier =
            Modifier
                .height(48.dp)
                .clip(CircleShape)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    role = Role.Tab,
                )
                .padding(horizontal = itemPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(40.dp)
                    .then(if (onIndicatorLayout != null) Modifier.onGloballyPositioned(onIndicatorLayout) else Modifier)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(CircleShape)
                    .then(
                        if (restoring) {
                            Modifier
                        } else if (selected && appearanceIndicator) {
                            Modifier.themedBackground(container, GradientArea.Accents)
                        } else {
                            Modifier.background(container)
                        },
                    )
                    .padding(horizontal = pillPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(tab.iconRes),
                contentDescription = if (expanded) null else label,
                modifier = Modifier.size(NavIconSize)
                    .then(if (onIconLayout != null) Modifier.onGloballyPositioned(onIconLayout) else Modifier),
                tint = content,
            )
            AnimatedVisibility(
                visible = expanded,
                enter =
                    fadeIn(motionTween(180, delayMillis = 50, easing = FastOutSlowInEasing)) +
                        expandHorizontally(
                            animationSpec =
                                motionSpring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = SpatialStiffness,
                                ),
                        ),
                exit =
                    fadeOut(motionTween(110, easing = FastOutSlowInEasing)) +
                        shrinkHorizontally(
                            animationSpec =
                                motionSpring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = SpatialStiffness,
                                ),
                        ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(IconLabelGap))
                    Text(
                        text = label,
                        modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                        style = MaterialTheme.typography.labelMedium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
