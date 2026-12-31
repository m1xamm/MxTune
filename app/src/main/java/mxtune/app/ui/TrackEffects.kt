package mxtune.app.ui

import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import mxtune.app.theme.Effects
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun Modifier.coverParallax(): Modifier {
    val effect = Effects.details.parallax
    if (!effect.enabled || !Effects.motion.enabled) return this
    var position by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { bounds ->
        val height = bounds.findRootCoordinates().size.height.coerceAtLeast(1)
        position = ((bounds.positionInRoot().y * 2f + bounds.size.height) / height - 1f).coerceIn(-1f, 1f)
    }.graphicsLayer {
        val zoom = effect.strength * 0.0028f
        scaleX = 1f + zoom
        scaleY = scaleX
        translationY = -position * zoom * size.height / 2f
    }
}

private class MotionBlur(
    val scope: CoroutineScope,
    val density: Float,
    val strength: Int,
    val horizontal: Boolean,
) : NestedScrollConnection {
    private var lastPosition = Float.NaN
    private var distance = 0f
    private var active = false
    private var radius by mutableIntStateOf(0)
    private val filters = mutableMapOf<Int, RenderEffect>()

    fun filter(): RenderEffect? {
        val r = radius
        if (r == 0 || Build.VERSION.SDK_INT < 31) return null
        return filters.getOrPut(r) {
            val x = if (horizontal) r.toFloat() else 0.01f
            val y = if (horizontal) 0.01f else r.toFloat()
            android.graphics.RenderEffect.createBlurEffect(x, y, Shader.TileMode.CLAMP).asComposeRenderEffect()
        }
    }

    fun moveTo(position: Float) {
        if (lastPosition.isFinite()) move(position - lastPosition)
        lastPosition = position
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        move(consumed.y)
        return Offset.Zero
    }

    private fun move(delta: Float) {
        if (delta == 0f) return
        distance += delta
        if (active) return
        active = true
        scope.launch {
            var previous = 0L
            do {
                withFrameNanos { now ->
                    val elapsed = if (previous == 0L) 16.67f else ((now - previous) / 1_000_000f).coerceAtLeast(1f)
                    previous = now
                    val speed = abs(distance) / density / elapsed
                    distance = 0f
                    val amount = ((speed - 0.25f) * 4f).coerceIn(0f, 10f)
                    val target = (amount * density * strength / 100f).roundToInt()
                    radius = maxOf(target, radius / 2)
                }
            } while (radius != 0 || distance != 0f)
            active = false
        }
    }
}

@Composable
internal fun Modifier.movingBlur(horizontal: Boolean = false, offset: Float? = null): Modifier {
    val effect = Effects.details.motionBlur
    if (!effect.enabled || Build.VERSION.SDK_INT < 31 || !Effects.motion.enabled) return this
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val motion = remember(effect, density, horizontal) { MotionBlur(scope, density, effect.strength, horizontal) }
    val measured = when {
        offset != null -> {
            SideEffect { motion.moveTo(offset) }
            this
        }
        horizontal -> onGloballyPositioned { motion.moveTo(it.positionInRoot().x) }
        else -> nestedScroll(motion)
    }
    return measured.graphicsLayer { renderEffect = motion.filter() }
}
