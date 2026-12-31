@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.playlists

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.hypot
import mxtune.app.R
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberClickHaptics

internal fun encodeQr(link: String): BitMatrix? = try {
    QRCodeWriter().encode(
        link, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 4, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
} catch (_: WriterException) {
    null
}

@Composable
internal fun PlaylistQr(matrix: BitMatrix, enabled: Boolean) {
    val description = stringResource(R.string.playlist_share_qr)
    val color = MaterialTheme.colorScheme.onSurface
    val source = remember { MutableInteractionSource() }
    PressHaptics(source)
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressTarget(0.95f) else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "qr-press",
    )
    var expanded by remember(matrix) { mutableStateOf(false) }
    val reveal = remember(matrix) { Animatable(0f) }
    LaunchedEffect(matrix) { reveal.animateTo(1f, motionTween(720, easing = LinearEasing)) }
    Box(
        Modifier.fillMaxSize()
            .clickable(
                interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
                onClickLabel = stringResource(R.string.playlist_share_plain_qr),
            ) { expanded = true }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxWidth(0.71f).aspectRatio(1f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .drawWithCache {
                    val cell = size.width / matrix.width
                    val path = matrix.joinedPath(cell)
                    val modules = matrix.wave(cell)
                    onDrawBehind {
                        val progress = reveal.value
                        if (progress >= 1f) {
                            drawPath(path, color)
                        } else {
                            clipPath(path) {
                                for (module in modules) {
                                    val t = ((progress - module.start) / 0.24f).coerceIn(0f, 1f)
                                    if (t <= 0f) continue
                                    val alpha = t * t * (3f - 2f * t)
                                    val radius = (cell * 0.5f + 0.5f) * alpha
                                    drawRect(
                                        color, Offset(module.x - radius, module.y - radius),
                                        Size(radius * 2, radius * 2), alpha,
                                    )
                                }
                            }
                        }
                    }
                },
        )
    }
    if (expanded && enabled) PlainQr(matrix) { expanded = false }
}

private data class QrModule(val x: Float, val y: Float, val start: Float)

private fun BitMatrix.wave(cell: Float): List<QrModule> {
    val center = (width - 1) / 2f
    val diagonal = hypot(center, center)
    return buildList {
        for (y in 0 until height) for (x in 0 until width) {
            if (!get(x, y)) continue
            val delay = hypot(x - center, y - center) / diagonal * 0.73f + (x * 31 + y * 17) % 13 / 240f
            add(QrModule((x + 0.5f) * cell, (y + 0.5f) * cell, delay))
        }
    }
}

private fun BitMatrix.joinedPath(cell: Float): Path {
    val path = Path()
    val round = CornerRadius(cell * 0.38f)
    val inset = cell * 0.29f
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
        val left = get(x - 1, y)
        val right = get(x + 1, y)
        val up = get(x, y - 1)
        val down = get(x, y + 1)
        val x0 = x * cell
        val y0 = y * cell
        val x1 = (x + 1) * cell
        val y1 = (y + 1) * cell
        if (get(x, y)) {
            path.addRoundRect(
                RoundRect(
                    Rect(x0, y0, x1, y1),
                    if (left || up) CornerRadius.Zero else round,
                    if (right || up) CornerRadius.Zero else round,
                    if (right || down) CornerRadius.Zero else round,
                    if (left || down) CornerRadius.Zero else round,
                ),
            )
        } else {
            if (left && up && get(x - 1, y - 1)) path.corner(x0, y0, inset, inset)
            if (right && up && get(x + 1, y - 1)) path.corner(x1, y0, -inset, inset)
            if (left && down && get(x - 1, y + 1)) path.corner(x0, y1, inset, -inset)
            if (right && down && get(x + 1, y + 1)) path.corner(x1, y1, -inset, -inset)
        }
    }
    return path
}

private fun Path.corner(x: Float, y: Float, dx: Float, dy: Float) {
    moveTo(x, y)
    lineTo(x + dx, y)
    quadraticTo(x, y, x, y + dy)
    close()
}

@Composable
private fun PlainQr(matrix: BitMatrix, onClose: () -> Unit) {
    val click = rememberClickHaptics()
    var visible by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        if (visible) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "qr-expand",
        finishedListener = { if (!visible) onClose() },
    )
    LaunchedEffect(Unit) { visible = true }
    Dialog(onDismissRequest = { visible = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().clickable(
                interactionSource = null, indication = null, onClickLabel = stringResource(R.string.action_close),
            ) { click(); visible = false }.padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val description = stringResource(R.string.playlist_share_qr)
            Canvas(
                Modifier.size(minOf(maxWidth, maxHeight)).graphicsLayer {
                    alpha = progress.coerceIn(0f, 1f)
                    scaleX = 0.65f + 0.35f * progress
                    scaleY = scaleX
                }.background(Color.White).semantics { contentDescription = description },
            ) {
                val cell = (size.minDimension / matrix.width).toInt().coerceAtLeast(1)
                val offset = ((size.minDimension.toInt() - cell * matrix.width) / 2).toFloat()
                val block = Size(cell.toFloat(), cell.toFloat())
                for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                    if (matrix[x, y]) drawRect(Color.Black, Offset(offset + x * cell, offset + y * cell), block)
                }
            }
        }
    }
}
