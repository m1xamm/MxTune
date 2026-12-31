package mxtune.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import kotlin.math.roundToInt
import mxtune.app.R
import mxtune.app.data.Playlist
import mxtune.app.data.PlaylistStore
import mxtune.app.search.DurationStopsSeconds
import mxtune.app.search.SearchFilters
import mxtune.app.search.SearchController
import mxtune.app.search.SearchSource
import mxtune.app.search.formatStop
import mxtune.app.search.stopSeconds
import mxtune.app.ui.player.GlassMenuCorner
import mxtune.app.ui.player.GlassMenuGap
import mxtune.app.ui.player.GlassMenuGlassAlpha
import mxtune.app.ui.player.GlassMenuMorphDurationMs
import mxtune.app.ui.player.GlassMenuPadding
import mxtune.app.ui.player.GlassMenuRow
import mxtune.app.ui.player.GlassMenuRowHeight
import mxtune.app.ui.player.GlassMenuScrimDark
import mxtune.app.ui.player.GlassMenuScrimLight
import mxtune.app.ui.player.GlassMenuSeam
import mxtune.app.ui.player.GlassMenuSwoopEasing
import mxtune.app.ui.player.GlassMenuWidth
import mxtune.app.ui.player.glassMenuRowColor

private val MenuSliderHeight = 48.dp
private val MenuButtonCorner = 20.dp
private const val MenuMaxTargetRows = 5

private enum class SearchMenuPage { Main, Target }

