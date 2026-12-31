package mxtune.app.ui.player

import mxtune.app.ui.movingBlur
import mxtune.app.ui.coverParallax
import mxtune.app.theme.pressTarget
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.data.filterLibraryTracks
import mxtune.app.player.PlayerController
import mxtune.app.player.QueueSort
import mxtune.app.player.sortQueue
import mxtune.app.ui.ClusterMorphShape
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.rememberClickHaptics
import kotlin.math.roundToInt

private val ToolbarHeight = 48.dp
private val SearchHeight = 40.dp
private val ToolbarGap = 4.dp
private val ToolbarButtonSize = 40.dp
private val ToolbarButtonPressedCorner = 8.dp
private val ToolbarButtonCorner = 20.dp
private val ListTopGap = 8.dp
private val RowHeight = 60.dp
private val RowSeam = 2.dp
private val ArtworkSize = 40.dp
private val ArtworkIconSize = 20.dp
private val HandleWidth = 48.dp
private val HandleHitWidth = 96.dp
private val DragEdgeZone = 72.dp
private val DragMaxScrollSpeed = 900.dp
private const val DragLongPressMs = 250L
private val ListFade = 80.dp
private val ListBottomPadding = 16.dp
private val StateBadgeSize = 64.dp
private val StateIconSize = 32.dp
private val StateGap = 12.dp
private const val RowMorphDurationMs = 360
private val RowMorphEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)
private val MenuHeightMain =
    GlassMenuPadding * 2 + GlassMenuRowHeight * 3 + GlassMenuSeam * 2
private val MenuHeightSort =
    GlassMenuPadding * 2 + GlassMenuRowHeight + GlassMenuGap + GlassMenuRowHeight * 5 + GlassMenuSeam * 4
private val SnackbarHeight = 48.dp
private val SnackbarGap = 8.dp
private val SnackbarCorner = 16.dp
private const val SnackbarDurationMs = 5000L

private fun queuePosition(index: Int, count: Int): ClusterPosition =
    when {
        count == 1 -> ClusterPosition.Single
        index == 0 -> ClusterPosition.Top
        index == count - 1 -> ClusterPosition.Bottom
        else -> ClusterPosition.Middle
    }

