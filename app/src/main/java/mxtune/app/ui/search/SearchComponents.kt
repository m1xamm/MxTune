@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.search

import mxtune.app.ui.coverParallax
import mxtune.app.theme.pressTarget
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.search.DownloadState
import mxtune.app.search.RemoteAlbum
import mxtune.app.search.RemoteArtist
import mxtune.app.search.RemoteTrack
import mxtune.app.search.SearchCategory
import mxtune.app.search.formatDuration
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

internal val SearchSidePadding = 16.dp
internal val SearchTopPadding = 12.dp
internal val SearchGap = 12.dp
internal val SearchListBottomPadding: Dp
    @Composable get() = 96.dp + LocalMiniPlayerBottomSpace.current
internal val SearchCoverSize = 48.dp
internal val SearchCoverCorner = 12.dp
internal val SearchRowSeam = 2.dp
private val ClusterOuterCorner = 20.dp
private val ClusterInnerCorner = 4.dp

data class PreviewOrigin(
    val cardTopCorner: Dp,
    val cardBottomCorner: Dp,
    val artCorner: Dp,
)

private fun previewOrigin(position: ClusterPosition): PreviewOrigin =
    PreviewOrigin(
        cardTopCorner =
            if (position == ClusterPosition.Single || position == ClusterPosition.Top) {
                ClusterOuterCorner
            } else {
                ClusterInnerCorner
            },
        cardBottomCorner =
            if (position == ClusterPosition.Single || position == ClusterPosition.Bottom) {
                ClusterOuterCorner
            } else {
                ClusterInnerCorner
            },
        artCorner = SearchCoverCorner,
    )

internal fun LazyItemScope.searchItemAnimation(base: Modifier = Modifier): Modifier =
    base.animateItem(
        fadeInSpec = motionTween(180),
        placementSpec =
            motionSpring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        fadeOutSpec = motionTween(120),
    )

private enum class PreviewGlyph { Paused, Playing, Loading }

@Composable
internal fun SearchTrackRow(
    track: RemoteTrack,
    position: ClusterPosition,
    isPlaying: Boolean,
    isLoading: Boolean,
    downloadState: DownloadState?,
    isDownloaded: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpen: (Rect?, Rect?, PreviewOrigin) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val boundsRef = remember { arrayOfNulls<Rect>(1) }
    val coverInteraction = remember { MutableInteractionSource() }
    val coverPressed by coverInteraction.collectIsPressedAsState()
    PressHaptics(coverInteraction)
    val coverScale by
        animateFloatAsState(
            targetValue = if (coverPressed) pressTarget(0.93f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-cover-press",
        )
    val coverCorner by
        animateDpAsState(
            targetValue = if (coverPressed) 6.dp else SearchCoverCorner,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-cover-corner",
        )
    ClusterRow(
        position = position,
        containerColor = scheme.surfaceContainerHigh,
        modifier = modifier.onGloballyPositioned { boundsRef[0] = it.boundsInRoot() },
        onClick = {
            val card = boundsRef[0]
            val art =
                card?.let {
                    val pad = with(density) { 16.dp.toPx() }
                    val size = with(density) { SearchCoverSize.toPx() }
                    Rect(
                        left = it.left + pad,
                        top = it.top + (it.height - size) / 2f,
                        right = it.left + pad + size,
                        bottom = it.top + (it.height + size) / 2f,
                    )
                }
            onOpen(card, art, previewOrigin(position))
        },
    ) {
        Box(
            modifier =
                Modifier
                    .size(SearchCoverSize)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .clip(RoundedCornerShape(coverCorner))
                    .clickable(
                        interactionSource = coverInteraction,
                        indication = null,
                        onClick = onPlay,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            RemoteArtwork(
                url = track.coverUrl,
                modifier = Modifier.fillMaxSize().coverParallax(),
                iconSize = 22.dp,
            )
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState =
                        when {
                            isLoading -> PreviewGlyph.Loading
                            isPlaying -> PreviewGlyph.Playing
                            else -> PreviewGlyph.Paused
                        },
                    transitionSpec = {
                        (fadeIn(motionTween(160)) + scaleIn(motionTween(160), initialScale = 0.75f)) togetherWith
                            (fadeOut(motionTween(120)) + scaleOut(motionTween(120), targetScale = 0.75f))
                    },
                    label = "search-preview-glyph",
                ) { glyph ->
                    when (glyph) {
                        PreviewGlyph.Loading ->
                            LoadingIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                            )
                        PreviewGlyph.Playing ->
                            Icon(
                                painter = painterResource(R.drawable.ic_pause),
                                contentDescription = stringResource(R.string.action_pause),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        PreviewGlyph.Paused ->
                            Icon(
                                painter = painterResource(R.drawable.ic_play_arrow),
                                contentDescription = stringResource(R.string.action_play),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val subtitle =
                    listOfNotNull(
                            track.artist.ifBlank {
                                stringResource(R.string.artist_unknown)
                            },
                            track.album?.takeIf { it.isNotBlank() },
                        )
                        .joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (track.durationMs > 0L) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        DownloadControl(
            downloadState = downloadState,
            isDownloaded = isDownloaded,
            onDownload = onDownload,
        )
    }
}

@Composable
private fun DownloadControl(
    downloadState: DownloadState?,
    isDownloaded: Boolean,
    onDownload: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val mode =
        when {
            isDownloaded -> DownloadMode.Done
            downloadState is DownloadState.Downloading && downloadState.progress != null ->
                DownloadMode.Progress
            downloadState is DownloadState.Resolving ||
                downloadState is DownloadState.Downloading ||
                downloadState is DownloadState.Saving -> DownloadMode.Indeterminate
            else -> DownloadMode.Idle
        }
    val progress = (downloadState as? DownloadState.Downloading)?.progress
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            (fadeIn(motionTween(200)) + scaleIn(motionTween(200), initialScale = 0.78f)) togetherWith
                (fadeOut(motionTween(120)) + scaleOut(motionTween(120), targetScale = 0.84f))
        },
        contentKey = { it },
        label = "search-download-control",
    ) { current ->
        when (current) {
            DownloadMode.Idle ->
                SearchIconButton(
                    iconRes = R.drawable.ic_download,
                    label = stringResource(R.string.search_download),
                    onClick = onDownload,
                )
            DownloadMode.Indeterminate ->
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = scheme.onSurfaceVariant,
                        trackColor = Color.Transparent,
                    )
                }
            DownloadMode.Progress ->
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(
                        progress = { progress ?: 0f },
                        modifier = Modifier.size(24.dp),
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                    )
                }
            DownloadMode.Done ->
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = stringResource(R.string.search_downloaded),
                        tint = scheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
        }
    }
}

