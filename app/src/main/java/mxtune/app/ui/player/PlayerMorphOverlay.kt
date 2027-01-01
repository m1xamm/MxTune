package mxtune.app.ui.player

import mxtune.app.theme.BlurTarget
import mxtune.app.theme.Effects
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.media3.common.Player
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import mxtune.app.ui.interfaceSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.data.LyricLine
import mxtune.app.data.LyricWordFadeMs
import mxtune.app.data.Lyrics
import mxtune.app.data.LyricsRepository
import mxtune.app.data.PlaylistStore
import mxtune.app.data.Track
import mxtune.app.data.activeLyricIndex
import mxtune.app.data.interpolatedLyricPosition
import mxtune.app.data.lyricTokenRanges
import mxtune.app.data.lyricWordStarts
import mxtune.app.player.PlayerController
import mxtune.app.player.PreviewPlayer
import mxtune.app.search.DownloadState
import mxtune.app.theme.ThemeSettings
import mxtune.app.player.PlayerSettings
import mxtune.app.player.LyricsAppearance
import mxtune.app.player.ProgressAppearance
import mxtune.app.ui.CardScrim
import mxtune.app.ui.BackPreviewShrink
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.WavyProgress
import mxtune.app.ui.displayCornerRadius
import mxtune.app.ui.home.TrackActions
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.search.PreviewOrigin
import mxtune.app.ui.search.RemoteArtwork

private val ContentPadding = 24.dp
private val HeaderHeight = 64.dp
private val SheetTopCorner = 24.dp
private val InfoGap = 24.dp
private val SeekGap = 20.dp
private val ControlsGap = 24.dp
private val ControlsHeight = 64.dp
private val BottomBarHeight = 40.dp
private val BottomBarMargin = 16.dp
private val BottomBarMinGap = 24.dp
private val HeartSize = 40.dp
private val HeartGap = 12.dp
private val ArtCornerStart = 20.dp
private val ArtCornerEnd = 28.dp
private val TransportPadding = 12.dp
private val PrevNextSize = 48.dp
private val PrevNextPressedWidth = 56.dp
private val PrevNextPressedCorner = 12.dp
private val TransportPressedCorner = 12.dp
private val TransportGap = 8.dp
private val PlayHeight = 64.dp
private val PlayPausedWidth = 80.dp
private val PlayPlayingWidth = 96.dp
private val PlayPressGrow = 8.dp
private val PlayPausedCorner = 28.dp
private val PlayPlayingCorner = 16.dp
private val PlayPressedCorner = 12.dp
private val CenterIconSize = 32.dp
internal val SmallActionSize = 48.dp
private val PillWidth = 56.dp
private val PillPressedWidth = 64.dp
private val PillSiblingWidth = 48.dp
private val PillHeight = 40.dp
private val PillCorner = 20.dp
private val PillPressedCorner = 8.dp
private val ClusterInnerCorner = 4.dp
private val ClusterSeam = 2.dp
private val SplitCardGap = 7.dp
private val SplitFlingVelocity = 450.dp
private const val SplitSwitchThreshold = 0.5f
private val ModeSwoopEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)
private const val LyricsMorphDurationMs = 360
private val SmallArtSize = 48.dp
private val SmallArtGap = 12.dp
private val SmallArtCorner = 12.dp
private val SmallArtIconSize = 20.dp
private val QueueSidePadding = 16.dp
private val QueueTopGap = 12.dp
private val LyricsEdgeGap = 8.dp
private val LyricsLineGap = 8.dp
private val LyricsFade = 80.dp
private val LyricsContentPadding = 72.dp
private val LyricsStateIconSize = 32.dp
private val LyricsStateBadgeSize = 64.dp
private val LyricsStateGap = 12.dp

@Immutable
private sealed interface LyricsUiState {
    data object Idle : LyricsUiState

    data object Loading : LyricsUiState

    data object NoTrack : LyricsUiState

    data object Missing : LyricsUiState

    data class Ready(val lyrics: Lyrics) : LyricsUiState
}

@Composable
private fun animatedSchemeColor(target: Color, spec: AnimationSpec<Color>): Color =
    animateColorAsState(
        targetValue = target,
        animationSpec = spec,
        label = "player-scheme-color",
    ).value

@Composable
private fun rememberAnimatedPlayerScheme(target: ColorScheme): ColorScheme {
    val spec: AnimationSpec<Color> =
        motionTween(durationMillis = 560, easing = FastOutSlowInEasing)
    return target.copy(
        primary = animatedSchemeColor(target.primary, spec),
        onPrimary = animatedSchemeColor(target.onPrimary, spec),
        primaryContainer = animatedSchemeColor(target.primaryContainer, spec),
        onPrimaryContainer = animatedSchemeColor(target.onPrimaryContainer, spec),
        inversePrimary = animatedSchemeColor(target.inversePrimary, spec),
        secondary = animatedSchemeColor(target.secondary, spec),
        onSecondary = animatedSchemeColor(target.onSecondary, spec),
        secondaryContainer = animatedSchemeColor(target.secondaryContainer, spec),
        onSecondaryContainer = animatedSchemeColor(target.onSecondaryContainer, spec),
        tertiary = animatedSchemeColor(target.tertiary, spec),
        onTertiary = animatedSchemeColor(target.onTertiary, spec),
        tertiaryContainer = animatedSchemeColor(target.tertiaryContainer, spec),
        onTertiaryContainer = animatedSchemeColor(target.onTertiaryContainer, spec),
        background = animatedSchemeColor(target.background, spec),
        onBackground = animatedSchemeColor(target.onBackground, spec),
        surface = animatedSchemeColor(target.surface, spec),
        onSurface = animatedSchemeColor(target.onSurface, spec),
        surfaceVariant = animatedSchemeColor(target.surfaceVariant, spec),
        onSurfaceVariant = animatedSchemeColor(target.onSurfaceVariant, spec),
        surfaceTint = animatedSchemeColor(target.surfaceTint, spec),
        inverseSurface = animatedSchemeColor(target.inverseSurface, spec),
        inverseOnSurface = animatedSchemeColor(target.inverseOnSurface, spec),
        error = animatedSchemeColor(target.error, spec),
        onError = animatedSchemeColor(target.onError, spec),
        errorContainer = animatedSchemeColor(target.errorContainer, spec),
        onErrorContainer = animatedSchemeColor(target.onErrorContainer, spec),
        outline = animatedSchemeColor(target.outline, spec),
        outlineVariant = animatedSchemeColor(target.outlineVariant, spec),
        surfaceBright = animatedSchemeColor(target.surfaceBright, spec),
        surfaceDim = animatedSchemeColor(target.surfaceDim, spec),
        surfaceContainer = animatedSchemeColor(target.surfaceContainer, spec),
        surfaceContainerHigh = animatedSchemeColor(target.surfaceContainerHigh, spec),
        surfaceContainerHighest = animatedSchemeColor(target.surfaceContainerHighest, spec),
        surfaceContainerLow = animatedSchemeColor(target.surfaceContainerLow, spec),
        surfaceContainerLowest = animatedSchemeColor(target.surfaceContainerLowest, spec),
        primaryFixed = animatedSchemeColor(target.primaryFixed, spec),
        primaryFixedDim = animatedSchemeColor(target.primaryFixedDim, spec),
        onPrimaryFixed = animatedSchemeColor(target.onPrimaryFixed, spec),
        onPrimaryFixedVariant = animatedSchemeColor(target.onPrimaryFixedVariant, spec),
        secondaryFixed = animatedSchemeColor(target.secondaryFixed, spec),
        secondaryFixedDim = animatedSchemeColor(target.secondaryFixedDim, spec),
        onSecondaryFixed = animatedSchemeColor(target.onSecondaryFixed, spec),
        onSecondaryFixedVariant = animatedSchemeColor(target.onSecondaryFixedVariant, spec),
        tertiaryFixed = animatedSchemeColor(target.tertiaryFixed, spec),
        tertiaryFixedDim = animatedSchemeColor(target.tertiaryFixedDim, spec),
        onTertiaryFixed = animatedSchemeColor(target.onTertiaryFixed, spec),
        onTertiaryFixedVariant = animatedSchemeColor(target.onTertiaryFixedVariant, spec),
    )
}

internal class ContainerShape(
    private val rect: Rect,
    private val topLeft: Float,
    private val topRight: Float,
    private val bottomRight: Float,
    private val bottomLeft: Float,
) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        Outline.Rounded(
            RoundRect(
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                topLeftCornerRadius = CornerRadius(topLeft),
                topRightCornerRadius = CornerRadius(topRight),
                bottomRightCornerRadius = CornerRadius(bottomRight),
                bottomLeftCornerRadius = CornerRadius(bottomLeft),
            ),
        )
}

private fun lerpRect(
    start: Rect,
    end: Rect,
    progress: Float,
): Rect =
    Rect(
        left = lerp(start.left, end.left, progress),
        top = lerp(start.top, end.top, progress),
        right = lerp(start.right, end.right, progress),
        bottom = lerp(start.bottom, end.bottom, progress),
    )

private fun lerpStyle(
    start: TextStyle,
    end: TextStyle,
    progress: Float,
): TextStyle =
    start.copy(
        fontSize = lerp(start.fontSize.value, end.fontSize.value, progress).sp,
        lineHeight = lerp(start.lineHeight.value, end.lineHeight.value, progress).sp,
        letterSpacing = lerp(start.letterSpacing.value, end.letterSpacing.value, progress).sp,
        fontWeight =
            FontWeight(
                lerp(
                    (start.fontWeight ?: FontWeight.Normal).weight.toFloat(),
                    (end.fontWeight ?: FontWeight.Normal).weight.toFloat(),
                    progress,
                ).roundToInt(),
            ),
    )

private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
    if (edge1 <= edge0) return if (value >= edge1) 1f else 0f
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal data class MiniMorphSurface(
    val shape: Shape?,
    val color: Color,
)