@Composable
internal fun PlayerQueuePanel(
    player: PlayerController,
    canAddToPlaylist: Boolean,
    onAddTracks: () -> Unit,
    onOrderSaved: (List<Long>) -> Unit,
    panelLeftPx: Float,
    panelTopPx: Float,
    panelWidthPx: Float,
    panelHeightPx: Float,
    visibility: Float,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val clickHaptic = rememberClickHaptics()
    val scope = rememberCoroutineScope()
    val schemeBackground = scheme.surfaceContainer
    val tracks = player.tracks
    val activeId = player.currentTrack?.id
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragTo by remember { mutableIntStateOf(-1) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    var dragStartTop by remember { mutableFloatStateOf(0f) }
    var dragEpoch by remember { mutableIntStateOf(0) }
    var dragSettling by remember { mutableStateOf(false) }
    var baseOrder by remember { mutableStateOf(tracks) }
    var undoOrder by remember { mutableStateOf<List<Track>?>(null) }
    var snackbarVisible by remember { mutableStateOf(false) }
    var snackbarToken by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var sortPage by remember { mutableStateOf(false) }

    val filtered = remember(tracks, query) { filterLibraryTracks(tracks, query) }
    val canReorder = query.isBlank() && filtered.size > 1

    LaunchedEffect(snackbarToken) {
        if (!snackbarVisible) return@LaunchedEffect
        delay(SnackbarDurationMs)
        snackbarVisible = false
    }
    BackHandler(enabled = menuOpen) {
        if (sortPage) sortPage = false else menuOpen = false
    }

    val commitOrder: (List<Track>, Boolean) -> Unit = { next, showSnackbar ->
        val before = player.tracks
        if (next != before) {
            undoOrder = before
            player.setQueueOrder(next)
            onOrderSaved(next.map { it.id })
            if (showSnackbar) {
                snackbarVisible = true
                snackbarToken++
            }
        }
    }
    val undoLast: () -> Unit = {
        val previous = undoOrder
        if (previous != null && previous.map { it.id }.toSet() == player.tracks.map { it.id }.toSet()) {
            player.setQueueOrder(previous)
            onOrderSaved(previous.map { it.id })
        }
        undoOrder = null
        snackbarVisible = false
        snackbarToken++
    }
    val closeMenu: () -> Unit = { menuOpen = false }

    val panelLeft = panelLeftPx
    val panelTop = panelTopPx
    val panelWidthDp = with(density) { panelWidthPx.toDp() }
    val panelHeightDp = with(density) { panelHeightPx.toDp() }
    val rowStepPx = with(density) { (RowHeight + RowSeam).toPx() }
    val rowHeightPx = with(density) { RowHeight.toPx() }
    val dragEdgeZonePx = with(density) { DragEdgeZone.toPx() }
    val dragMaxScrollPx = with(density) { DragMaxScrollSpeed.toPx() }
    val toolbarHeightPx = with(density) { ToolbarHeight.toPx() }
    val snackbarHeightPx = with(density) { SnackbarHeight.toPx() }
    val snackbarGapPx = with(density) { SnackbarGap.toPx() }

    fun dragTargetIndex(top: Float): Int {
        val current = player.tracks
        if (current.isEmpty()) return 0
        val info = listState.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull() ?: return dragTo.coerceIn(0, current.lastIndex)
        val center = top + rowHeightPx / 2f
        val slot = first.index + ((center - first.offset) / rowStepPx).toInt()
        return slot.coerceIn(0, current.lastIndex)
    }

    LaunchedEffect(draggingId, dragSettling) {
        if (draggingId == null || dragSettling) return@LaunchedEffect
        var lastFrame = 0L
        while (true) {
            withFrameNanos { frame ->
                val dt =
                    if (lastFrame == 0L) {
                        0f
                    } else {
                        ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.032f)
                    }
                lastFrame = frame
                if (dt > 0f) {
                    val viewport = listState.layoutInfo.viewportSize.height.toFloat()
                    if (viewport > rowHeightPx) {
                        val top = dragTop
                        val bottom = top + rowHeightPx
                        val speed =
                            when {
                                top < dragEdgeZonePx ->
                                    -dragMaxScrollPx *
                                        ((dragEdgeZonePx - top) / dragEdgeZonePx).coerceIn(0f, 1f)
                                bottom > viewport - dragEdgeZonePx ->
                                    dragMaxScrollPx *
                                        ((bottom - (viewport - dragEdgeZonePx)) / dragEdgeZonePx)
                                            .coerceIn(0f, 1f)
                                else -> 0f
                            }
                        if (speed != 0f) listState.dispatchRawDelta(speed * dt)
                    }
                    dragTo = dragTargetIndex(dragTop)
                }
            }
        }
    }

    val menuMorph by
        animateFloatAsState(
            targetValue = if (menuOpen) 1f else 0f,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "queue-menu-morph",
        )
    val menuContentHeight by
        animateDpAsState(
            targetValue = if (sortPage) MenuHeightSort else MenuHeightMain,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "queue-menu-height",
        )
    LaunchedEffect(menuOpen, menuMorph) {
        if (!menuOpen && menuMorph <= 0.001f && sortPage) sortPage = false
    }

    val menuButtonSizePx = with(density) { ToolbarButtonSize.toPx() }
    val menuButtonLeftPx = panelLeft + panelWidthPx - menuButtonSizePx
    val menuButtonTopPx = panelTop + (toolbarHeightPx - menuButtonSizePx) / 2f
    val menuWidthPx = with(density) { GlassMenuWidth.toPx() }
    val menuContentHeightPx = with(density) { menuContentHeight.toPx() }
    val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
    val menuButtonInteraction = remember { MutableInteractionSource() }
    val menuButtonPressed by menuButtonInteraction.collectIsPressedAsState()
    PressHaptics(menuButtonInteraction)
    val menuButtonCorner by
        animateDpAsState(
            targetValue =
                if (menuButtonPressed && !menuOpen) {
                    ToolbarButtonPressedCorner
                } else {
                    ToolbarButtonCorner
                },
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "queue-menu-corner",
        )
    val menuButtonBackground by
        animateColorAsState(
            targetValue =
                if (menuButtonPressed) {
                    scheme.onSurface.copy(alpha = 0.16f)
                } else {
                    scheme.onSurface.copy(alpha = 0.1f)
                },
            animationSpec = motionTween(160),
            label = "queue-menu-button-container",
        )
    val menuBackground =
        if (menuMorph > 0f) {
            lerpColor(menuButtonBackground, glassBackground, menuMorph)
        } else {
            menuButtonBackground
        }
    val menuPanelWidthPx = lerp(menuButtonSizePx, menuWidthPx, menuMorph)
    val menuPanelHeightPx = lerp(menuButtonSizePx, menuContentHeightPx, menuMorph)
    val menuPanelLeftPx = menuButtonLeftPx + menuButtonSizePx - menuPanelWidthPx
    val menuPanelTopPx = menuButtonTopPx
    val menuCornerPx =
        if (menuMorph > 0f) {
            with(density) {
                lerp(ToolbarButtonCorner.value, GlassMenuCorner.value, menuMorph).dp.toPx()
            }
        } else {
            with(density) { menuButtonCorner.toPx() }
        }
    val menuShape =
        RoundedCornerShape(with(density) { menuCornerPx.toDp() })
    val isMenuButton = !menuOpen && menuMorph <= 0.001f
    val menuContentAlpha = ((menuMorph - 0.75f) / 0.25f).coerceIn(0f, 1f)
    val menuIconAlpha = ((0.75f - menuMorph) / 0.4f).coerceIn(0f, 1f)
    val scrimInteraction = remember { MutableInteractionSource() }
    val menuInteraction = remember { MutableInteractionSource() }

    val draggedTrack = draggingId?.let { id -> tracks.firstOrNull { it.id == id } }

    Box(modifier.fillMaxSize().alpha(visibility)) {
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(panelLeft.roundToInt(), panelTop.roundToInt()) }
                    .size(panelWidthDp, panelHeightDp),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(ToolbarHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ToolbarGap),
                ) {
                    QueueSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        modifier = Modifier.weight(1f),
                    )
                    QueueToolbarButton(
                        iconRes = R.drawable.ic_add,
                        label = stringResource(R.string.playlist_add_tracks),
                        enabled = canAddToPlaylist,
                        onClick = onAddTracks,
                    )
                    Spacer(Modifier.width(ToolbarButtonSize))
                }
                Spacer(Modifier.height(ListTopGap))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        tracks.isEmpty() ->
                            QueueFallback(
                                text = stringResource(R.string.queue_empty),
                                iconRes = R.drawable.ic_music_note,
                                modifier = Modifier.fillMaxSize(),
                            )
                        filtered.isEmpty() ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.queue_no_results),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        else ->
                            QueueTrackList(
                                tracks = filtered,
                                activeId = activeId,
                                isPlaying = player.isPlaying,
                                canReorder = canReorder,
                                draggingId = draggingId,
                                dragFrom = dragFrom,
                                dragTo = dragTo,
                                dragEpoch = dragEpoch,
                                listState = listState,
                                rowStepPx = rowStepPx,
                                background = schemeBackground,
                                onPlayTrack = { track ->
                                    if (draggingId != null || dragSettling) {
                                        return@QueueTrackList
                                    }
                                    val index = player.tracks.indexOfFirst { it.id == track.id }
                                    if (index == player.currentIndex) {
                                        player.toggle()
                                    } else if (index >= 0) {
                                        player.playAt(index)
                                    }
                                },
                                onDragStart = { trackId ->
                                    if (dragSettling) return@QueueTrackList
                                    val current = player.tracks
                                    val from = current.indexOfFirst { it.id == trackId }
                                    val info =
                                        listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.index == from }
                                    if (from >= 0 && info != null) {
                                        draggingId = trackId
                                        dragFrom = from
                                        dragTo = from
                                        dragStartTop = info.offset.toFloat()
                                        dragTop = info.offset.toFloat()
                                    }
                                },
                                onDrag = { trackId, amount ->
                                    if (draggingId != trackId || dragSettling) {
                                        return@QueueTrackList
                                    }
                                    val current = player.tracks
                                    if (dragFrom !in current.indices) return@QueueTrackList
                                    val viewport = listState.layoutInfo.viewportSize.height.toFloat()
                                    val maxTop = (viewport - rowHeightPx).coerceAtLeast(0f)
                                    dragTop = (dragTop + amount).coerceIn(0f, maxTop)
                                    dragTo = dragTargetIndex(dragTop)
                                },
                                onDragEnd = {
                                    val dragged = draggingId
                                    if (dragged == null || dragSettling) return@QueueTrackList
                                    val from = dragFrom
                                    val to = dragTo
                                    val info = listState.layoutInfo
                                    val first = info.visibleItemsInfo.firstOrNull()
                                    val viewport = info.viewportSize.height.toFloat()
                                    val maxTop = (viewport - rowHeightPx).coerceAtLeast(0f)
                                    val targetTop =
                                        if (first != null) {
                                            (first.offset + (to - first.index) * rowStepPx)
                                                .coerceIn(0f, maxTop)
                                        } else {
                                            (dragStartTop + (to - from) * rowStepPx).coerceIn(0f, maxTop)
                                        }
                                    dragSettling = true
                                    scope.launch {
                                        animate(
                                            initialValue = dragTop,
                                            targetValue = targetTop,
                                            animationSpec = motionTween(180, easing = FastOutSlowInEasing),
                                        ) { value, _ ->
                                            dragTop = value
                                        }
                                        val current = player.tracks
                                        val order =
                                            if (from != to && current.any { it.id == dragged }) {
                                                val fromNow =
                                                    current.indexOfFirst { it.id == dragged }
                                                val target = to.coerceIn(0, current.lastIndex)
                                                if (fromNow >= 0 && fromNow != target) {
                                                    current
                                                        .toMutableList()
                                                        .also { it.add(target, it.removeAt(fromNow)) }
                                                        .toList()
                                                } else {
                                                    null
                                                }
                                            } else {
                                                null
                                            }
                                        draggingId = null
                                        dragFrom = -1
                                        dragTo = -1
                                        dragSettling = false
                                        dragEpoch++
                                        if (order != null) commitOrder(order, true)
                                    }
                                },
                                onDragCancel = {
                                    if (!dragSettling) {
                                        draggingId = null
                                        dragFrom = -1
                                        dragTo = -1
                                        dragEpoch++
                                    }
                                },
                            )
                    }
                    if (draggedTrack != null) {
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset { IntOffset(0, dragTop.roundToInt()) }
                                    .fillMaxWidth()
                                    .height(RowHeight)
                                    .zIndex(2f),
                        ) {
                            QueueFloatingRow(
                                track = draggedTrack,
                                active = draggedTrack.id == activeId,
                                isPlaying = player.isPlaying,
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            panelLeft.roundToInt(),
                            (panelTop +
                                    panelHeightPx -
                                    snackbarGapPx -
                                    snackbarHeightPx)
                                .roundToInt(),
                        )
                    }
                    .width(panelWidthDp)
                    .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = snackbarVisible,
                enter =
                    fadeIn(motionTween(180)) +
                        slideInVertically(motionTween(240, easing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f))) {
                            it / 2
                        },
                exit =
                    fadeOut(motionTween(150)) +
                        slideOutVertically(motionTween(180, easing = FastOutSlowInEasing)) {
                            it / 2
                        },
            ) {
                QueueSnackbar(onUndo = {
                    clickHaptic()
                    undoLast()
                })
            }
        }

        if (menuMorph > 0.001f || menuOpen) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * menuMorph,
                            ),
                        )
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            enabled = menuOpen,
                            onClick = closeMenu,
                        ),
            )
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(menuPanelLeftPx.roundToInt(), menuPanelTopPx.roundToInt()) }
                    .size(
                        with(density) { menuPanelWidthPx.toDp() },
                        with(density) { menuPanelHeightPx.toDp() },
                    )
                    .clip(menuShape)
                    .then(
                        if (menuMorph > 0.001f) {
                            Modifier.interfaceGlass(hazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(menuBackground)
                    .then(
                        if (isMenuButton) {
                            Modifier.clickable(
                                interactionSource = menuButtonInteraction,
                                indication = null,
                                onClick = {
                                    sortPage = false
                                    menuOpen = true
                                },
                            )
                        } else {
                            Modifier.clickable(
                                interactionSource = menuInteraction,
                                indication = null,
                                onClick = {},
                            )
                        },
                    ),
        ) {
            if (menuIconAlpha > 0f) {
                Box(
                    modifier = Modifier.fillMaxSize().alpha(menuIconAlpha),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sort),
                        contentDescription = stringResource(R.string.queue_menu),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (menuContentAlpha > 0f) {
                Box(Modifier.fillMaxSize().alpha(menuContentAlpha)) {
                    Crossfade(
                        targetState = sortPage,
                        animationSpec = motionTween(170),
                        label = "queue-menu-page",
                        modifier = Modifier.fillMaxSize(),
                    ) { showingSort ->
                        if (showingSort) {
                            SortMenuPage(
                                onBack = {
                                    clickHaptic()
                                    sortPage = false
                                },
                                onPick = { sort ->
                                    clickHaptic()
                                    val next = sortQueue(player.tracks, sort)
                                    closeMenu()
                                    commitOrder(next, true)
                                },
                                onOriginal = {
                                    clickHaptic()
                                    closeMenu()
                                    commitOrder(baseOrder, true)
                                },
                            )
                        } else {
                            QueueMainMenu(
                                canShuffle = player.tracks.size > 1,
                                canUndo = undoOrder != null,
                                onSort = {
                                    clickHaptic()
                                    sortPage = true
                                },
                                onShuffle = {
                                    clickHaptic()
                                    val next = player.shuffledQueue()
                                    closeMenu()
                                    commitOrder(next, true)
                                },
                                onUndo = {
                                    clickHaptic()
                                    closeMenu()
                                    undoLast()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier = modifier.height(SearchHeight),
        decorationBox = { innerTextField ->
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_search),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.queue_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    val interactionSource = remember { MutableInteractionSource() }
                    PressHaptics(interactionSource)
                    Box(
                        modifier =
                            Modifier
                                .size(SearchHeight)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onQueryChange("") },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.queue_clear_search),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun QueueToolbarButton(
    iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val corner by
        animateDpAsState(
            targetValue =
                if (pressed) {
                    ToolbarButtonPressedCorner
                } else {
                    ToolbarButtonCorner
                },
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "queue-toolbar-corner",
        )
    val container by
        animateColorAsState(
            targetValue =
                when {
                    pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                },
            animationSpec = motionTween(160),
            label = "queue-toolbar-container",
        )
    Box(
        modifier =
            Modifier
                .size(ToolbarButtonSize)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(RoundedCornerShape(corner))
                .background(container)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun QueueTrackList(
    tracks: List<Track>,
    activeId: Long?,
    isPlaying: Boolean,
    canReorder: Boolean,
    draggingId: Long?,
    dragFrom: Int,
    dragTo: Int,
    dragEpoch: Int,
    listState: LazyListState,
    rowStepPx: Float,
    background: Color,
    onPlayTrack: (Track) -> Unit,
    onDragStart: (Long) -> Unit,
    onDrag: (Long, Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val density = LocalDensity.current
    val fadePx = with(density) { ListFade.toPx() }
    val handleHitWidthPx = with(density) { HandleHitWidth.toPx() }
    val dragHaptic = rememberClickHaptics()
    val latestTracks by rememberUpdatedState(tracks)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val topFadeTarget =
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) 1f else 0f
    val bottomFadeTarget = if (listState.canScrollForward) 1f else 0f
    val topFade by animateFloatAsState(topFadeTarget, motionTween(180), label = "queue-top-fade")
    val bottomFade by animateFloatAsState(bottomFadeTarget, motionTween(180), label = "queue-bottom-fade")
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(handleHitWidthPx, canReorder) {
                if (!canReorder) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.position.x < size.width - handleHitWidthPx) {
                        return@awaitEachGesture
                    }
                    val rowInfo =
                        listState.layoutInfo.visibleItemsInfo.firstOrNull {
                            down.position.y >= it.offset && down.position.y < it.offset + it.size
                        } ?: return@awaitEachGesture
                    val trackId = latestTracks.getOrNull(rowInfo.index)?.id ?: return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val waitResult =
                        withTimeoutOrNull(DragLongPressMs) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if ((change.position - down.position).getDistance() > slop) break
                            }
                            true
                        }
                    if (waitResult != null) return@awaitEachGesture
                    dragHaptic()
                    down.consume()
                    latestOnDragStart(trackId)
                    var finished = false
                    var lastY = down.position.y
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val deltaY = change.position.y - lastY
                            lastY = change.position.y
                            change.consume()
                            if (!change.pressed) {
                                finished = true
                                latestOnDragEnd()
                                break
                            }
                            if (deltaY != 0f) latestOnDrag(trackId, deltaY)
                        }
                    } finally {
                        if (!finished) latestOnDragCancel()
                    }
                }
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().movingBlur(),
            userScrollEnabled = draggingId == null,
            verticalArrangement = Arrangement.spacedBy(RowSeam),
            contentPadding = PaddingValues(bottom = ListBottomPadding),
        ) {
            itemsIndexed(items = tracks) { index, track ->
                val active = track.id == activeId
                val dragging = track.id == draggingId
                val position = queuePosition(index, tracks.size)
                val shift =
                    when {
                        draggingId == null || index == dragFrom -> 0f
                        dragFrom >= 0 && dragTo > dragFrom && index in (dragFrom + 1)..dragTo ->
                            -rowStepPx
                        dragFrom >= 0 && dragTo < dragFrom && index in dragTo until dragFrom ->
                            rowStepPx
                        else -> 0f
                    }
                key(dragEpoch) {
                    QueueTrackRow(
                        track = track,
                        position = position,
                        active = active,
                        isPlaying = isPlaying,
                        canDrag = canReorder,
                        hidden = dragging,
                        shiftPx = shift,
                        onClick = { onPlayTrack(track) },
                    )
                }
            }
        }
        if (topFade > 0.001f) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(ListFade)
                        .graphicsLayer { alpha = topFade }
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(background, background.copy(alpha = 0f)),
                                startY = 0f,
                                endY = fadePx,
                            ),
                        ),
            )
        }
        if (bottomFade > 0.001f) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(ListFade)
                        .graphicsLayer { alpha = bottomFade }
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(background.copy(alpha = 0f), background),
                                startY = 0f,
                                endY = fadePx,
                            ),
                        ),
            )
        }
    }
}

