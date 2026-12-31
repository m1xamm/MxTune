@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import kotlin.math.min

private val RefreshIndicatorSize = 48.dp
private const val CookieLobes = 8

private fun refreshCookie(innerRadius: Float, rounding: Float) =
    RoundedPolygon.star(
        numVerticesPerRadius = CookieLobes,
        innerRadius = innerRadius,
        rounding = CornerRounding(radius = rounding),
        innerRounding = CornerRounding(radius = 0.36f),
    ).normalized()

private fun polygonScaleFactor(polygons: List<RoundedPolygon>): Float {
    var scaleFactor = 1f
    val bounds = FloatArray(4)
    val maxBounds = FloatArray(4)
    polygons.forEach { polygon ->
        polygon.calculateBounds(bounds)
        polygon.calculateMaxBounds(maxBounds)
        val scaleX = (bounds[2] - bounds[0]) / (maxBounds[2] - maxBounds[0])
        val scaleY = (bounds[3] - bounds[1]) / (maxBounds[3] - maxBounds[1])
        scaleFactor = min(scaleFactor, maxOf(scaleX, scaleY))
    }
    return scaleFactor
}

private val RefreshCookie = refreshCookie(innerRadius = 0.86f, rounding = 0.4f)
private val StretchedCookie = refreshCookie(innerRadius = 0.81f, rounding = 0.24f)
private val PullMorph = Morph(RefreshCookie, StretchedCookie)
private val RefreshPolygons =
    listOf(
        StretchedCookie,
        MaterialShapes.SoftBurst,
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Pentagon,
        MaterialShapes.Pill,
        MaterialShapes.Sunny,
        MaterialShapes.Cookie4Sided,
        MaterialShapes.Oval,
    )
private val RefreshShapeScale =
    polygonScaleFactor(RefreshPolygons) *
        (
            LoadingIndicatorDefaults.IndicatorSize.value /
                minOf(
                    LoadingIndicatorDefaults.ContainerWidth.value,
                    LoadingIndicatorDefaults.ContainerHeight.value,
                )
            )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MxPullRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            MxRefreshIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = content,
    )
}

@Composable
private fun MxRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val atRest by remember(state) { derivedStateOf { state.distanceFraction <= 0.001f } }
    var wasRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing, atRest) {
        if (isRefreshing) {
            wasRefreshing = true
        } else if (atRest) {
            wasRefreshing = false
        }
    }
    if (!isRefreshing && atRest) return
    val showRefreshing = isRefreshing || wasRefreshing
    val thresholdPx =
        with(LocalDensity.current) { PullToRefreshDefaults.PositionalThreshold.toPx() }
    val containerColor = LoadingIndicatorDefaults.containedContainerColor
    val indicatorColor = LoadingIndicatorDefaults.containedIndicatorColor
    Box(
        modifier =
            modifier
                .size(RefreshIndicatorSize)
                .drawWithContent {
                    clipRect(
                        top = 0f,
                        left = -Float.MAX_VALUE,
                        right = Float.MAX_VALUE,
                        bottom = Float.MAX_VALUE,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                }
                .graphicsLayer {
                    translationY = state.distanceFraction * thresholdPx - size.height
                },
    ) {
        if (showRefreshing) {
            ContainedLoadingIndicator(
                modifier = Modifier.fillMaxSize(),
                containerColor = containerColor,
                indicatorColor = indicatorColor,
                polygons = RefreshPolygons,
            )
        } else {
            val path = remember { Path() }
            val matrix = remember { Matrix() }
            Canvas(Modifier.fillMaxSize()) {
                val progress = state.distanceFraction.coerceIn(0f, 1f)
                val center = size.center
                drawCircle(containerColor)
                val shapeScale = size.width * RefreshShapeScale
                matrix.reset()
                matrix.scale(shapeScale, shapeScale)
                PullMorph.toPath(progress, path)
                path.transform(matrix)
                path.translate(center - path.getBounds().center)
                rotate(degrees = -progress * 180f, pivot = center) {
                    drawPath(path, indicatorColor)
                }
            }
        }
    }
}