private fun coverProgress(rect: Rect, start: Rect, full: Rect): Float {
    var progress = 0f
    if (start.left > rect.left) {
        progress =
            maxOf(
                progress,
                (start.left - rect.left) / (start.left - full.left).coerceAtLeast(0.001f),
            )
    }
    if (start.right < rect.right) {
        progress =
            maxOf(
                progress,
                (rect.right - start.right) / (full.right - start.right).coerceAtLeast(0.001f),
            )
    }
    if (start.top > rect.top) {
        progress =
            maxOf(
                progress,
                (start.top - rect.top) / (start.top - full.top).coerceAtLeast(0.001f),
            )
    }
    if (start.bottom < rect.bottom) {
        progress =
            maxOf(
                progress,
                (rect.bottom - start.bottom) / (full.bottom - start.bottom).coerceAtLeast(0.001f),
            )
    }
    return progress.coerceIn(0f, 1f)
}

internal fun Modifier.previewTransform(
    preview: State<Float>,
    clamped: Float,
    cornerDp: Dp,
    offsetX: Float,
    offsetY: Float,
): Modifier =
    graphicsLayer {
        val p = (preview.value * clamped).coerceIn(0f, 1f)
        val scale = 1f - BackPreviewShrink * p
        scaleX = scale
        scaleY = scale
        translationX = offsetX
        translationY = offsetY
        if (p > 0.001f) {
            shape = RoundedCornerShape((cornerDp.value / scale.coerceAtLeast(0.01f)).dp)
            clip = true
        } else {
            clip = false
        }
        transformOrigin = TransformOrigin.Center
    }

@Composable
internal fun PlayerBackdrop(
    clamped: Float,
    preview: State<Float>,
    hazeState: HazeState?,
    fromMini: Boolean,
    sharesMiniSurface: Boolean,
) {
    val previewExposure = preview.value.coerceIn(0f, 1f)
    val morphExposure = if (sharesMiniSurface) 0f else sin(PI * clamped).toFloat().coerceIn(0f, 1f)
    val exposure = maxOf(previewExposure, morphExposure)
    val miniTransition = fromMini && morphExposure > 0.001f
    val radius = Effects.blur.radius(BlurTarget.Player).dp
    val blurSupported = radius > 0.dp && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurEnabled = blurSupported && exposure > 0.001f
    val scrimAlpha = (if (blurSupported) CardScrim else 0.32f) * exposure
    val blurModifier =
        if (hazeState != null && blurEnabled) {
            val style =
                HazeBlurStyle {
                    blurRadius(if (miniTransition) radius else radius * exposure)
                    if (miniTransition) alpha(exposure)
                    backgroundColor(Color.Transparent)
                }
            Modifier.hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = style,
                performanceMode = if (miniTransition) HazePerformanceMode.Performance else HazePerformanceMode.Default,
            )
        } else {
            Modifier
        }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(blurModifier)
                .background(Color.Black.copy(alpha = scrimAlpha)),
    )
}