@Composable
private fun QueueTrackRow(
    track: Track,
    position: ClusterPosition,
    active: Boolean,
    isPlaying: Boolean,
    canDrag: Boolean,
    hidden: Boolean,
    shiftPx: Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val activeContainer =
        if (dark) {
            lerpColor(scheme.surfaceContainerHigh, scheme.primary, 0.22f)
        } else {
            scheme.primaryContainer
        }
    val activeTitle = if (dark) scheme.primary else scheme.onPrimaryContainer
    val activeArtist =
        if (dark) {
            scheme.onSurface.copy(alpha = 0.85f)
        } else {
            scheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
    val activeHandle =
        if (dark) {
            scheme.onSurface.copy(alpha = 0.75f)
        } else {
            scheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.985f) else 1f,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 650f,
                ),
            label = "queue-row-press",
        )
    val shapeProgress by
        animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = motionTween(RowMorphDurationMs, easing = RowMorphEasing),
            label = "queue-row-shape",
        )
    val rowShape = remember(position, shapeProgress) { ClusterMorphShape(position, shapeProgress) }
    val container by
        animateColorAsState(
            targetValue =
                if (active) {
                    activeContainer
                } else {
                    scheme.surfaceContainerHigh
                },
            animationSpec = motionTween(240),
            label = "queue-row-container",
        )
    val titleColor by
        animateColorAsState(
            targetValue = if (active) activeTitle else scheme.onSurface,
            animationSpec = motionTween(240),
            label = "queue-row-title",
        )
    val artistColor =
        if (active) activeArtist else scheme.onSurfaceVariant
    val handleColor =
        if (active) activeHandle else scheme.onSurfaceVariant
    val shift by
        animateFloatAsState(
            targetValue = shiftPx,
            animationSpec = motionTween(160, easing = FastOutSlowInEasing),
            label = "queue-row-shift",
        )
    val handleModifier = Modifier.alpha(if (canDrag) 1f else 0.38f)
    Box(
        modifier =
            Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    translationY = shift
                }
                .fillMaxWidth()
                .height(RowHeight)
                .alpha(if (hidden) 0f else 1f)
                .clip(rowShape)
                .background(container),
    ) {
        QueueRowContent(
            track = track,
            active = active,
            isPlaying = isPlaying,
            titleColor = titleColor,
            artistColor = artistColor,
            handleColor = handleColor,
            handleModifier = handleModifier,
            contentModifier =
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        )
    }
}

