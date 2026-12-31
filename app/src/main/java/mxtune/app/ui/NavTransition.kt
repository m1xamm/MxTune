package mxtune.app.ui

import mxtune.app.theme.BlurTarget
import mxtune.app.theme.Effects
import android.content.Context
import android.os.Build
import android.view.RoundedCorner
import android.view.WindowManager
import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import mxtune.app.theme.motionTween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val ParallaxFraction = 0.22f
private const val ScrimAlpha = 0.32f
private const val CardShrink = 0.147f
internal const val BackPreviewShrink = 0.10f
private const val CardShrinkEnd = 0.45f
internal const val CardScrim = 0.62f
private const val CardExitMillis = 280
private const val CardExitDelayMs = 60
private const val BackFadeThreshold = 0.35f
private val PageCorner = 28.dp
private val PageBlur = 14.dp
internal val CardBlur = 16.dp
private val DefaultDisplayCorner = 28.dp
private val BackPreviewEasing = CubicBezierEasing(0f, 0f, 0f, 1f)
private val BackCommitSpec get() = motionTween<Float>(240, easing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f))
private val BackButtonSpec get() = motionTween<Float>(220, easing = FastOutSlowInEasing)
internal val BackCancelSpec get() = motionTween<Float>(220, easing = BackPreviewEasing)

internal class BackPreview {
    var progress = 0f
        private set
    var fromRight = false
        private set
    var verticalDrag = 0f
        private set
    private var startY: Float? = null

    fun update(event: BackEventCompat) {
        val originY = startY ?: event.touchY.also { startY = it }
        progress = BackPreviewEasing.transform(event.progress.coerceIn(0f, 1f))
        fromRight = event.swipeEdge == BackEventCompat.EDGE_RIGHT
        verticalDrag = event.touchY - originY
    }
}

internal fun backPreviewOffset(
    progress: Float,
    fromRight: Boolean,
    verticalDrag: Float,
    width: Float,
    height: Float,
    density: Density,
): Offset {
    val margin = with(density) { 8.dp.toPx() }
    val xLimit = (width * BackPreviewShrink / 2f - margin).coerceAtLeast(0f)
    val yLimit = (height * BackPreviewShrink / 2f - margin).coerceAtLeast(0f)
    val direction = if (fromRight) -1f else 1f
    return Offset(
        x = direction * xLimit * progress,
        y = (verticalDrag * 0.18f).coerceIn(-yLimit, yLimit) * progress,
    )
}

internal fun displayCornerRadius(context: Context): Dp {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return DefaultDisplayCorner
    val insets = context.getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
    val radiusPx =
        listOf(
            RoundedCorner.POSITION_TOP_LEFT,
            RoundedCorner.POSITION_TOP_RIGHT,
            RoundedCorner.POSITION_BOTTOM_LEFT,
            RoundedCorner.POSITION_BOTTOM_RIGHT,
        ).mapNotNull { insets.getRoundedCorner(it)?.radius }
            .filter { it > 0 }
            .maxOrNull()
            ?: return DefaultDisplayCorner
    return (radiusPx / context.resources.displayMetrics.density).dp
}

