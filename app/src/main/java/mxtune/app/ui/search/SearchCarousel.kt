@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.search

import mxtune.app.theme.pressTarget
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.search.DownloadState
import mxtune.app.search.RemoteTrack
import mxtune.app.ui.PressHaptics

private val CarouselHeight = 196.dp
private val CarouselPreferredItemWidth = 152.dp
private val CarouselItemCorner = 28.dp
private val CarouselItemPressedCorner = 20.dp
private val CarouselCompactWidth = 88.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecommendationSection(
    tracks: List<RemoteTrack>,
    previewKey: String?,
    previewPlaying: Boolean,
    previewLoading: Boolean,
    states: Map<String, DownloadState>,
    downloaded: Map<String, Long>,
    onPlay: (RemoteTrack) -> Unit,
    onDownload: (RemoteTrack) -> Unit,
    onShowAll: () -> Unit,
    onOpenTrack: (RemoteTrack, Rect?, Rect?, PreviewOrigin) -> Unit,
    onScrollStart: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val carouselState = rememberCarouselState { tracks.size }
    val flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state = carouselState)
    LaunchedEffect(carouselState) {
        snapshotFlow { carouselState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) onScrollStart()
        }
    }
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.search_recommendations),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = SearchSidePadding),
        )
        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = CarouselPreferredItemWidth,
            modifier = Modifier.fillMaxWidth().height(CarouselHeight),
            itemSpacing = 8.dp,
            flingBehavior = flingBehavior,
            contentPadding =
                PaddingValues(
                    start = SearchSidePadding,
                    end = SearchSidePadding,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
        ) { index ->
            val track = tracks[index]
            val isCurrent = previewKey == track.key
            CarouselTrackCard(
                track = track,
                isPlaying = isCurrent && previewPlaying,
                isLoading = isCurrent && previewLoading,
                downloadState = states[track.key],
                isDownloaded = track.key in downloaded,
                onPlay = { onPlay(track) },
                onDownload = { onDownload(track) },
                onOpen = { bounds, art, origin -> onOpenTrack(track, bounds, art, origin) },
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = SearchSidePadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            SearchPillButton(
                label = stringResource(R.string.search_show_all),
                onClick = onShowAll,
            )
        }
    }
}