@Composable
private fun QueueFloatingRow(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val activeContainer =
        if (dark) {
            lerpColor(scheme.surfaceContainerHigh, scheme.primary, 0.22f)
        } else {
            scheme.primaryContainer
        }
    val activeTitle = if (dark) scheme.primary else scheme.onPrimaryContainer
    val activeArtist =
        if (dark) {
            scheme.onSurface.copy(alpha = 0.85f)
        } else {
            scheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
    val activeHandle =
        if (dark) {
            scheme.onSurface.copy(alpha = 0.75f)
        } else {
            scheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
    val shape = RoundedCornerShape(RowHeight / 2)
    val container = if (active) activeContainer else scheme.surfaceContainerHighest
    val titleColor = if (active) activeTitle else scheme.onSurface
    val artistColor =
        if (active) activeArtist else scheme.onSurfaceVariant
    val handleColor =
        if (active) activeHandle else scheme.onSurfaceVariant
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.03f
                    scaleY = 1.03f
                }
                .clip(shape)
                .background(container),
    ) {
        QueueRowContent(
            track = track,
            active = active,
            isPlaying = isPlaying,
            titleColor = titleColor,
            artistColor = artistColor,
            handleColor = handleColor,
            handleModifier = Modifier,
        )
    }
}

@Composable
private fun QueueRowContent(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    titleColor: Color,
    artistColor: Color,
    handleColor: Color,
    handleModifier: Modifier,
    contentModifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = contentModifier.fillMaxSize().padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(ArtworkSize).clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            TrackArtwork(
                track = track,
                modifier = Modifier.fillMaxSize().coverParallax(),
                iconSize = ArtworkIconSize,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (active) scheme.primary else Color.Black.copy(alpha = 0.38f),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = active && isPlaying,
                    transitionSpec = {
                        (fadeIn(motionTween(150)) + scaleIn(initialScale = 0.8f)) togetherWith
                            (fadeOut(motionTween(100)) + scaleOut(targetScale = 0.8f))
                    },
                    label = "queue-row-play-icon",
                    contentAlignment = Alignment.Center,
                ) { pause ->
                    Icon(
                        painter =
                            painterResource(
                                if (pause) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                            ),
                        contentDescription =
                            stringResource(
                                if (active && isPlaying) R.string.action_pause else R.string.action_play,
                            ),
                        tint = if (active) scheme.onPrimary else Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist.ifBlank { stringResource(R.string.artist_unknown) },
                style = MaterialTheme.typography.bodyMedium,
                color = artistColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier =
                Modifier
                    .width(HandleWidth)
                    .fillMaxHeight()
                    .then(handleModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle),
                contentDescription = stringResource(R.string.queue_drag_handle),
                tint = handleColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun QueueFallback(
    text: String,
    iconRes: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StateGap),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(StateBadgeSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(StateIconSize),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QueueSnackbar(
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val actionColor =
        if (scheme.inverseSurface.luminance() > 0.5f) {
            scheme.inverseOnSurface
        } else {
            scheme.inversePrimary
        }
    val interactionSource = remember { MutableInteractionSource() }
    PressHaptics(interactionSource)
    Row(
        modifier =
            modifier
                .height(SnackbarHeight)
                .clip(RoundedCornerShape(SnackbarCorner))
                .background(scheme.inverseSurface)
                .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.queue_order_changed),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.inverseOnSurface,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onUndo,
                    )
                    .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.queue_undo),
                style = MaterialTheme.typography.labelLarge,
                color = actionColor,
            )
        }
    }
}