@Stable
class NavTransition<T>(
    initial: T,
    private val scope: CoroutineScope,
) {
    var current by mutableStateOf(initial)
        private set
    var from by mutableStateOf(initial)
        private set
    var to by mutableStateOf(initial)
        private set
    var enterFromRight by mutableStateOf(true)
        private set
    var incomingOnTop by mutableStateOf(true)
        private set
    var predictiveBack by mutableStateOf(false)
        private set
    var backDragY by mutableStateOf(0f)
        private set
    val exit: Float
        get() = exitAnim.value
    private val fraction = Animatable(1f)
    private val exitAnim = Animatable(0f)
    private var backPreview = BackPreview()
    private var job: Job? = null
    private var token = 0

    val progress: Float
        get() = fraction.value
    val active: Boolean
        get() = from != to

    fun snap(value: T) {
        token++
        job?.cancel()
        current = value
        from = value
        to = value
        scope.launch {
            fraction.snapTo(1f)
            exitAnim.snapTo(0f)
        }
    }

    fun navigateTo(
        target: T,
        enterFromRight: Boolean,
        incomingOnTop: Boolean,
        spec: FiniteAnimationSpec<Float>,
        cardExit: Boolean = false,
        onDone: () -> Unit = {},
    ) {
        val old = if (active) to else current
        val t = ++token
        job?.cancel()
        job =
            scope.launch {
                fraction.snapTo(0f)
                exitAnim.snapTo(0f)
                predictiveBack = false
                current = target
                from = old
                to = target
                this@NavTransition.enterFromRight = enterFromRight
                this@NavTransition.incomingOnTop = incomingOnTop
                val buttonExit = cardExit && !incomingOnTop
                coroutineScope {
                    launch { fraction.animateTo(1f, if (buttonExit) BackButtonSpec else spec) }
                    if (!incomingOnTop && !buttonExit) {
                        launch {
                            exitAnim.animateTo(
                                targetValue = 1f,
                                animationSpec =
                                    motionTween(CardExitMillis, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
                if (token != t) return@launch
                from = target
                to = target
                onDone()
            }
    }

    suspend fun beginBack(fromValue: T, toValue: T, incomingOnTop: Boolean): Int {
        val t = ++token
        job?.cancel()
        fraction.snapTo(0f)
        exitAnim.snapTo(0f)
        backPreview = BackPreview()
        predictiveBack = false
        backDragY = 0f
        current = fromValue
        from = fromValue
        to = toValue
        this.incomingOnTop = incomingOnTop
        enterFromRight = false
        return t
    }

    suspend fun seekBack(event: BackEventCompat) {
        backPreview.update(event)
        predictiveBack = true
        enterFromRight = backPreview.fromRight
        backDragY = backPreview.verticalDrag
        fraction.snapTo(backPreview.progress)
    }

    internal suspend fun seekBackSlide(event: BackEventCompat, width: Int) {
        val safeWidth = width.coerceAtLeast(1).toFloat()
        val progress =
            when (event.swipeEdge) {
                BackEventCompat.EDGE_RIGHT -> (safeWidth - event.touchX) / safeWidth
                BackEventCompat.EDGE_LEFT -> event.touchX / safeWidth
                else -> if (event.progress > 0f) event.progress else event.touchX / (safeWidth * 0.6f)
            }
        enterFromRight =
            when (event.swipeEdge) {
                BackEventCompat.EDGE_RIGHT -> true
                BackEventCompat.EDGE_LEFT -> false
                else -> event.touchX > width / 2f
            }
        fraction.snapTo(progress.coerceIn(0f, 1f))
        exitAnim.snapTo(0f)
    }

    fun finishBack(
        token: Int,
        committed: Boolean,
        spec: FiniteAnimationSpec<Float>,
        slide: Boolean = false,
        onCommitted: () -> Unit = {},
    ) {
        if (token != this.token) return
        job?.cancel()
        val activeToken = token
        job =
            scope.launch {
                if (committed) {
                    val exitDelay = if (slide) {
                        val start = fraction.value.coerceIn(0f, CardShrinkEnd)
                        ((CardShrinkEnd - start) / CardShrinkEnd * CardExitDelayMs).toInt()
                    } else {
                        0
                    }
                    val commitSpec = when {
                        predictiveBack -> BackCommitSpec
                        slide -> spec
                        else -> BackButtonSpec
                    }
                    coroutineScope {
                        launch { fraction.animateTo(1f, commitSpec) }
                        if (!incomingOnTop && (predictiveBack || slide)) {
                            launch {
                                exitAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = if (predictiveBack) BackCommitSpec else
                                        motionTween(CardExitMillis, delayMillis = exitDelay, easing = FastOutSlowInEasing),
                                )
                            }
                        }
                    }
                    if (activeToken != this@NavTransition.token) return@launch
                    current = to
                    onCommitted()
                    from = current
                    to = current
                } else {
                    fraction.animateTo(0f, if (slide) spec else BackCancelSpec)
                    if (activeToken != this@NavTransition.token) return@launch
                    from = current
                    to = current
                }
                exitAnim.snapTo(0f)
            }
    }

    fun isToken(token: Int): Boolean = token == this.token
}

@Composable
fun <T> rememberNavTransition(initial: T): NavTransition<T> {
    val scope = rememberCoroutineScope()
    return remember { NavTransition(initial, scope) }
}

@Composable
fun <T> PushPopLayers(
    transition: NavTransition<T>,
    modifier: Modifier = Modifier,
    layerBackground: Color = Color.Unspecified,
    card: Boolean = false,
    backPreviewBlur: Dp = if (card) CardBlur else PageBlur,
    contentKey: ((T) -> Any)? = null,
    content: @Composable (T) -> Unit,
) {
    val context = LocalContext.current
    val cardCorner = remember(context) { displayCornerRadius(context) }
    val pageContent = if (contentKey == null) content else rememberPageContent(contentKey, content)
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val from = transition.from
        val to = transition.to
        if (from == to) {
            LayerSurface(layerBackground) { pageContent(to) }
            return@BoxWithConstraints
        }
        val p = transition.progress.coerceIn(0f, 1f)
        val enterFromRight = transition.enterFromRight
        if (transition.predictiveBack && !transition.incomingOnTop) {
            val settle = transition.exit
            val exposure = p * (1f - settle)
            val offset = backPreviewOffset(
                p,
                enterFromRight,
                transition.backDragY,
                widthPx,
                with(density) { maxHeight.toPx() },
                density,
            )
            PageLayer(
                blur = backPreviewBlur * exposure,
                dim = ScrimAlpha * exposure,
                layerBackground = layerBackground,
            ) { pageContent(to) }
            PageLayer(
                offsetX = offset.x,
                offsetY = offset.y,
                scale = 1f - BackPreviewShrink * p,
                alpha = 1f - settle,
                cornerRadius = cardCorner,
                allCorners = true,
                layerBackground = layerBackground,
            ) { pageContent(from) }
            return@BoxWithConstraints
        }
        if (card) {
            if (transition.incomingOnTop) {
                PageLayer(
                    blur = CardBlur * p,
                    dim = CardScrim * p,
                    layerBackground = layerBackground,
                ) {
                    pageContent(from)
                }
                PageLayer(
                    scale = 1f - CardShrink * (1f - p),
                    alpha = p,
                    cornerRadius = cardCorner,
                    allCorners = true,
                    layerBackground = layerBackground,
                ) {
                    pageContent(to)
                }
            } else {
                LayerSurface(layerBackground) {
                    if (p < BackFadeThreshold) {
                        PageLayer(alpha = 1f - p / BackFadeThreshold) { pageContent(from) }
                    } else {
                        PageLayer(alpha = (p - BackFadeThreshold) / (1f - BackFadeThreshold)) {
                            pageContent(to)
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }
        val direction = if (enterFromRight) 1f else -1f
        if (transition.incomingOnTop) {
            PageLayer(
                offsetX = -direction * widthPx * ParallaxFraction * p,
                dim = ScrimAlpha * p,
                blur = PageBlur * p,
                layerBackground = layerBackground,
            ) {
                pageContent(from)
            }
            PageLayer(
                offsetX = direction * widthPx * (1f - p),
                cornerLeft = direction > 0f,
                cornerRadius = PageCorner * (1f - p),
                layerBackground = layerBackground,
            ) {
                pageContent(to)
            }
        } else {
            PageLayer(
                offsetX = direction * widthPx * ParallaxFraction * (1f - p),
                dim = ScrimAlpha * (1f - p),
                blur = PageBlur * (1f - p),
                layerBackground = layerBackground,
            ) {
                pageContent(to)
            }
            PageLayer(
                offsetX = -direction * widthPx * p,
                cornerLeft = -direction > 0f,
                cornerRadius = PageCorner * p,
                layerBackground = layerBackground,
            ) {
                pageContent(from)
            }
        }
    }
}

@Composable
private fun <T> rememberPageContent(
    contentKey: (T) -> Any,
    content: @Composable (T) -> Unit,
): @Composable (T) -> Unit {
    val stateHolder = rememberSaveableStateHolder()
    val currentContent by rememberUpdatedState(content)
    val pages = remember { mutableMapOf<Any, @Composable (T) -> Unit>() }
    return { page ->
        val key = contentKey(page)
        val render = pages.getOrPut(key) {
            movableContentOf { value: T ->
                stateHolder.SaveableStateProvider(key) { currentContent(value) }
            }
        }
        render(page)
    }
}

@Composable
private fun LayerSurface(
    background: Color,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(
                    if (background != Color.Unspecified) {
                        Modifier.themedBackground(background, GradientArea.Background)
                    } else {
                        Modifier
                    },
                ),
    ) {
        content()
    }
}

@Composable
private fun PageLayer(
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    scale: Float = 1f,
    alpha: Float = 1f,
    dim: Float = 0f,
    blur: Dp = 0.dp,
    cornerRadius: Dp = 0.dp,
    cornerLeft: Boolean = false,
    allCorners: Boolean = false,
    layerBackground: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    val scaledBlur = blur * (Effects.blur.radius(BlurTarget.Transitions) / CardBlur.value)
    val blurActive = scaledBlur > 0.05.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = offsetX
                        translationY = offsetY
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha.coerceIn(0f, 1f)
                        if (cornerRadius > 0.05.dp) {
                            val localCorner = (cornerRadius.value / scale.coerceAtLeast(0.01f)).dp
                            shape =
                                if (allCorners) {
                                    RoundedCornerShape(localCorner)
                                } else if (cornerLeft) {
                                    RoundedCornerShape(
                                        topStart = localCorner,
                                        bottomStart = localCorner,
                                    )
                                } else {
                                    RoundedCornerShape(
                                        topEnd = localCorner,
                                        bottomEnd = localCorner,
                                    )
                                }
                            clip = true
                        }
                    }
                    .movingBlur(horizontal = true, offset = offsetX)
                    .then(if (blurActive) Modifier.blur(scaledBlur) else Modifier),
        ) {
            LayerSurface(layerBackground) { content() }
        }
        if (dim > 0.001f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }
    }
}