@Composable
fun SearchContextMenu(
    open: Boolean,
    anchor: Rect?,
    controller: SearchController,
    store: PlaylistStore,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    var page by remember { mutableStateOf(SearchMenuPage.Main) }
    val filters = controller.filters
    val targetName = controller.targetPlaylist ?: stringResource(R.string.playlists_all_tracks)
    val durationLabel =
        if (filters.durationEnabled) {
            stringResource(
                R.string.search_filter_duration_range,
                formatStop(stopSeconds(filters.durationMinStop)),
                formatStop(stopSeconds(filters.durationMaxStop)),
            )
        } else {
            stringResource(R.string.search_filter_duration)
        }
    val mainHeight =
        GlassMenuPadding * 2 +
            GlassMenuRowHeight * 6 +
            GlassMenuSeam * 5 +
            GlassMenuGap +
            GlassMenuRowHeight +
            if (filters.durationEnabled) GlassMenuGap + MenuSliderHeight else 0.dp
    val options = remember(page, open) {
        if (page == SearchMenuPage.Target) store.load() else emptyList()
    }
    val optionCount = if (page == SearchMenuPage.Target) options.size + 1 else 0
    val visibleTargetRows = optionCount.coerceIn(1, MenuMaxTargetRows)
    val targetHeight =
        GlassMenuPadding * 2 +
            GlassMenuRowHeight +
            GlassMenuGap +
            GlassMenuRowHeight * visibleTargetRows +
            GlassMenuSeam * (visibleTargetRows - 1)
    val targetHeightDp = if (page == SearchMenuPage.Target) targetHeight else mainHeight
    val targetHeightPx = with(density) { targetHeightDp.toPx() }
    val animatedTargetHeightPx by
        animateFloatAsState(
            targetValue = targetHeightPx,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "search-menu-height",
        )
    val morph by
        animateFloatAsState(
            targetValue = if (open) 1f else 0f,
            animationSpec = motionTween(GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "search-menu-morph",
        )

    LaunchedEffect(open) {
        if (open) page = SearchMenuPage.Main
    }
    BackHandler(enabled = open) {
        if (page == SearchMenuPage.Target) {
            page = SearchMenuPage.Main
        } else {
            onDismiss()
        }
    }

    if (!open && morph <= 0.001f) return
    val anchorRect = anchor ?: return
    val menuWidthPx = with(density) { GlassMenuWidth.toPx() }
    val panelWidthPx = lerp(anchorRect.width, menuWidthPx, morph)
    val panelHeightPx = lerp(anchorRect.height, animatedTargetHeightPx, morph)
    val panelLeftPx = anchorRect.right - panelWidthPx
    val panelTopPx = anchorRect.top
    val cornerPx =
        with(density) {
            lerp(MenuButtonCorner.value, GlassMenuCorner.value, morph).dp.toPx()
        }
    val shape = RoundedCornerShape(with(density) { cornerPx.toDp() })
    val buttonBackground = scheme.onSurface.copy(alpha = 0.1f)
    val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
    val background =
        androidx.compose.ui.graphics.lerp(buttonBackground, glassBackground, morph)
    val contentAlpha = ((morph - 0.75f) / 0.25f).coerceIn(0f, 1f)

    Box(
        modifier
            .fillMaxSize()
            .background(
                Color.Black.copy(
                    alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * morph,
                ),
            )
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                enabled = open,
                onClick = onDismiss,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(panelLeftPx.roundToInt(), panelTopPx.roundToInt()) }
                    .size(
                        with(density) { panelWidthPx.toDp() },
                        with(density) { panelHeightPx.toDp() },
                    )
                    .clip(shape)
                    .then(
                        if (morph > 0.001f) {
                            Modifier.interfaceGlass(hazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(background)
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    ),
        ) {
            if (contentAlpha > 0f) {
                Box(Modifier.fillMaxSize().alpha(contentAlpha)) {
                    Crossfade(
                        targetState = page,
                        animationSpec = motionTween(170),
                        label = "search-menu-page",
                        modifier = Modifier.fillMaxSize(),
                    ) { current ->
                        when (current) {
                            SearchMenuPage.Main ->
                                SearchMenuMain(
                                    filters = filters,
                                    durationLabel = durationLabel,
                                    targetName = targetName,
                                    controller = controller,
                                    onOpenTarget = {
                                        page = SearchMenuPage.Target
                                    },
                                )
                            SearchMenuPage.Target ->
                                SearchMenuTargets(
                                    controller = controller,
                                    options = options,
                                    onBack = { page = SearchMenuPage.Main },
                                    onPick = { name ->
                                        controller.chooseTarget(name)
                                        onDismiss()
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
private fun SearchMenuMain(
    filters: SearchFilters,
    durationLabel: String,
    targetName: String,
    controller: SearchController,
    onOpenTarget: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(GlassMenuPadding)) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassMenuSeam)) {
            GlassMenuRow(
                label = stringResource(R.string.search_filter_hide_downloaded),
                first = true,
                last = false,
                selected = filters.hideDownloaded,
                trailingRes = if (filters.hideDownloaded) R.drawable.ic_check else null,
                onClick = { controller.toggleHideDownloaded() },
            )
            GlassMenuRow(
                label = stringResource(R.string.search_filter_cover),
                first = false,
                last = false,
                selected = filters.onlyWithCover,
                trailingRes = if (filters.onlyWithCover) R.drawable.ic_check else null,
                onClick = { controller.toggleOnlyWithCover() },
            )
            GlassMenuRow(
                label = durationLabel,
                first = false,
                last = false,
                selected = filters.durationEnabled,
                trailingRes = if (filters.durationEnabled) R.drawable.ic_check else null,
                onClick = { controller.setDurationEnabled(!filters.durationEnabled) },
            )
            SearchSource.entries.forEachIndexed { index, source ->
                val selected = source in filters.sources
                GlassMenuRow(
                    label = stringResource(source.labelRes),
                    first = false,
                    last = index == SearchSource.entries.lastIndex,
                    selected = selected,
                    trailingRes = if (selected) R.drawable.ic_check else null,
                    onClick = { controller.toggleSource(source) },
                )
            }
        }
        if (filters.durationEnabled) {
            Spacer(Modifier.height(GlassMenuGap))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(MenuSliderHeight)
                        .clip(RoundedCornerShape(20.dp))
                        .background(glassMenuRowColor().copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp),
            ) {
                val lastStop = DurationStopsSeconds.lastIndex
                RangeSlider(
                    value = filters.durationMinStop.toFloat()..filters.durationMaxStop.toFloat(),
                    onValueChange = { range ->
                        controller.setDurationRange(
                            range.start.roundToInt(),
                            range.endInclusive.roundToInt(),
                        )
                    },
                    valueRange = 0f..lastStop.toFloat(),
                    steps = lastStop - 1,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(GlassMenuGap))
        GlassMenuRow(
            label = stringResource(R.string.search_save_to, targetName),
            first = true,
            last = true,
            trailingRes = R.drawable.ic_chevron_right,
            selected = false,
            onClick = onOpenTarget,
        )
    }
}

@Composable
private fun SearchMenuTargets(
    controller: SearchController,
    options: List<Playlist>,
    onBack: () -> Unit,
    onPick: (String?) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(GlassMenuPadding)) {
        GlassMenuRow(
            label = stringResource(R.string.search_back),
            first = true,
            last = true,
            iconRes = R.drawable.ic_arrow_back,
            onClick = onBack,
        )
        Spacer(Modifier.height(GlassMenuGap))
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
        ) {
            val entries =
                listOf<Pair<String?, Int>>(null to R.drawable.ic_music_note) +
                    options.map { it.name to R.drawable.ic_nav_playlists }
            val current = controller.targetPlaylist
            entries.forEachIndexed { index, (name, iconRes) ->
                val selected = current == name
                GlassMenuRow(
                    label = name ?: stringResource(R.string.playlists_all_tracks),
                    iconRes = iconRes,
                    selected = selected,
                    trailingRes = if (selected) R.drawable.ic_check else null,
                    first = index == 0,
                    last = index == entries.lastIndex,
                    onClick = { onPick(name) },
                )
            }
        }
    }
}