@Composable
private fun QueueMainMenu(
    canShuffle: Boolean,
    canUndo: Boolean,
    onSort: () -> Unit,
    onShuffle: () -> Unit,
    onUndo: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(GlassMenuPadding),
        verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
    ) {
        GlassMenuRow(
            label = stringResource(R.string.queue_sort_action),
            iconRes = R.drawable.ic_sort,
            trailingRes = R.drawable.ic_chevron_right,
            enabled = canShuffle,
            first = true,
            last = false,
            onClick = onSort,
        )
        GlassMenuRow(
            label = stringResource(R.string.queue_shuffle),
            iconRes = R.drawable.ic_shuffle,
            enabled = canShuffle,
            first = false,
            last = false,
            onClick = onShuffle,
        )
        GlassMenuRow(
            label = stringResource(R.string.queue_undo),
            iconRes = R.drawable.ic_undo,
            enabled = canUndo,
            first = false,
            last = true,
            onClick = onUndo,
        )
    }
}

@Composable
private fun SortMenuPage(
    onBack: () -> Unit,
    onPick: (QueueSort) -> Unit,
    onOriginal: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(GlassMenuPadding),
        verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
    ) {
        GlassMenuRow(
            label = stringResource(R.string.queue_sort_title),
            iconRes = R.drawable.ic_arrow_back,
            first = true,
            last = true,
            onClick = onBack,
        )
        Spacer(Modifier.height(GlassMenuGap - GlassMenuSeam * 2))
        GlassMenuRow(
            label = stringResource(R.string.playlists_sort_name_asc),
            first = true,
            last = false,
            onClick = { onPick(QueueSort.NameAsc) },
        )
        GlassMenuRow(
            label = stringResource(R.string.playlists_sort_name_desc),
            first = false,
            last = false,
            onClick = { onPick(QueueSort.NameDesc) },
        )
        GlassMenuRow(
            label = stringResource(R.string.queue_sort_artist),
            first = false,
            last = false,
            onClick = { onPick(QueueSort.Artist) },
        )
        GlassMenuRow(
            label = stringResource(R.string.queue_sort_duration),
            first = false,
            last = false,
            onClick = { onPick(QueueSort.Duration) },
        )
        GlassMenuRow(
            label = stringResource(R.string.queue_sort_original),
            first = false,
            last = true,
            onClick = onOriginal,
        )
    }
}