@Composable
internal fun RecommendationLoading(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.search_recommendations),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = SearchSidePadding),
        )
        Box(
            modifier = Modifier.fillMaxWidth().height(CarouselHeight).padding(top = 8.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            LoadingIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.material3.carousel.CarouselItemScope.CarouselTrackCard(
    track: RemoteTrack,
    isPlaying: Boolean,
    isLoading: Boolean,
    downloadState: DownloadState?,
    isDownloaded: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpen: (Rect?, Rect?, PreviewOrigin) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val playInteraction = remember { MutableInteractionSource() }
    val boundsRef = remember { arrayOfNulls<Rect>(1) }
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.97f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "carousel-card-press",
        )
    val corner by
        animateDpAsState(
            targetValue = if (pressed) CarouselItemPressedCorner else CarouselItemCorner,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "carousel-card-corner",
        )
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .maskClip(RoundedCornerShape(corner))
                .background(scheme.surfaceContainerHigh)
                .onGloballyPositioned { boundsRef[0] = it.boundsInRoot() },
    ) {
        val compact = maxWidth < CarouselCompactWidth
        RemoteArtwork(
            url = track.coverUrl,
            modifier = Modifier.fillMaxSize(),
            iconSize = if (compact) 20.dp else 32.dp,
            iconTint = Color.White.copy(alpha = 0.85f),
        )
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            onOpen(
                                boundsRef[0],
                                boundsRef[0],
                                PreviewOrigin(
                                    CarouselItemCorner,
                                    CarouselItemCorner,
                                    CarouselItemCorner,
                                ),
                            )
                        },
                    ),
        )
        val playButtonModifier =
            Modifier
                .align(Alignment.Center)
                .size(if (compact) 40.dp else 48.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    onClick = onPlay,
                )
        Box(
            modifier = playButtonModifier,
            contentAlignment = Alignment.Center,
        ) {
        Box(
            modifier =
                Modifier
                    .size(if (compact) 24.dp else 36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState =
                    when {
                        isLoading -> CarouselGlyph.Loading
                        isPlaying -> CarouselGlyph.Playing
                        else -> CarouselGlyph.Paused
                    },
                transitionSpec = {
                    (fadeIn(motionTween(160)) + scaleIn(motionTween(160), initialScale = 0.75f)) togetherWith
                        (fadeOut(motionTween(120)) + scaleOut(motionTween(120), targetScale = 0.75f))
                },
                label = "carousel-play-glyph",
            ) { glyph ->
                when (glyph) {
                    CarouselGlyph.Loading ->
                        LoadingIndicator(
                            modifier = Modifier.size(if (compact) 14.dp else 18.dp),
                            color = Color.White,
                        )
                    CarouselGlyph.Playing ->
                        Icon(
                            painter = painterResource(R.drawable.ic_pause),
                            contentDescription = stringResource(R.string.action_pause),
                            tint = Color.White,
                            modifier = Modifier.size(if (compact) 14.dp else 20.dp),
                        )
                    CarouselGlyph.Paused ->
                        Icon(
                            painter = painterResource(R.drawable.ic_play_arrow),
                            contentDescription = stringResource(R.string.action_play),
                            tint = Color.White,
                            modifier = Modifier.size(if (compact) 14.dp else 20.dp),
                        )
                }
            }
        }
        }
        if (!compact && isDownloaded) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.search_downloaded),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (compact && isDownloaded) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.search_downloaded),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        if (!compact) {
            if (!isDownloaded) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable(onClick = onDownload),
                    contentAlignment = Alignment.Center,
                ) {
                    CarouselDownloadGlyph(
                        downloadState = downloadState,
                        isDownloaded = false,
                        compact = false,
                    )
                }
            }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Column {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (track.artist.isNotBlank()) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CarouselDownloadGlyph(
    downloadState: DownloadState?,
    isDownloaded: Boolean,
    compact: Boolean,
) {
    val mode =
        when {
            isDownloaded -> CarouselDownloadMode.Done
            downloadState is DownloadState.Downloading && downloadState.progress != null ->
                CarouselDownloadMode.Progress
            downloadState is DownloadState.Resolving ||
                downloadState is DownloadState.Downloading ||
                downloadState is DownloadState.Saving -> CarouselDownloadMode.Loading
            else -> CarouselDownloadMode.Idle
        }
    val progress = (downloadState as? DownloadState.Downloading)?.progress
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            (fadeIn(motionTween(180)) + scaleIn(motionTween(180), initialScale = 0.8f)) togetherWith
                (fadeOut(motionTween(120)) + scaleOut(motionTween(120), targetScale = 0.84f))
        },
        label = "carousel-download-glyph",
    ) { current ->
        val size = if (compact) 16.dp else 20.dp
        when (current) {
            CarouselDownloadMode.Idle ->
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = stringResource(R.string.search_download),
                    tint = Color.White,
                    modifier = Modifier.size(size),
                )
            CarouselDownloadMode.Loading ->
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(size + 2.dp),
                    color = Color.White,
                    trackColor = Color.Transparent,
                )
            CarouselDownloadMode.Progress ->
                CircularWavyProgressIndicator(
                    progress = { progress ?: 0f },
                    modifier = Modifier.size(size + 2.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            CarouselDownloadMode.Done ->
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.search_downloaded),
                    tint = Color.White,
                    modifier = Modifier.size(size),
                )
        }
    }
}

private enum class CarouselGlyph { Paused, Playing, Loading }

private enum class CarouselDownloadMode { Idle, Loading, Progress, Done }