@Composable
internal fun PlayerMorphOverlay(
    progress: Float,
    closing: Boolean,
    preview: State<Float>,
    previewOffsetX: Float = 0f,
    previewOffsetY: Float = 0f,
    backdropHazeState: HazeState? = null,
    cardBounds: Rect?,
    cardArtBounds: Rect?,
    cardInfoBounds: Rect?,
    cardSeekBounds: Rect?,
    cardControlsBounds: Rect?,
    fromMini: Boolean = false,
    miniSurface: MiniMorphSurface? = null,
    collapseFromHeader: Boolean = false,
    onHeaderDrag: ((Float) -> Unit)? = null,
    onHeaderDragEnd: (Boolean) -> Unit = {},
    previewOrigin: PreviewOrigin? = null,
    rootSize: IntSize,
    themeSettings: ThemeSettings = ThemeSettings(),
    playerSettings: PlayerSettings = PlayerSettings(),
    player: PlayerController,
    store: PlaylistStore,
    favoriteIds: Set<Long>,
    onToggleFavorite: (Long) -> Unit,
    playlistName: String,
    canAddToPlaylist: Boolean,
    onAddTracks: () -> Unit,
    onQueueOrderChange: (List<Long>) -> Unit,
    onPlaylistsChanged: () -> Unit = {},
    onExportTrack: (Track) -> Unit = {},
    onDeleteTrack: (Track) -> Unit = {},
    onOpenPlayerSettings: () -> Unit,
    onClose: () -> Unit,
    previewPlayer: PreviewPlayer? = null,
    previewDownloadState: DownloadState? = null,
    previewDownloaded: Boolean = false,
    onPreviewDownload: () -> Unit = {},
    sharedDownloadState: DownloadState? = null,
    sharedDownloaded: Boolean = false,
    onSharedDownload: (Track) -> Unit = {},
    onCancelSharedDownload: (Track) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val previewMode = previewPlayer != null
    val previewRemote = previewPlayer?.track
    val palette = rememberPlayerTintScheme(
        track = player.currentTrack.takeUnless { previewMode },
        settings = playerSettings,
        themeBrightness = themeSettings.accentBrightness,
    )
    val playerScheme = palette ?: rememberPlayerThemeScheme(playerSettings)
    val dark = playerScheme.surface.luminance() < 0.5f
    val tintedScheme = rememberAnimatedPlayerScheme(playerScheme)
    val clamped = progress.coerceIn(0f, 1f)
    val effectProgress = FastOutSlowInEasing.transform(clamped)
    val closingToHome = closing && cardInfoBounds != null
    val contentScheme =
        if (closingToHome) {
            tintedScheme.copy(
                primary = lerpColor(scheme.primary, tintedScheme.primary, effectProgress),
                onPrimary = lerpColor(scheme.onPrimary, tintedScheme.onPrimary, effectProgress),
                onSurface = lerpColor(scheme.onSurface, tintedScheme.onSurface, effectProgress),
                onSurfaceVariant = lerpColor(scheme.onSurfaceVariant, tintedScheme.onSurfaceVariant, effectProgress),
                surfaceContainerHighest = lerpColor(
                    scheme.surfaceContainerHighest,
                    tintedScheme.surfaceContainerHighest,
                    effectProgress,
                ),
            )
        } else {
            tintedScheme
        }
    var lyricsMode by remember { mutableStateOf(false) }
    var queueMode by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf<PlayerModeMenu?>(null) }
    var modeMenuOpen by remember { mutableStateOf(false) }
    var contextMenuOpen by remember { mutableStateOf(false) }
    var contextMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<Track?>(null) }
    val panelProgress by
        animateFloatAsState(
            targetValue = if (lyricsMode || queueMode) 1f else 0f,
            animationSpec = motionTween(LyricsMorphDurationMs, easing = ModeSwoopEasing),
            label = "player-panel",
        )
    val lyricsContent by
        animateFloatAsState(
            targetValue = if (lyricsMode) 1f else 0f,
            animationSpec = motionTween(220),
            label = "lyrics-content",
        )
    val queueContent by
        animateFloatAsState(
            targetValue = if (queueMode) 1f else 0f,
            animationSpec = motionTween(220),
            label = "queue-content",
        )
    val fullRect = Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    val startRect =
        cardBounds
            ?: Rect(
                left = fullRect.width * 0.05f,
                top = fullRect.height * 0.12f,
                right = fullRect.width * 0.95f,
                bottom = fullRect.height * 0.4f,
            )
    val miniMorph = fromMini && cardBounds != null
    val sharesMiniSurface = miniMorph && miniSurface != null
    if (sharesMiniSurface && clamped == 0f) return
    val containerRect = lerpRect(startRect, fullRect, progress)
    val displayCorner = remember(context) { displayCornerRadius(context) }
    val displayCornerPx = with(density) { displayCorner.toPx() }
    val displayCornerDp = with(density) { displayCornerPx.toDp() }
    val seamCorner = with(density) { 4.dp.toPx() }
    val circularStart = fromMini && cardBounds != null
    val miniCorner = minOf(startRect.width, startRect.height) / 2f
    val previewTopCorner =
        with(density) { (previewOrigin?.cardTopCorner ?: 28.dp).toPx() }
    val previewBottomCorner =
        with(density) { (previewOrigin?.cardBottomCorner ?: 28.dp).toPx() }
    val startTopCorner =
        when {
            circularStart -> miniCorner
            previewMode -> previewTopCorner
            else -> seamCorner
        }
    val startBottomCorner =
        when {
            circularStart -> miniCorner
            previewMode -> previewBottomCorner
            else -> seamCorner
        }
    val previewP = preview.value.coerceIn(0f, 1f)
    val previewScale = 1f - BackPreviewShrink * previewP
    val previewCornerPx = displayCornerPx / previewScale
    val miniCorners = if (sharesMiniSurface) {
        val layoutDirection = LocalLayoutDirection.current
        (miniSurface.shape?.createOutline(startRect.size, layoutDirection, density) as? Outline.Rounded)?.roundRect
    } else {
        null
    }
    fun cornerRadius(start: Float): Float =
        if (previewP > 0f && clamped > 0.999f) previewCornerPx
        else lerp(start, displayCornerPx, progress).coerceAtLeast(0f)
    val containerShape = ContainerShape(
        containerRect,
        cornerRadius(miniCorners?.topLeftCornerRadius?.x ?: startTopCorner),
        cornerRadius(miniCorners?.topRightCornerRadius?.x ?: startTopCorner),
        cornerRadius(miniCorners?.bottomRightCornerRadius?.x ?: startBottomCorner),
        cornerRadius(miniCorners?.bottomLeftCornerRadius?.x ?: startBottomCorner),
    )
    val backgroundStart = miniSurface?.color ?: scheme.surfaceContainerHigh
    val background = lerpColor(
        backgroundStart,
        tintedScheme.surfaceDim,
        if (sharesMiniSurface) clamped else effectProgress,
    )

    val statusTop =
        with(density) {
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
        }
    val navigationBottom =
        with(density) {
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
        }
    val sidePadding = with(density) { ContentPadding.toPx() }
    val headerBottom = statusTop + with(density) { HeaderHeight.toPx() }
    val sheetTopCorner = with(density) { SheetTopCorner.toPx() }
    val sheetShape =
        RoundedCornerShape(
            topStart = with(density) { sheetTopCorner.toDp() },
            topEnd = with(density) { sheetTopCorner.toDp() },
        )
    val bottomBarHeight = with(density) { BottomBarHeight.toPx() }
    val bottomBarMargin = with(density) { BottomBarMargin.toPx() }
    val bottomRowTop = rootSize.height - navigationBottom - bottomBarMargin - bottomBarHeight
    val bottomBarMinGap = with(density) { BottomBarMinGap.toPx() }
    val startArtCornerPx =
        with(density) {
            when {
                fromMini && cardArtBounds != null -> minOf(cardArtBounds.width, cardArtBounds.height) / 2f
                previewMode && previewOrigin != null -> previewOrigin.artCorner.toPx()
                else -> ArtCornerStart.toPx()
            }
        }
    val artCornerEnd = with(density) { ArtCornerEnd.toPx() }

    val infoHeight =
        with(density) {
            typography.titleLarge.lineHeight.toPx() + typography.bodyLarge.lineHeight.toPx()
        }
    val timesHeight = with(density) { typography.bodySmall.lineHeight.toPx() }
    val seekHeight =
        with(density) { 20.dp.toPx() } + with(density) { 4.dp.toPx() } + timesHeight
    val controlsHeight = with(density) { ControlsHeight.toPx() }
    val infoGap = with(density) { InfoGap.toPx() }
    val seekGap = with(density) { SeekGap.toPx() }
    val controlsGap = with(density) { ControlsGap.toPx() }
    val intrinsicBelowArt =
        infoGap + infoHeight + seekGap + seekHeight + controlsGap + controlsHeight
    val artLimitHeight =
        (bottomRowTop - (headerBottom + sidePadding) - bottomBarMinGap - intrinsicBelowArt)
            .coerceAtLeast(0f)
    val artSize =
        (rootSize.width - sidePadding * 2f)
            .coerceAtMost(artLimitHeight)
            .coerceAtLeast(0f)
    val targetTop = headerBottom + sidePadding
    val targetArt = Rect(sidePadding, targetTop, sidePadding + artSize, targetTop + artSize)
    val heartReserve = with(density) { (HeartSize + HeartGap).toPx() }
    val targetInfo =
        Rect(
            sidePadding,
            targetArt.bottom + infoGap,
            rootSize.width - sidePadding - heartReserve,
            targetArt.bottom + infoGap + infoHeight,
        )
    val smallArtSize = with(density) { SmallArtSize.toPx() }
    val targetSmallArt =
        Rect(
            targetInfo.left,
            targetInfo.top + (targetInfo.height - smallArtSize) / 2f,
            targetInfo.left + smallArtSize,
            targetInfo.top + (targetInfo.height + smallArtSize) / 2f,
        )
    val targetSeek =
        Rect(
            sidePadding,
            targetInfo.bottom + seekGap,
            rootSize.width - sidePadding,
            targetInfo.bottom + seekGap + seekHeight,
        )
    val targetControlsGap =
        ((bottomRowTop - targetSeek.bottom - controlsHeight) / 2f).coerceAtLeast(controlsGap)
    val targetControls =
        Rect(
            0f,
            targetSeek.bottom + targetControlsGap,
            rootSize.width.toFloat(),
            targetSeek.bottom + targetControlsGap + controlsHeight,
        )

    val artRect = lerpRect(cardArtBounds ?: targetArt, targetArt, progress)
    val infoClearAt =
        if (miniMorph && cardArtBounds != null && cardArtBounds.bottom > targetInfo.top) {
            ((cardArtBounds.bottom - targetInfo.top) /
                    (cardArtBounds.bottom - targetArt.bottom).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        } else {
            0f
        }
    val seekClearAt =
        if (miniMorph && cardArtBounds != null && cardArtBounds.bottom > targetSeek.top) {
            ((cardArtBounds.bottom - targetSeek.top) /
                    (cardArtBounds.bottom - targetArt.bottom).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        } else {
            0f
        }
    val controlsClearAt =
        if (miniMorph && cardArtBounds != null && cardArtBounds.bottom > targetControls.top) {
            ((cardArtBounds.bottom - targetControls.top) /
                    (cardArtBounds.bottom - targetArt.bottom).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        } else {
            0f
        }
    val morphedArt = lerpRect(artRect, targetSmallArt, panelProgress)
    val infoRect = lerpRect(cardInfoBounds ?: targetInfo, targetInfo, progress)
    val seekRect = lerpRect(cardSeekBounds ?: targetSeek, targetSeek, progress)
    val controlsRect = lerpRect(cardControlsBounds ?: targetControls, targetControls, progress)
    val hasCardMorph = cardInfoBounds != null

    val titleStyle = lerpStyle(typography.titleMedium, typography.titleLarge, clamped)
    val artistStyle = lerpStyle(typography.bodyMedium, typography.bodyLarge, clamped)
    val artRadius = lerp(startArtCornerPx, artCornerEnd, clamped)
    val artCornerDp =
        with(density) {
            lerp(artRadius, SmallArtCorner.toPx(), panelProgress).toDp()
        }
    val startIconPx =
        with(density) { (if (miniMorph) 12.dp else 32.dp).toPx() }
    val iconSize =
        with(density) {
            lerp(
                lerp(startIconPx, 96.dp.toPx(), clamped),
                SmallArtIconSize.toPx(),
                panelProgress,
            ).toDp()
        }
    val timesAlpha =
        if (miniMorph) {
            smoothstep(seekClearAt, (seekClearAt + 0.14f).coerceAtMost(1f), clamped)
        } else {
            ((clamped - 0.35f) / 0.65f).coerceIn(0f, 1f)
        }
    val sheetAlpha = ((clamped - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val backdropAlpha =
        if (miniMorph && !sharesMiniSurface) {
            smoothstep(0f, 0.18f, clamped)
        } else {
            1f
        }

    val targetInfoVisible =
        Rect(
            sidePadding,
            targetInfo.top,
            rootSize.width - sidePadding - heartReserve,
            targetInfo.bottom,
        )
    val targetInfoCover = coverProgress(targetInfoVisible, startRect, fullRect)
    val infoRevealStart = maxOf(targetInfoCover, infoClearAt)
    val targetInfoAlpha =
        when {
            hasCardMorph -> 0f
            miniMorph ->
                smoothstep(
                    infoRevealStart,
                    (infoRevealStart + 0.12f).coerceAtMost(1f),
                    clamped,
                )
            else ->
                smoothstep(
                    infoRevealStart,
                    (infoRevealStart + 0.08f).coerceAtMost(1f),
                    clamped,
                )
        }
    val seekCover =
        coverProgress(
            Rect(sidePadding, targetSeek.top, rootSize.width - sidePadding, targetSeek.bottom),
            startRect,
            fullRect,
        )
    val seekRevealStart = maxOf(seekCover, seekClearAt)
    val seekAlpha =
        when {
            cardSeekBounds != null -> 1f
            miniMorph ->
                smoothstep(
                    seekRevealStart,
                    (seekRevealStart + 0.14f).coerceAtMost(1f),
                    clamped,
                )
            else ->
                smoothstep(
                    seekCover,
                    (seekCover + 0.12f).coerceAtMost(1f),
                    clamped,
                )
        }
    val controlsVisible =
        if (previewMode) {
            val half = with(density) { 48.dp.toPx() }
            Rect(
                rootSize.width / 2f - half,
                targetControls.top,
                rootSize.width / 2f + half,
                targetControls.bottom,
            )
        } else {
            val pad = with(density) { TransportPadding.toPx() }
            Rect(pad, targetControls.top, rootSize.width - pad, targetControls.bottom)
        }
    val controlsCover = coverProgress(controlsVisible, startRect, fullRect)
    val controlsRevealStart = maxOf(controlsCover, controlsClearAt)
    val controlsAlpha =
        when {
            hasCardMorph -> ((clamped - 0.60f) / 0.30f).coerceIn(0f, 1f)
            miniMorph ->
                smoothstep(
                    controlsRevealStart,
                    (controlsRevealStart + 0.18f).coerceAtMost(1f),
                    clamped,
                )
            else ->
                smoothstep(
                    controlsCover,
                    (controlsCover + 0.12f).coerceAtMost(1f),
                    clamped,
                )
        }
    val legacyAlpha =
        if (!previewMode && hasCardMorph) {
            (1f - ((clamped - 0.45f) / 0.15f)).coerceIn(0f, 1f)
        } else {
            0f
        }
    val heartAlpha =
        if (miniMorph) {
            smoothstep(infoRevealStart, (infoRevealStart + 0.12f).coerceAtMost(1f), clamped)
        } else {
            smoothstep(0.9f, 1f, clamped)
        }
    val headerCover =
        coverProgress(
            Rect(with(density) { 4.dp.toPx() }, statusTop, rootSize.width - with(density) { 4.dp.toPx() }, headerBottom),
            startRect,
            fullRect,
        )
    val headerAlpha =
        if (collapseFromHeader) {
            smoothstep(0.68f, 0.98f, clamped)
        } else if (miniMorph) {
            smoothstep(0.82f, 0.98f, clamped)
        } else {
            smoothstep(
                headerCover,
                (headerCover + 0.08f).coerceAtMost(1f),
                clamped,
            )
        }
    val bottomCover =
        coverProgress(
            Rect(
                sidePadding,
                bottomRowTop,
                rootSize.width - sidePadding,
                bottomRowTop + bottomBarHeight,
            ),
            startRect,
            fullRect,
        )
    val bottomAlpha =
        if (miniMorph) {
            smoothstep(maxOf(0.5f, bottomCover), maxOf(0.8f, bottomCover + 0.1f).coerceAtMost(1f), clamped)
        } else {
            smoothstep(
                bottomCover,
                (bottomCover + 0.1f).coerceAtMost(1f),
                clamped,
            )
        }
    val track: Track? =
        if (previewMode) {
            previewRemote?.let { remote ->
                Track(
                    id = -(remote.key.hashCode().toLong() + 1L),
                    title = remote.title,
                    artist = remote.artist,
                    durationMs =
                        if (remote.durationMs > 0L) {
                            remote.durationMs
                        } else {
                            previewPlayer?.durationMs ?: 0L
                        },
                    path = remote.pageUrl,
                )
            }
        } else {
            player.currentTrack
        }
    val effectivePlaying = if (previewMode) previewPlayer?.isPlaying == true else player.isPlaying
    val positionMs = if (previewMode) previewPlayer?.positionMs ?: 0L else player.positionMs
    val lyricsPosition = rememberUpdatedState(positionMs)
    val durationMs = if (previewMode) previewPlayer?.durationMs ?: 0L else player.durationMs
    val seekProgress = if (durationMs > 0L) positionMs.toFloat() / durationMs else 0f
    LaunchedEffect(clamped < 0.999f) {
        if (clamped < 0.999f) {
            lyricsMode = false
            queueMode = false
            modeMenuOpen = false
            contextMenuOpen = false
        }
    }
    LaunchedEffect(previewMode) {
        if (previewMode) {
            lyricsMode = false
            queueMode = false
            modeMenuOpen = false
            contextMenuOpen = false
        }
    }
    LaunchedEffect(lyricsMode, queueMode) {
        if (lyricsMode || queueMode) modeMenuOpen = false
    }
    val lyricsRepository = remember(context) { LyricsRepository(context) }
    var lyricsState by remember(track?.id) { mutableStateOf<LyricsUiState>(LyricsUiState.Idle) }
    LaunchedEffect(track?.id, lyricsMode) {
        val currentTrack = track
        if (!lyricsMode) return@LaunchedEffect
        if (currentTrack == null) {
            lyricsState = LyricsUiState.NoTrack
            return@LaunchedEffect
        }
        if (lyricsState is LyricsUiState.Ready) return@LaunchedEffect
        lyricsState = LyricsUiState.Loading
        val result =
            try {
                lyricsRepository.load(currentTrack)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
        lyricsState = if (result == null) LyricsUiState.Missing else LyricsUiState.Ready(result)
    }
    val closeLabel = stringResource(R.string.action_close)
    val moreLabel = stringResource(R.string.more)
    val isFavorite = track != null && track.id in favoriteIds
    val favoriteLabel =
        stringResource(if (isFavorite) R.string.action_unfavorite else R.string.action_favorite)
    val favoriteScale = remember(track?.id) { Animatable(1f) }
    var previousFavorite by remember(track?.id) { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite) {
        if (isFavorite != previousFavorite) {
            previousFavorite = isFavorite
            favoriteScale.snapTo(0.72f)
            favoriteScale.animateTo(
                targetValue = 1.14f,
                animationSpec = motionTween(140, easing = FastOutSlowInEasing),
            )
            favoriteScale.animateTo(
                targetValue = 1f,
                animationSpec =
                    motionSpring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = 600f,
                    ),
            )
        }
    }
    val trackPosition =
        if (previewMode) {
            null
        } else if (player.queueSize > 0 && player.currentIndex in 0 until player.queueSize) {
            stringResource(R.string.track_position, player.currentIndex + 1, player.queueSize)
        } else {
            null
        }

    val scope = rememberCoroutineScope()
    val switchHaptics = rememberClickHaptics()
    val splitSnapSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val flingThresholdPx = with(density) { SplitFlingVelocity.toPx() }
    val queue = if (previewMode) emptyList() else player.tracks
    val queueSize = if (previewMode) 0 else player.queueSize
    val currentQueueIndex = if (previewMode) -1 else player.currentIndex
    val prevTrack = if (queueSize > 1) player.peekPreviousTrack() else null
    val nextTrack = if (queueSize > 1) player.peekNextTrack() else null
    var splitProgress by remember { mutableFloatStateOf(0f) }
    var splitSwitching by remember { mutableStateOf(false) }
    val splitToken = remember { intArrayOf(0) }
    val animateSplit: (Float, Int) -> Unit = { target, direction ->
        val token = ++splitToken[0]
        if (direction != 0) splitSwitching = true
        scope.launch {
            animate(
                initialValue = splitProgress,
                targetValue = target,
                animationSpec = splitSnapSpec,
            ) { value, _ ->
                if (splitToken[0] == token) splitProgress = value
            }
            if (splitToken[0] == token) {
                if (direction > 0) {
                    switchHaptics()
                    player.next()
                } else if (direction < 0) {
                    switchHaptics()
                    player.previous()
                }
                splitProgress = 0f
                splitSwitching = false
            }
        }
    }
    val goNext: () -> Unit = {
        if (!previewMode) {
            if (queueSize > 1 && nextTrack != null) animateSplit(1f, 1) else player.next()
        }
    }
    val goPrevious: () -> Unit = {
        if (!previewMode) {
            if (queueSize > 1 && prevTrack != null) animateSplit(-1f, -1) else player.previous()
        }
    }

    val displayTitle =
        track?.title ?: stringResource(R.string.track_nothing_playing)
    val displayArtist =
        track?.artist?.ifBlank { stringResource(R.string.artist_unknown) }
            ?: stringResource(R.string.track_pick_hint)
    val speedMenuHaze = remember { HazeState() }

    PlayerPaletteTheme(scheme = contentScheme, tinted = palette != null) {
        Box(Modifier.fillMaxSize()) {
            PlayerBackdrop(
                clamped = clamped,
                preview = preview,
                hazeState = backdropHazeState,
                fromMini = miniMorph,
                sharesMiniSurface = sharesMiniSurface,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .interfaceSource(speedMenuHaze)
                        .previewTransform(preview, clamped, displayCornerDp, previewOffsetX, previewOffsetY),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .alpha(if (closingToHome) smoothstep(0f, 0.015f, clamped) else 1f)
                        .clip(containerShape),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .alpha(backdropAlpha)
                            .background(background),
                    )
                    Box(
                        modifier =
                            Modifier
                                .offset { IntOffset(0, headerBottom.roundToInt()) }
                                .fillMaxWidth()
                                .height(with(density) { (rootSize.height - headerBottom).toDp() })
                                .alpha(if (sharesMiniSurface) 1f else sheetAlpha * backdropAlpha)
                                .clip(sheetShape)
                                .background(
                                    if (sharesMiniSurface) lerpColor(backgroundStart, tintedScheme.surfaceContainer, clamped)
                                    else tintedScheme.surfaceContainer,
                                ),
                    )

                    if (cardInfoBounds != null) {
                        Column(
                            modifier =
                                Modifier
                                    .offset {
                                        IntOffset(infoRect.left.roundToInt(), infoRect.top.roundToInt())
                                    }
                                    .width(with(density) { infoRect.width.toDp() })
                                    .padding(start = (SmallArtSize + SmallArtGap) * panelProgress),
                        ) {
                            Text(
                                text = displayTitle,
                                style = titleStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = displayArtist,
                                style = artistStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (targetInfoAlpha > 0.001f) {
                        Column(
                            modifier =
                                Modifier
                                    .offset {
                                        IntOffset(targetInfo.left.roundToInt(), targetInfo.top.roundToInt())
                                    }
                                    .width(with(density) { targetInfo.width.toDp() })
                                    .padding(start = (SmallArtSize + SmallArtGap) * panelProgress)
                                    .alpha(targetInfoAlpha),
                        ) {
                            Text(
                                text = displayTitle,
                                style = if (sharesMiniSurface) typography.titleLarge else titleStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = displayArtist,
                                style = if (sharesMiniSurface) typography.bodyLarge else artistStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (lyricsContent > 0.001f) {
                        val lyricsTop = headerBottom + with(density) { LyricsEdgeGap.toPx() }
                        val lyricsBottom = targetInfo.top - with(density) { LyricsEdgeGap.toPx() }
                        val lyricsHeight = (lyricsBottom - lyricsTop).coerceAtLeast(0f)
                        val lyricsVisibility =
                            lyricsContent * ((panelProgress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        Box(
                            modifier =
                                Modifier
                                    .offset { IntOffset(sidePadding.roundToInt(), lyricsTop.roundToInt()) }
                                    .width(with(density) { (rootSize.width - sidePadding * 2f).toDp() })
                                    .height(with(density) { lyricsHeight.toDp() })
                                    .alpha(lyricsVisibility),
                        ) {
                            LyricsView(
                                state = lyricsState,
                                positionState = lyricsPosition,
                                playing = effectivePlaying,
                                speed = previewPlayer?.speed ?: player.speed,
                                appearance = playerSettings.lyrics,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    val artWidthDp = with(density) { morphedArt.width.toDp() }
                    val artHeightDp = with(density) { morphedArt.height.toDp() }
                    val artworkShape = RoundedCornerShape(artCornerDp)
                    if (
                        clamped >= 0.999f &&
                            queueSize > 1 &&
                            currentQueueIndex in queue.indices &&
                            panelProgress <= 0.001f
                    ) {
                        val gapBasePx = with(density) { SplitCardGap.toPx() }
                        val progressValue = splitProgress.coerceIn(-1f, 1f)
                        val cardProgress = abs(progressValue)
                        val gapPx = gapBasePx * sin(PI * cardProgress).toFloat().coerceAtLeast(0f)
                        val availablePx = (artRect.width - gapPx).coerceAtLeast(0f)
                        val currentWidthPx = availablePx * (1f - cardProgress)
                        val incomingWidthPx = availablePx * cardProgress
                        Box(
                            modifier =
                                Modifier
                                    .offset {
                                        IntOffset(morphedArt.left.roundToInt(), morphedArt.top.roundToInt())
                                    }
                                    .size(artWidthDp, artHeightDp)
                                    .pointerInput(
                                        clamped > 0.99f,
                                        queueSize,
                                        player.currentIndex,
                                        nextTrack?.id,
                                        prevTrack?.id,
                                        splitSwitching,
                                    ) {
                                        if (clamped < 0.99f || queueSize <= 1 || splitSwitching) {
                                            return@pointerInput
                                        }
                                        val tracker = VelocityTracker()
                                        var dragAccum = 0f
                                        detectHorizontalDragGestures(
                                            onDragStart = { offset ->
                                                splitToken[0]++
                                                dragAccum = -splitProgress * size.width.coerceAtLeast(1)
                                                tracker.resetTracking()
                                                tracker.addPosition(SystemClock.uptimeMillis(), offset)
                                            },
                                            onHorizontalDrag = { change, dragAmount ->
                                                change.consume()
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                val width = size.width.coerceAtLeast(1)
                                                dragAccum += dragAmount
                                                splitProgress =
                                                    (-dragAccum / width).coerceIn(
                                                        if (prevTrack != null) -1f else 0f,
                                                        if (nextTrack != null) 1f else 0f,
                                                    )
                                            },
                                            onDragEnd = {
                                                val progress = splitProgress
                                                val velocityX = tracker.calculateVelocity().x
                                                val moveNext =
                                                    nextTrack != null &&
                                                        (progress >= SplitSwitchThreshold ||
                                                            velocityX <= -flingThresholdPx)
                                                val movePrev =
                                                    prevTrack != null &&
                                                        (progress <= -SplitSwitchThreshold ||
                                                            velocityX >= flingThresholdPx)
                                                when {
                                                    moveNext -> animateSplit(1f, 1)
                                                    movePrev -> animateSplit(-1f, -1)
                                                    else -> animateSplit(0f, 0)
                                                }
                                            },
                                            onDragCancel = { animateSplit(0f, 0) },
                                        )
                                    },
                        ) {
                            if (cardProgress > 0.0001f) {
                                if (progressValue > 0f) {
                                    SplitArtworkCard(
                                        track = track,
                                        xPx = 0f,
                                        widthPx = currentWidthPx,
                                        heightDp = artHeightDp,
                                        iconSize = iconSize,
                                        shape = artworkShape,
                                        density = density,
                                    )
                                    SplitArtworkCard(
                                        track = nextTrack,
                                        xPx = currentWidthPx + gapPx,
                                        widthPx = incomingWidthPx,
                                        heightDp = artHeightDp,
                                        iconSize = iconSize,
                                        shape = artworkShape,
                                        density = density,
                                    )
                                } else {
                                    SplitArtworkCard(
                                        track = prevTrack,
                                        xPx = 0f,
                                        widthPx = incomingWidthPx,
                                        heightDp = artHeightDp,
                                        iconSize = iconSize,
                                        shape = artworkShape,
                                        density = density,
                                    )
                                    SplitArtworkCard(
                                        track = track,
                                        xPx = incomingWidthPx + gapPx,
                                        widthPx = currentWidthPx,
                                        heightDp = artHeightDp,
                                        iconSize = iconSize,
                                        shape = artworkShape,
                                        density = density,
                                    )
                                }
                            } else {
                                SplitArtworkCard(
                                    track = track,
                                    xPx = 0f,
                                    widthPx = morphedArt.width,
                                    heightDp = artHeightDp,
                                    iconSize = iconSize,
                                    shape = artworkShape,
                                    density = density,
                                )
                            }
                        }
                    } else {
                        val scaleArtwork = miniMorph && artSize > 0f && clamped < 0.999f && panelProgress <= 0.001f
                        val artworkModifier = if (scaleArtwork) {
                            Modifier.size(with(density) { artSize.toDp() }).graphicsLayer {
                                val artworkScale = (morphedArt.width / artSize).coerceAtLeast(0.001f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = morphedArt.left
                                translationY = morphedArt.top
                                scaleX = artworkScale
                                scaleY = artworkScale
                                shape = RoundedCornerShape(artCornerDp / artworkScale)
                                clip = true
                            }
                        } else {
                            Modifier
                                .offset { IntOffset(morphedArt.left.roundToInt(), morphedArt.top.roundToInt()) }
                                .size(artWidthDp, artHeightDp)
                                .clip(artworkShape)
                        }
                        val artworkIconSize = if (scaleArtwork) 96.dp else iconSize
                        Box(modifier = artworkModifier) {
                            if (previewMode) {
                                RemoteArtwork(
                                    url = previewRemote?.coverUrl,
                                    modifier = Modifier.fillMaxSize(),
                                    iconSize = artworkIconSize,
                                )
                            } else {
                                TrackArtwork(
                                    track = track,
                                    iconSize = artworkIconSize,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    PlayerSeekBar(
                        progress = seekProgress,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        playing = effectivePlaying,
                        appearance = playerSettings.progress,
                        timesAlpha = timesAlpha,
                        timeGap = with(density) { (4f * clamped).toDp() },
                        onSeek =
                            if (clamped > 0.6f && track != null) {
                                if (previewMode) {
                                    previewPlayer?.let { preview ->
                                        { fraction: Float -> preview.seekToFraction(fraction) }
                                    }
                                } else {
                                    player::seekToFraction
                                }
                            } else {
                                null
                            },
                        level =
                            if (previewMode) {
                                { 0.18f }
                            } else {
                                { player.audioLevels.maxOrNull() ?: 0f }
                            },
                        modifier =
                            Modifier
                                .offset {
                                    IntOffset(seekRect.left.roundToInt(), seekRect.top.roundToInt())
                                }
                                .width(with(density) { seekRect.width.toDp() })
                                .alpha(seekAlpha),
                    )

                    Box(
                        modifier =
                            Modifier
                                .offset {
                                    IntOffset(
                                        controlsRect.left.roundToInt(),
                                        controlsRect.top.roundToInt(),
                                    )
                                }
                                .width(with(density) { controlsRect.width.toDp() })
                                .height(with(density) { controlsRect.height.toDp() }),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (previewMode) {
                            if (controlsAlpha > 0.001f) {
                                PreviewTransport(
                                    playing = effectivePlaying,
                                    enabled = track != null,
                                    onTogglePlay = { previewPlayer?.toggle() },
                                    modifier = Modifier.fillMaxWidth().alpha(controlsAlpha),
                                )
                            }
                        } else {
                            if (legacyAlpha > 0.001f) {
                                TrackActions(
                                    playing = player.isPlaying,
                                    enabled = track != null,
                                    onTogglePlay = player::toggle,
                                    onPrevious = player::previous,
                                    onNext = player::next,
                                    modifier = Modifier.fillMaxWidth().alpha(legacyAlpha),
                                )
                            }
                            if (controlsAlpha > 0.001f) {
                                PlayerTransport(
                                    playing = player.isPlaying,
                                    enabled = track != null,
                                    shuffleEnabled = player.shuffleEnabled,
                                    repeatMode = player.repeatMode,
                                    onTogglePlay = player::toggle,
                                    onPrevious = goPrevious,
                                    onNext = goNext,
                                    onShuffleClick = player::toggleShuffle,
                                    onShuffleLongClick = {
                                        modeMenu = PlayerModeMenu.Shuffle
                                        modeMenuOpen = true
                                    },
                                    onRepeatClick = player::cycleRepeat,
                                    onRepeatLongClick = {
                                        modeMenu = PlayerModeMenu.Repeat
                                        modeMenuOpen = true
                                    },
                                    modifier = Modifier.fillMaxWidth().alpha(controlsAlpha),
                                )
                            }
                        }
                    }
                    val heartTouch = with(density) { 48.dp.toPx() }
                    val heartSize = with(density) { HeartSize.toPx() }
                    val heartBoxX =
                        rootSize.width - sidePadding - heartSize - (heartTouch - heartSize) / 2f
                    val heartBoxY =
                        targetInfo.top + (targetInfo.height - heartTouch) / 2f
                    Box(
                        modifier =
                            Modifier
                                .offset {
                                    IntOffset(heartBoxX.roundToInt(), heartBoxY.roundToInt())
                                }
                                .size(48.dp)
                                .alpha(heartAlpha),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (previewMode) {
                            PreviewDownloadButton(
                                state = previewDownloadState,
                                downloaded = previewDownloaded,
                                onClick = onPreviewDownload,
                            )
                        } else if (track?.streamUri != null) {
                            PreviewDownloadButton(
                                state = sharedDownloadState,
                                downloaded = sharedDownloaded,
                                onClick = { onSharedDownload(track) },
                                onCancel = { onCancelSharedDownload(track) },
                            )
                        } else {
                            MxIconButton(
                                iconRes =
                                    if (isFavorite) {
                                        R.drawable.ic_favorite
                                    } else {
                                        R.drawable.ic_favorite_border
                                    },
                                label = favoriteLabel,
                                animateIconChange = true,
                                onClick = { track?.let { onToggleFavorite(it.id) } },
                                iconModifier =
                                    Modifier.graphicsLayer {
                                        scaleX = favoriteScale.value
                                        scaleY = favoriteScale.value
                                    },
                            )
                        }
                    }

                    if (!previewMode) {
                        Box(
                            modifier =
                                Modifier
                                    .offset {
                                        IntOffset(sidePadding.roundToInt(), bottomRowTop.roundToInt())
                                    }
                                    .width(with(density) { (rootSize.width - sidePadding * 2f).toDp() })
                                    .height(BottomBarHeight)
                                    .alpha(bottomAlpha),
                        ) {
                            PlayerBottomBar(
                                lyricsSelected = lyricsMode,
                                queueSelected = queueMode,
                                enabled = clamped > 0.999f,
                                onLyricsClick = {
                                    if (lyricsMode) {
                                        lyricsMode = false
                                    } else {
                                        lyricsMode = true
                                        queueMode = false
                                    }
                                },
                                onQueueClick = {
                                    if (queueMode) {
                                        queueMode = false
                                    } else {
                                        queueMode = true
                                        lyricsMode = false
                                    }
                                },
                            )
                        }
                    }

                    PlayerSubHeader(
                        title = if (previewMode) stringResource(R.string.preview_title) else playlistName,
                        subtitle =
                            if (queueMode && trackPosition != null) {
                                stringResource(
                                    R.string.library_copy_detail,
                                    trackPosition,
                                    remember(queue) {
                                        mxtune.app.search.formatDuration(queue.sumOf { it.durationMs.coerceAtLeast(0L) })
                                    },
                                )
                            } else trackPosition,
                        closeLabel = closeLabel,
                        moreLabel = moreLabel,
                        onClose = onClose,
                        onMoreClick = { contextMenuOpen = true },
                        onMoreBounds = { contextMenuAnchor = it },
                        showMore = !previewMode,
                        onDrag = onHeaderDrag?.takeUnless { contextMenuOpen || modeMenuOpen || splitSwitching },
                        onDragEnd = onHeaderDragEnd,
                        contentOffsetY = if (collapseFromHeader) containerRect.top else 0f,
                        contentAlpha = headerAlpha,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                }
            }
            if (queueContent > 0.001f) {
                val queueSide = with(density) { QueueSidePadding.toPx() }
                val panelTop = headerBottom + with(density) { QueueTopGap.toPx() }
                val panelBottom = targetInfo.top - with(density) { LyricsEdgeGap.toPx() }
                val queueVisibility =
                    queueContent * ((panelProgress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                PlayerQueuePanel(
                    player = player,
                    canAddToPlaylist = canAddToPlaylist,
                    onAddTracks = onAddTracks,
                    onOrderSaved = onQueueOrderChange,
                    panelLeftPx = queueSide,
                    panelTopPx = panelTop,
                    panelWidthPx = rootSize.width - queueSide * 2f,
                    panelHeightPx = (panelBottom - panelTop).coerceAtLeast(0f),
                    visibility = queueVisibility,
                    hazeState = speedMenuHaze,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .previewTransform(preview, clamped, displayCornerDp, previewOffsetX, previewOffsetY),
                )
            }
            PlayerSpeedControl(
                player = if (previewMode && previewPlayer != null) previewPlayer else player,
                clamped = clamped,
                anchorLeftPx = sidePadding,
                anchorBottomPx = bottomRowTop + bottomBarHeight,
                pillWidthPx = with(density) { PillWidth.toPx() },
                pillHeightPx = with(density) { PillHeight.toPx() },
                chromeAlpha = bottomAlpha,
                dark = dark,
                hazeState = speedMenuHaze,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .previewTransform(preview, clamped, displayCornerDp, previewOffsetX, previewOffsetY),
            )
            val openModeMenu = modeMenu
            if (openModeMenu != null && !previewMode) {
                val modeMenuWidthPx = with(density) { GlassMenuWidth.toPx() }
                val actionSizePx = with(density) { SmallActionSize.toPx() }
                val actionTopPx =
                    controlsRect.top + (with(density) { ControlsHeight.toPx() } - actionSizePx) / 2f
                val transportPaddingPx = with(density) { TransportPadding.toPx() }
                val shuffleButtonRect =
                    Rect(
                        controlsRect.left + transportPaddingPx,
                        actionTopPx,
                        controlsRect.left + transportPaddingPx + actionSizePx,
                        actionTopPx + actionSizePx,
                    )
                val repeatButtonRect =
                    Rect(
                        controlsRect.right - transportPaddingPx - actionSizePx,
                        actionTopPx,
                        controlsRect.right - transportPaddingPx,
                        actionTopPx + actionSizePx,
                    )
                PlayerModeMenu(
                    menu = openModeMenu,
                    open = modeMenuOpen,
                    player = player,
                    buttonRectPx =
                        if (openModeMenu == PlayerModeMenu.Shuffle) {
                            shuffleButtonRect
                        } else {
                            repeatButtonRect
                        },
                    menuLeftPx =
                        if (openModeMenu == PlayerModeMenu.Shuffle) {
                            sidePadding
                        } else {
                            rootSize.width - sidePadding - modeMenuWidthPx
                        },
                    menuBottomPx = controlsRect.top - with(density) { GlassMenuGap.toPx() },
                    dark = dark,
                    hazeState = speedMenuHaze,
                    onDismiss = { modeMenuOpen = false },
                    onClosed = { if (!modeMenuOpen) modeMenu = null },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .previewTransform(preview, clamped, displayCornerDp, previewOffsetX, previewOffsetY),
                )
            }
            if (!previewMode) {
                PlayerContextMenu(
                    open = contextMenuOpen,
                    anchor = contextMenuAnchor,
                    track = track?.takeIf { it.streamUri == null },
                    store = store,
                    hazeState = speedMenuHaze,
                    dark = dark,
                    onDismiss = { contextMenuOpen = false },
                    onPlaylistsChanged = onPlaylistsChanged,
                    onShare = { shareTrackAudio(context, it) },
                    onExport = onExportTrack,
                    onDelete = { pendingDeleteTrack = it },
                    onOpenSettings = onOpenPlayerSettings,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .previewTransform(preview, clamped, displayCornerDp, previewOffsetX, previewOffsetY),
                )
            }
            val deleteCandidate = pendingDeleteTrack
            if (deleteCandidate != null) {
                MxDialog(
                    title = stringResource(R.string.track_delete_files_title_one),
                    onDismissRequest = { pendingDeleteTrack = null },
                    content = {
                        Text(
                            text = stringResource(R.string.track_delete_files_message_one),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    buttons = {
                        MxDialogButton(
                            label = stringResource(R.string.action_cancel),
                            position = DialogButtonPosition.Start,
                            onClick = { pendingDeleteTrack = null },
                        )
                        MxDialogButton(
                            label = stringResource(R.string.playlist_delete),
                            position = DialogButtonPosition.End,
                            contentColor = MaterialTheme.colorScheme.error,
                            onClick = {
                                pendingDeleteTrack = null
                                onDeleteTrack(deleteCandidate)
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun SplitArtworkCard(
    track: Track?,
    xPx: Float,
    widthPx: Float,
    heightDp: Dp,
    iconSize: Dp,
    shape: Shape,
    density: Density,
) {
    if (widthPx <= 0.5f) return
    val cardWidthDp = with(density) { widthPx.toDp() }
    val cardIconSize = minOf(iconSize, (cardWidthDp.value * 0.27f).dp)
    Box(
        modifier =
            Modifier
                .offset { IntOffset(xPx.roundToInt(), 0) }
                .width(cardWidthDp)
                .height(heightDp)
                .clip(shape),
    ) {
        TrackArtwork(
            track = track,
            iconSize = cardIconSize,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PlayerSubHeader(
    title: String,
    subtitle: String?,
    closeLabel: String,
    moreLabel: String,
    onClose: () -> Unit,
    onMoreClick: () -> Unit,
    onMoreBounds: (Rect) -> Unit,
    onDrag: ((Float) -> Unit)?,
    onDragEnd: (Boolean) -> Unit,
    contentOffsetY: Float,
    contentAlpha: Float,
    modifier: Modifier = Modifier,
    showMore: Boolean = true,
) {
    val latestDrag by rememberUpdatedState(onDrag)
    val latestDragEnd by rememberUpdatedState(onDragEnd)
    val dragModifier = if (onDrag == null) Modifier else Modifier.pointerInput(Unit) {
        val tracker = VelocityTracker()
        val dismissDistance = 64.dp.toPx()
        val flingDistance = 16.dp.toPx()
        val flingVelocity = 700.dp.toPx()
        var distance = 0f
        detectVerticalDragGestures(
            onDragStart = {
                distance = 0f
                tracker.resetTracking()
            },
            onVerticalDrag = { change, delta ->
                val next = (distance + delta).coerceAtLeast(0f)
                latestDrag?.invoke(next - distance)
                distance = next
                tracker.addPosition(change.uptimeMillis, Offset(0f, distance))
            },
            onDragEnd = {
                val fling = distance >= flingDistance && tracker.calculateVelocity().y >= flingVelocity
                latestDragEnd(distance >= dismissDistance || fling)
            },
            onDragCancel = { latestDragEnd(false) },
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(HeaderHeight)
            .then(dragModifier)
            .graphicsLayer {
                translationY = contentOffsetY
                alpha = contentAlpha
            },
    ) {
        MxIconButton(
            iconRes = R.drawable.ic_expand_more,
            label = closeLabel,
            onClick = onClose,
            morphOnPress = true,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
        )
        val showTimer = showMore && mxtune.app.player.SleepTimer.active && mxtune.app.player.SleepTimer.settings.showCountdown
        Column(
            modifier = Modifier.align(Alignment.Center).padding(start = 56.dp, end = if (showTimer) 144.dp else 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (showMore) {
            if (showTimer) SleepCountdown(Modifier.align(Alignment.CenterEnd).padding(end = 56.dp))
            val density = LocalDensity.current
            val visibleInset = with(density) { 4.dp.toPx() }
            MxIconButton(
                iconRes = R.drawable.ic_more_vert,
                label = moreLabel,
                onClick = onMoreClick,
                morphOnPress = true,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                        .onGloballyPositioned {
                            val raw = it.boundsInRoot()
                            onMoreBounds(
                                Rect(
                                    left = raw.left + visibleInset,
                                    top = raw.top + visibleInset,
                                    right = raw.right - visibleInset,
                                    bottom = raw.bottom - visibleInset,
                                ),
                            )
                        },
            )
        }
    }
}

@Composable
private fun PreviewTransport(
    playing: Boolean,
    enabled: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier.height(ControlsHeight).alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        PlayButton(
            playing = playing,
            enabled = enabled,
            onClick = onTogglePlay,
            pressed = pressed == 1,
            onPressedChange = { isPressed -> pressed = if (isPressed) 1 else 0 },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PreviewDownloadButton(
    state: DownloadState?,
    downloaded: Boolean,
    onClick: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val cancel = onCancel?.takeIf { state == DownloadState.Resolving || state is DownloadState.Downloading }
    val face = Modifier.size(HeartSize).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.1f))
    val progressTouch = if (cancel != null) {
        val haptics = rememberClickHaptics()
        val cancelLabel = stringResource(R.string.shared_download_cancel)
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = cancelLabel }
            .clickable(
                onClickLabel = cancelLabel,
                role = Role.Button,
                onClick = {
                    haptics()
                    cancel()
                },
            )
    } else {
        Modifier
    }
    when {
        downloaded && onCancel != null ->
            Box(face, contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    stringResource(R.string.search_downloaded),
                    Modifier.size(24.dp),
                    tint = scheme.onSurface,
                )
            }
        downloaded ->
            MxIconButton(
                iconRes = R.drawable.ic_check,
                label = stringResource(R.string.search_downloaded),
                animateIconChange = false,
                onClick = {},
            )
        state is DownloadState.Downloading && state.progress != null -> {
            val progress = state.progress
            Box(progressTouch, contentAlignment = Alignment.Center) {
                Box(
                    face,
                    contentAlignment = Alignment.Center,
                ) {
                    CircularWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(24.dp),
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                    )
                    if (cancel != null) Icon(painterResource(R.drawable.ic_close), null, Modifier.size(12.dp), tint = scheme.onSurface)
                }
            }
        }
        state is DownloadState.Resolving ||
            state is DownloadState.Downloading ||
            state is DownloadState.Saving ->
            Box(progressTouch, contentAlignment = Alignment.Center) {
                Box(
                    face,
                    contentAlignment = Alignment.Center,
                ) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = scheme.onSurfaceVariant,
                        trackColor = Color.Transparent,
                    )
                    if (cancel != null) Icon(painterResource(R.drawable.ic_close), null, Modifier.size(12.dp), tint = scheme.onSurface)
                }
            }
        else ->
            MxIconButton(
                iconRes = R.drawable.ic_download,
                label = stringResource(R.string.search_download),
                animateIconChange = false,
                onClick = onClick,
            )
    }
}

@Composable
private fun PlayerTransport(
    playing: Boolean,
    enabled: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffleClick: () -> Unit,
    onShuffleLongClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onRepeatLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressedIndex by remember { mutableIntStateOf(-1) }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ControlsHeight)
                .padding(horizontal = TransportPadding)
                .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        TransportModeAction(
            iconRes = R.drawable.ic_shuffle,
            label = stringResource(R.string.action_shuffle),
            active = shuffleEnabled,
            enabled = enabled,
            onClick = onShuffleClick,
            onLongClick = onShuffleLongClick,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        Row(
            modifier = Modifier.align(Alignment.Center).height(ControlsHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransportGap),
        ) {
            TransportCircleButton(
                iconRes = R.drawable.ic_skip_previous,
                label = stringResource(R.string.action_previous),
                enabled = enabled,
                onClick = onPrevious,
                pressed = pressedIndex == 1,
                onPressedChange = { pressed -> pressedIndex = if (pressed) 1 else -1 },
            )
            PlayButton(
                playing = playing,
                enabled = enabled,
                onClick = onTogglePlay,
                pressed = pressedIndex == 2,
                onPressedChange = { pressed -> pressedIndex = if (pressed) 2 else -1 },
            )
            TransportCircleButton(
                iconRes = R.drawable.ic_skip_next,
                label = stringResource(R.string.action_next),
                enabled = enabled,
                onClick = onNext,
                pressed = pressedIndex == 3,
                onPressedChange = { pressed -> pressedIndex = if (pressed) 3 else -1 },
            )
        }
        TransportModeAction(
            iconRes = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            label = stringResource(R.string.action_repeat),
            active = repeatMode != Player.REPEAT_MODE_OFF,
            enabled = enabled,
            onClick = onRepeatClick,
            onLongClick = onRepeatLongClick,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransportModeAction(
    iconRes: Int,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val corner by
        animateDpAsState(
            targetValue = if (pressed) TransportPressedCorner else SmallActionSize / 2,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "mode-icon-corner",
        )
    val container by
        animateColorAsState(
            targetValue =
                if (pressed) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                } else {
                    Color.Transparent
                },
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "mode-icon-container",
        )
    val contentColor by
        animateColorAsState(
            targetValue =
                if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            animationSpec = motionTween(160),
            label = "mode-icon-color",
        )
    val dotAlpha by
        animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = motionTween(160),
            label = "mode-icon-dot",
        )
    Box(
        modifier =
            modifier
                .size(SmallActionSize)
                .clip(RoundedCornerShape(corner))
                .background(container)
                .combinedClickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp)) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 26.dp)
                        .size(4.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun TransportCircleButton(
    iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) { onPressedChange(isPressed) }
    PressHaptics(interactionSource)
    val width by
        animateDpAsState(
            targetValue = if (pressed) PrevNextPressedWidth else PrevNextSize,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "transport-circle-width",
        )
    val corner by
        animateDpAsState(
            targetValue = if (pressed) PrevNextPressedCorner else PrevNextSize / 2,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "transport-circle-corner",
        )
    val container by
        animateColorAsState(
            targetValue =
                MaterialTheme.colorScheme.onSurface.copy(alpha = if (pressed) 0.16f else 0.1f),
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "transport-circle-container",
        )
    Box(
        modifier =
            Modifier
                .width(width)
                .height(PrevNextSize)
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
private fun PlayButton(
    playing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) { onPressedChange(isPressed) }
    PressHaptics(interactionSource)
    val buttonWidth by
        animateDpAsState(
            targetValue =
                (if (playing) PlayPlayingWidth else PlayPausedWidth) +
                    (if (pressed) PlayPressGrow else 0.dp),
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "play-button-width",
        )
    val corner by
        animateDpAsState(
            targetValue =
                when {
                    pressed -> PlayPressedCorner
                    playing -> PlayPlayingCorner
                    else -> PlayPausedCorner
                },
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "play-button-corner",
        )
    Box(
        modifier =
            Modifier
                .width(buttonWidth)
                .height(PlayHeight)
                .clip(RoundedCornerShape(corner))
                .themedBackground(
                    MaterialTheme.colorScheme.primary,
                    GradientArea.Accents,
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (fadeIn(motionTween(160)) + scaleIn(initialScale = 0.82f)) togetherWith
                    (fadeOut(motionTween(120)) + scaleOut(targetScale = 0.82f))
            },
            label = "play-button-icon",
            contentAlignment = Alignment.Center,
        ) { playingNow ->
            Icon(
                painter = painterResource(if (playingNow) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                contentDescription =
                    stringResource(if (playingNow) R.string.action_pause else R.string.action_play),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(CenterIconSize),
            )
        }
    }
}

@Composable
private fun PlayerBottomBar(
    lyricsSelected: Boolean,
    queueSelected: Boolean,
    enabled: Boolean,
    onLyricsClick: () -> Unit,
    onQueueClick: () -> Unit,
) {
    var pressedPill by remember { mutableIntStateOf(-1) }
    val selectionSpec =
        motionSpring<Color>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 700f,
        )
    val lyricsTint by
        animateColorAsState(
            targetValue =
                if (lyricsSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            animationSpec = selectionSpec,
            label = "lyrics-pill-tint",
        )
    val queueTint by
        animateColorAsState(
            targetValue =
                if (queueSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            animationSpec = selectionSpec,
            label = "queue-pill-tint",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(BottomBarHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.width(PillWidth))
        Row(horizontalArrangement = Arrangement.spacedBy(ClusterSeam)) {
            PillSurface(
                width =
                    when {
                        pressedPill == 0 -> PillPressedWidth
                        pressedPill == 1 -> PillSiblingWidth
                        else -> PillWidth
                    },
                selected = lyricsSelected,
                pressed = pressedPill == 0,
                enabled = enabled,
                onClick = onLyricsClick,
                onPressedChange = { pressed -> pressedPill = if (pressed) 0 else -1 },
                outerStart = true,
                outerEnd = false,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_format_quote),
                    contentDescription = stringResource(R.string.action_lyrics),
                    tint = lyricsTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            PillSurface(
                width =
                    when {
                        pressedPill == 1 -> PillPressedWidth
                        pressedPill == 0 -> PillSiblingWidth
                        else -> PillWidth
                    },
                selected = queueSelected,
                pressed = pressedPill == 1,
                enabled = enabled,
                onClick = onQueueClick,
                onPressedChange = { pressed -> pressedPill = if (pressed) 1 else -1 },
                outerStart = false,
                outerEnd = true,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_playlists),
                    contentDescription = stringResource(R.string.action_queue),
                    tint = queueTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun PillSurface(
    width: Dp,
    selected: Boolean,
    pressed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
    outerStart: Boolean,
    outerEnd: Boolean,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) { onPressedChange(isPressed) }
    PressHaptics(interactionSource)
    val animatedWidth by
        animateDpAsState(
            targetValue = width,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "pill-width",
        )
    val startTarget =
        when {
            pressed && (selected || outerStart) -> PillPressedCorner
            selected || outerStart -> PillCorner
            else -> ClusterInnerCorner
        }
    val endTarget =
        when {
            pressed && (selected || outerEnd) -> PillPressedCorner
            selected || outerEnd -> PillCorner
            else -> ClusterInnerCorner
        }
    val startCorner by
        animateDpAsState(
            targetValue = startTarget,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "pill-start-corner",
        )
    val endCorner by
        animateDpAsState(
            targetValue = endTarget,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "pill-end-corner",
        )
    val shape =
        RoundedCornerShape(
            topStart = startCorner,
            bottomStart = startCorner,
            topEnd = endCorner,
            bottomEnd = endCorner,
        )
    val container by
        animateColorAsState(
            targetValue =
                when {
                    selected -> MaterialTheme.colorScheme.primary
                    pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                },
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "pill-container",
        )
    Box(
        modifier =
            Modifier
                .width(animatedWidth)
                .height(PillHeight)
                .clip(shape)
                .background(container)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun LyricsView(
    state: LyricsUiState,
    positionState: State<Long>,
    playing: Boolean,
    speed: Float = 1f,
    appearance: LyricsAppearance,
    modifier: Modifier = Modifier,
) {
    val lineStyle = playerLyricStyle(appearance)
    val lineGap = playerLyricGap(appearance)
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn(motionTween(220)) togetherWith fadeOut(motionTween(160)) },
        label = "lyrics-state",
        modifier = modifier,
    ) { current ->
        when (current) {
            LyricsUiState.Idle, LyricsUiState.Loading ->
                LyricsFallback(
                    text = stringResource(R.string.lyrics_loading),
                    loading = true,
                    modifier = Modifier.fillMaxSize(),
                )
            LyricsUiState.NoTrack ->
                LyricsFallback(
                    text = stringResource(R.string.track_nothing_playing),
                    iconRes = R.drawable.ic_music_note,
                    modifier = Modifier.fillMaxSize(),
                )
            LyricsUiState.Missing ->
                LyricsFallback(
                    text = stringResource(R.string.lyrics_not_found),
                    iconRes = R.drawable.ic_format_quote,
                    modifier = Modifier.fillMaxSize(),
                )
            is LyricsUiState.Ready ->
                when (val lyrics = current.lyrics) {
                    is Lyrics.Synced -> {
                        val position = rememberSmoothPosition(positionState, playing, lyrics.lines, speed)
                        SyncedLyrics(lyrics.lines, position, lineStyle, lineGap, Modifier.fillMaxSize())
                    }
                    is Lyrics.Plain ->
                        PlainLyrics(lyrics.lines, lineStyle, lineGap, Modifier.fillMaxSize())
                }
        }
    }
}

@Composable
internal fun PlayerLyricsSample(lines: List<LyricLine>, appearance: LyricsAppearance, modifier: Modifier = Modifier) {
    val state = remember(lines) { LyricsUiState.Ready(Lyrics.Synced(lines)) }
    val position = remember { mutableLongStateOf(4200L) }
    LyricsView(state = state, positionState = position, playing = false, appearance = appearance, modifier = modifier)
}

@Composable
private fun playerLyricStyle(appearance: LyricsAppearance): TextStyle =
    MaterialTheme.typography.titleLarge.copy(
        fontSize = appearance.fontSizeSp.sp,
        lineHeight = (appearance.fontSizeSp * (32f / 22f) * (appearance.spacingPercent / 100f)).sp,
        textAlign = if (appearance.centered) TextAlign.Center else TextAlign.Unspecified,
    )

private fun playerLyricGap(appearance: LyricsAppearance): Dp = LyricsLineGap * (appearance.spacingPercent / 100f)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsFallback(
    text: String,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    loading: Boolean = false,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LyricsStateGap),
        ) {
            if (loading) {
                LoadingIndicator(
                    modifier = Modifier.size(LyricsStateIconSize),
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (iconRes != null) {
                Box(
                    modifier =
                        Modifier
                            .size(LyricsStateBadgeSize)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(LyricsStateIconSize),
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val LyricsFadeAlphas =
    floatArrayOf(1f, 0.97f, 0.9f, 0.78f, 0.65f, 0.5f, 0.35f, 0.22f, 0.1f, 0.03f, 0f)

private fun Modifier.lyricsEdgeFade(fade: Dp, background: Color): Modifier =
    drawWithContent {
        drawContent()
        val height = size.height.coerceAtLeast(1f)
        val fraction = (fade.toPx() / height).coerceIn(0f, 0.499f)
        if (fraction > 0f) {
            val stops = buildList {
                LyricsFadeAlphas.forEachIndexed { index, alpha ->
                    add((fraction * (index / 10f)) to background.copy(alpha = alpha))
                }
                for (index in LyricsFadeAlphas.indices.reversed()) {
                    val position = 1f - fraction * (index / 10f)
                    if (position > last().first) {
                        add(position to background.copy(alpha = LyricsFadeAlphas[index]))
                    }
                }
            }
            drawRect(
                brush =
                    Brush.verticalGradient(
                        *stops.toTypedArray(),
                        startY = 0f,
                        endY = height,
                    ),
                size = size,
            )
        }
    }

@Composable
private fun rememberSmoothPosition(
    positionState: State<Long>,
    playing: Boolean,
    lines: List<LyricLine>,
    speed: Float,
): State<Long> {
    if (!playing) return positionState
    val smoothPosition = remember(lines, positionState) { mutableLongStateOf(positionState.value) }
    LaunchedEffect(smoothPosition, speed) {
        var anchorSongMs = positionState.value
        var anchorFrameNs = withFrameNanos { it }
        smoothPosition.longValue = anchorSongMs
        while (true) {
            withFrameNanos { frameNs ->
                val latest = positionState.value
                if (latest != anchorSongMs) {
                    anchorSongMs = latest
                    anchorFrameNs = frameNs
                }
                smoothPosition.longValue = interpolatedLyricPosition(anchorSongMs, frameNs - anchorFrameNs, speed)
            }
        }
    }
    return smoothPosition
}

@Composable
private fun LyricLineSlot(
    index: Int,
    text: String,
    plainText: AnnotatedString,
    active: Boolean,
    lineStartMs: Long,
    nextStartMs: Long?,
    smoothPosition: State<Long>,
    activeColor: Color,
    inactiveColor: Color,
    style: TextStyle,
    lineGap: Dp,
    lineHeights: SnapshotStateMap<Int, Float>,
) {
    val lineColor by
        animateColorAsState(
            targetValue = if (active) activeColor else inactiveColor,
            animationSpec = motionTween(260),
            label = "lyric-line-color",
        )
    val modifier =
        Modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                val height = size.height.toFloat()
                if (lineHeights[index] != height) {
                    lineHeights[index] = height
                }
            }
            .padding(vertical = lineGap / 2)
    if (active) {
        ActiveLyricLine(
            text = text,
            lineStartMs = lineStartMs,
            nextStartMs = nextStartMs,
            smoothPosition = smoothPosition,
            activeColor = activeColor,
            inactiveColor = inactiveColor,
            style = style,
            modifier = modifier,
        )
    } else {
        Text(
            text = plainText,
            style = style,
            color = lineColor,
            modifier = modifier,
        )
    }
}

@Composable
private fun ActiveLyricLine(
    text: String,
    lineStartMs: Long,
    nextStartMs: Long?,
    smoothPosition: State<Long>,
    activeColor: Color,
    inactiveColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val tokenRanges = remember(text) { lyricTokenRanges(text) }
    val wordStarts =
        remember(text, lineStartMs, nextStartMs) {
            lyricWordStarts(lineStartMs, nextStartMs, tokenRanges.size)
        }
    val textMeasurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val textLayout =
            remember(text, style, constraints.maxWidth) {
                textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = style,
                    constraints = Constraints.fixedWidth(constraints.maxWidth),
                )
            }
        val wordRects =
            remember(textLayout, tokenRanges) {
                tokenRanges.map { range ->
                    var union: Rect? = null
                    for (index in range) {
                        val box = textLayout.getBoundingBox(index)
                        union =
                            if (union == null) {
                                box
                            } else {
                                Rect(
                                    left = minOf(union.left, box.left),
                                    top = minOf(union.top, box.top),
                                    right = maxOf(union.right, box.right),
                                    bottom = maxOf(union.bottom, box.bottom),
                                )
                            }
                    }
                    union ?: Rect.Zero
                }
            }
        val density = LocalDensity.current
        val highlight = remember { Path() }
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { textLayout.size.height.toDp() })
                    .graphicsLayer(),
        ) {
            drawText(textLayout, color = inactiveColor)
            val position = smoothPosition.value
            highlight.reset()
            wordRects.forEachIndexed { wordIndex, rect ->
                val start = wordStarts.getOrNull(wordIndex) ?: lineStartMs
                val progress =
                    ((position - start).toFloat() / LyricWordFadeMs.toFloat()).coerceIn(0f, 1f)
                if (progress > 0f) {
                    val right =
                        if (progress >= 1f) rect.right else rect.left + rect.width * progress
                    highlight.addRect(
                        Rect(rect.left, rect.top, right, rect.bottom),
                    )
                }
            }
            if (!highlight.isEmpty) {
                clipPath(highlight) {
                    drawText(textLayout, color = activeColor)
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    smoothPosition: State<Long>,
    style: TextStyle,
    lineGap: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val activeColor = scheme.onSurface
    val inactiveColor = scheme.onSurface.copy(alpha = if (dark) 0.55f else 0.58f)
    val scrollState = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    val lineHeights = remember(lines) { mutableStateMapOf<Int, Float>() }
    var initialScrollDone by remember(lines) { mutableStateOf(false) }
    val plainTexts = remember(lines) { lines.map { AnnotatedString(it.text) } }
    val activeIndex by
        remember(lines, smoothPosition) {
            derivedStateOf { activeLyricIndex(lines, smoothPosition.value) }
        }
    val anchorIndex = activeIndex.coerceAtLeast(0)
    LaunchedEffect(lines) {
        scrollState.scrollTo(0)
        initialScrollDone = false
    }
    LaunchedEffect(anchorIndex, viewportPx, lineHeights.size, scrollState.maxValue) {
        if (viewportPx <= 0) return@LaunchedEffect
        var top = with(density) { LyricsContentPadding.toPx() }
        for (index in 0 until anchorIndex) {
            val height = lineHeights[index] ?: return@LaunchedEffect
            top += height
        }
        val height = lineHeights[anchorIndex] ?: return@LaunchedEffect
        val target =
            (top - (viewportPx - height) / 2f)
                .roundToInt()
                .coerceIn(0, scrollState.maxValue)
        if (initialScrollDone) {
            scrollState.animateScrollTo(target)
        } else {
            scrollState.scrollTo(target)
            initialScrollDone = true
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .lyricsEdgeFade(LyricsFade, scheme.surfaceContainer)
            .onSizeChanged { viewportPx = it.height },
    ) {
        Box(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            Column(Modifier.fillMaxWidth().graphicsLayer()) {
                Spacer(Modifier.height(LyricsContentPadding))
                lines.forEachIndexed { index, line ->
                    key(line.timeMs, index) {
                        LyricLineSlot(
                            index = index,
                            text = line.text,
                            plainText = plainTexts[index],
                            active = index == activeIndex,
                            lineStartMs = line.timeMs,
                            nextStartMs = lines.getOrNull(index + 1)?.timeMs,
                            smoothPosition = smoothPosition,
                            activeColor = activeColor,
                            inactiveColor = inactiveColor,
                            style = style,
                            lineGap = lineGap,
                            lineHeights = lineHeights,
                        )
                    }
                }
                Spacer(Modifier.height(LyricsContentPadding))
            }
        }
    }
}

@Composable
private fun PlainLyrics(
    lines: List<String>,
    style: TextStyle,
    lineGap: Dp,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(lines) { scrollState.scrollTo(0) }
    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .lyricsEdgeFade(LyricsFade, MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = LyricsContentPadding, bottom = LyricsContentPadding)
                    .graphicsLayer(),
            ) {
                lines.forEach { line ->
                    if (line.isBlank()) {
                        Spacer(Modifier.height(lineGap * 2))
                    } else {
                        Text(
                            text = line,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = lineGap / 2),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerSeekBar(
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    appearance: ProgressAppearance,
    onSeek: ((Float) -> Unit)?,
    level: () -> Float,
    modifier: Modifier = Modifier,
    timeGap: Dp = 4.dp,
    timesAlpha: Float = 1f,
) {
    Column(modifier) {
        WavyProgress(
            progress = progress,
            playing = playing,
            durationMs = durationMs,
            onSeek = onSeek,
            level = level,
            appearance = appearance,
        )
        Spacer(Modifier.height(timeGap))
        Row(Modifier.fillMaxWidth().alpha(timesAlpha), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.bodySmall
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Text(formatDuration(positionMs), style = style, color = color)
            Text(formatDuration(durationMs), style = style, color = color)
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