private enum class DownloadMode { Idle, Indeterminate, Progress, Done }

@Composable
internal fun SearchArtistRow(
    artist: RemoteArtist,
    position: ClusterPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ClusterRow(
        position = position,
        containerColor = scheme.surfaceContainerHigh,
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(
            modifier =
                Modifier
                    .size(SearchCoverSize)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            RemoteArtwork(
                url = artist.avatarUrl,
                modifier = Modifier.fillMaxSize(),
                iconSize = 22.dp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun SearchAlbumRow(
    album: RemoteAlbum,
    position: ClusterPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ClusterRow(
        position = position,
        containerColor = scheme.surfaceContainerHigh,
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(
            modifier =
                Modifier
                    .size(SearchCoverSize)
                    .clip(RoundedCornerShape(SearchCoverCorner))
                    .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            RemoteArtwork(
                url = album.coverUrl,
                modifier = Modifier.fillMaxSize(),
                iconSize = 22.dp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = album.name,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (album.artist.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun SearchAlbumCard(
    album: RemoteAlbum,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.96f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-album-press",
        )
    val corner by
        animateDpAsState(
            targetValue = if (pressed) 10.dp else 16.dp,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-album-corner",
        )
    Column(
        modifier =
            modifier
                .width(112.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(corner))
                    .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            RemoteArtwork(
                url = album.coverUrl,
                modifier = Modifier.fillMaxSize(),
                iconSize = 28.dp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.name,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (album.artist.isNotBlank()) {
            Text(
                text = album.artist,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SearchCategoryGroup(
    selected: SearchCategory,
    onSelect: (SearchCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchCategory.entries.forEachIndexed { index, category ->
            SearchCategoryButton(
                category = category,
                selected = category == selected,
                first = index == 0,
                last = index == SearchCategory.entries.lastIndex,
                onClick = { onSelect(category) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SearchCategoryButton(
    category: SearchCategory,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.97f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-category-press",
        )
    val innerCorner by
        animateDpAsState(
            targetValue =
                when {
                    selected -> 20.dp
                    pressed -> 4.dp
                    else -> 8.dp
                },
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-category-corner",
        )
    val container by
        animateColorAsState(
            targetValue = if (selected) scheme.primary else scheme.surfaceContainerHigh,
            animationSpec = motionTween(220),
            label = "search-category-container",
        )
    val contentColor by
        animateColorAsState(
            targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            animationSpec = motionTween(220),
            label = "search-category-content",
        )
    val outer = 20.dp
    val shape =
        RoundedCornerShape(
            topStart = if (first) outer else innerCorner,
            bottomStart = if (first) outer else innerCorner,
            topEnd = if (last) outer else innerCorner,
            bottomEnd = if (last) outer else innerCorner,
        )
    Box(
        modifier =
            modifier
                .semantics { this.selected = selected }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .background(container),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(category.labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun SearchIconButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.9f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-icon-press",
        )
    Box(
        modifier =
            modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun SearchPillButton(
    label: String,
    loading: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    if (!loading) PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed && !loading) pressTarget(0.97f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "search-pill-press",
        )
    Box(
        modifier =
            modifier
                .height(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = !loading,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                LoadingIndicator(
                    modifier = Modifier.size(18.dp),
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun SearchStateBadge(
    iconRes: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.fillMaxSize().padding(top = 32.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

@Composable
internal fun SearchErrorState(onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxSize().padding(top = 32.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_search),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.search_error),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            SearchPillButton(label = stringResource(R.string.search_retry), onClick = onRetry)
        }
    }
}

@Composable
internal fun SearchLoadingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(top = 28.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        LoadingIndicator(
            modifier = Modifier.size(48.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
