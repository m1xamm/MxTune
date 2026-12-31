package mxtune.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import mxtune.app.theme.motionTween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceGlass
import kotlinx.coroutines.withTimeoutOrNull
import mxtune.app.R
import mxtune.app.player.PlayerController
import mxtune.app.player.SpeedTarget
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val SpeedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f)
private val MenuToggleHeight = 48.dp
private val SliderStripHeight = 64.dp
private val SliderStripCorner = 20.dp
private val SliderStripPadding = 12.dp
private val SliderTrackHeight = 40.dp
private val SliderTrackOuterCorner = 12.dp
private val SliderTrackInnerCorner = 2.dp
private val SliderGap = 8.dp
private val SliderHandleWidth = 4.dp
private val SliderHandleHeight = 52.dp
private val SliderHandleGap = 6.dp
private val SliderRise = 12.dp
private val PillPressedCorner = 8.dp
private val PillCorner = 20.dp
private val PillDragStep = 10.dp
private val MenuHeight: Dp =
    GlassMenuPadding * 2 +
        GlassMenuRowHeight * SpeedPresets.size +
        GlassMenuSeam * (SpeedPresets.size - 1) +
        GlassMenuGap +
        MenuToggleHeight

private fun speedNumber(speed: Float): String {
    val hundredths = (speed.coerceIn(PlayerController.SpeedMin, PlayerController.SpeedMax) * 100f).roundToInt()
    val whole = hundredths / 100
    val fraction = hundredths % 100
    return when {
        fraction == 0 -> whole.toString()
        fraction % 10 == 0 -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
}

@Composable
internal fun PlayerSpeedControl(
    player: SpeedTarget,
    clamped: Float,
    anchorLeftPx: Float,
    anchorBottomPx: Float,
    pillWidthPx: Float,
    pillHeightPx: Float,
    chromeAlpha: Float,
    dark: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    var pillPressed by remember { mutableStateOf(false) }
    val morph by
        animateFloatAsState(
            targetValue = if (menuOpen) 1f else 0f,
            animationSpec = motionTween(durationMillis = GlassMenuMorphDurationMs, easing = GlassMenuSwoopEasing),
            label = "speed-menu-morph",
        )
    val pillPressedCorner by
        animateDpAsState(
            targetValue = if (pillPressed) PillPressedCorner else PillCorner,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                ),
            label = "speed-pill-corner",
        )
    val pillBackground by
        animateColorAsState(
            targetValue = scheme.onSurface.copy(alpha = if (pillPressed) 0.16f else 0.1f),
            animationSpec = motionTween(160),
            label = "speed-pill-background",
        )
    val clickHaptic = rememberClickHaptics()
    val tickHaptic = rememberTickHaptics()
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    LaunchedEffect(clamped < 0.999f) {
        if (clamped < 0.999f) menuOpen = false
    }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    val speedLabel = stringResource(R.string.speed_value, speedNumber(player.speed))
    val pillDescription = stringResource(R.string.speed_pill_description, speedLabel)
    val menuWidthPx = with(density) { GlassMenuWidth.toPx() }
    val menuHeightPx = with(density) { MenuHeight.toPx() }
    val menuCornerPx = with(density) { GlassMenuCorner.toPx() }
    val pillCornerPx = with(density) { pillPressedCorner.toPx() }
    val glassBackground = scheme.surface.copy(alpha = GlassMenuGlassAlpha)
    val background = if (morph > 0f) lerpColor(pillBackground, glassBackground, morph) else pillBackground
    val panelWidthPx = lerp(pillWidthPx, menuWidthPx, morph)
    val panelHeightPx = lerp(pillHeightPx, menuHeightPx, morph)
    val panelTopPx = anchorBottomPx - panelHeightPx
    val cornerPx =
        if (morph > 0f) {
            with(density) { lerp(PillCorner.value, GlassMenuCorner.value, morph).dp.toPx() }
        } else {
            pillCornerPx
        }
    val shape = RoundedCornerShape(with(density) { cornerPx.toDp() })
    val isPill = !menuOpen && morph <= 0.001f
    val contentAlpha = ((morph - 0.75f) / 0.25f).coerceIn(0f, 1f)
    val pillLabelAlpha = ((0.75f - morph) / 0.4f).coerceIn(0f, 1f)
    val pillWidthDp = with(density) { pillWidthPx.toDp() }
    val pillHeightDp = with(density) { pillHeightPx.toDp() }
    val sliderWidthPx = lerp(pillWidthPx, menuWidthPx, morph)
    val sliderHeightPx = with(density) { SliderStripHeight.toPx() }
    val sliderGapPx = with(density) { SliderGap.toPx() }
    val sliderTopPx = panelTopPx - sliderGapPx - sliderHeightPx
    val sliderAlpha = ((morph - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val sliderRisePx = (1f - morph) * with(density) { SliderRise.toPx() }

    Box(modifier.fillMaxSize().alpha(chromeAlpha)) {
        if (morph > 0.001f || menuOpen) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = (if (dark) GlassMenuScrimDark else GlassMenuScrimLight) * morph,
                            ),
                        )
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            enabled = menuOpen,
                            onClick = { menuOpen = false },
                        ),
            )
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(anchorLeftPx.roundToInt(), panelTopPx.roundToInt()) }
                    .size(with(density) { panelWidthPx.toDp() }, with(density) { panelHeightPx.toDp() })
                    .clip(shape)
                    .then(
                        if (morph > 0.001f) {
                            Modifier.interfaceGlass(hazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(background)
                    .then(
                        if (isPill) {
                            Modifier
                                .speedPillGesture(
                                    player = player,
                                    onPressedChange = { pillPressed = it },
                                    clickHaptic = clickHaptic,
                                    tickHaptic = tickHaptic,
                                    onOpen = { menuOpen = true },
                                )
                                .semantics {
                                    role = Role.Button
                                    contentDescription = pillDescription
                                    onClick {
                                        menuOpen = true
                                        true
                                    }
                                }
                        } else {
                            Modifier.clickable(
                                interactionSource = panelInteraction,
                                indication = null,
                                onClick = {},
                            )
                        },
                    ),
        ) {
            if (pillLabelAlpha > 0f) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .size(pillWidthDp, pillHeightDp)
                            .alpha(pillLabelAlpha),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (contentAlpha > 0f) {
                Box(Modifier.fillMaxSize().alpha(contentAlpha)) {
                    SpeedMenuContent(player = player)
                }
            }
        }
        if (morph > 0.001f) {
            Box(
                modifier =
                    Modifier
                        .offset {
                            IntOffset(
                                anchorLeftPx.roundToInt(),
                                (sliderTopPx + sliderRisePx).roundToInt(),
                            )
                        }
                        .size(with(density) { sliderWidthPx.toDp() }, SliderStripHeight)
                        .alpha(sliderAlpha)
                        .clip(RoundedCornerShape(SliderStripCorner))
                        .interfaceGlass(hazeState)
                        .background(glassBackground),
            ) {
                SpeedSlider(
                    player = player,
                    enabled = menuOpen,
                    clickHaptic = clickHaptic,
                    tickHaptic = tickHaptic,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun Modifier.speedPillGesture(
    player: SpeedTarget,
    onPressedChange: (Boolean) -> Unit,
    clickHaptic: () -> Unit,
    tickHaptic: () -> Unit,
    onOpen: () -> Unit,
): Modifier =
    pointerInput(player) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            onPressedChange(true)
            val pointerId = down.id
            val startSpeed = player.speed
            var released = false
            var moved = false
            val timedOut =
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            released = true
                            change.consume()
                            break
                        }
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            change.consume()
                            break
                        }
                    }
                } == null
            if (timedOut) {
                clickHaptic()
                var lastSteps = 0
                val stepPx = PillDragStep.toPx()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    val steps = ((change.position.x - down.position.x) / stepPx).roundToInt()
                    if (steps != lastSteps) {
                        lastSteps = steps
                        val previous = player.speed
                        player.changeSpeed(startSpeed + steps * PlayerController.SpeedStep)
                        if (player.speed != previous) tickHaptic()
                    }
                    change.consume()
                }
            } else if (released && !moved) {
                clickHaptic()
                onOpen()
            }
            onPressedChange(false)
        }
    }

@Composable
private fun SpeedMenuContent(player: SpeedTarget) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = GlassMenuPadding, vertical = GlassMenuPadding),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(GlassMenuSeam),
        ) {
            SpeedPresets.forEachIndexed { index, preset ->
                SpeedPresetRow(
                    label = stringResource(R.string.speed_value, speedNumber(preset)),
                    selected = abs(player.speed - preset) < 0.001f,
                    first = index == 0,
                    last = index == SpeedPresets.lastIndex,
                    onClick = { player.changeSpeed(preset) },
                )
            }
        }
        Spacer(Modifier.height(GlassMenuGap))
        SpeedToneRow(
            checked = player.changeTone,
            onCheckedChange = player::updateChangeTone,
            modifier = Modifier.fillMaxWidth().height(MenuToggleHeight),
        )
    }
}

@Composable
private fun SpeedSlider(
    player: SpeedTarget,
    enabled: Boolean,
    clickHaptic: () -> Unit,
    tickHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val speed = player.speed
    var pressed by remember { mutableStateOf(false) }
    val handleWidth by
        animateDpAsState(
            targetValue = if (pressed) 2.dp else SliderHandleWidth,
            animationSpec =
                motionSpring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 900f,
                ),
            label = "speed-slider-handle",
        )
    val fraction =
        ((speed - PlayerController.SpeedMin) / (PlayerController.SpeedMax - PlayerController.SpeedMin))
            .coerceIn(0f, 1f)
    val valueText = stringResource(R.string.speed_value, speedNumber(speed))
    val valueStyle =
        MaterialTheme.typography.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
    val textMeasurer = rememberTextMeasurer()
    val valueLayout =
        remember(valueText, valueStyle, textMeasurer) {
            textMeasurer.measure(
                text = AnnotatedString(valueText),
                style = valueStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    Box(modifier) {
        val trackModifier =
            if (enabled) {
                Modifier.pointerInput(player) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        pressed = true
                        clickHaptic()
                        val padPx = SliderStripPadding.toPx()
                        val handleHalfPx = SliderHandleWidth.toPx() / 2f
                        var lastValue = player.speed
                        fun applyX(x: Float) {
                            val trackWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val span = (trackWidth - handleHalfPx * 2f).coerceAtLeast(1f)
                            val nextFraction = ((x - padPx - handleHalfPx) / span).coerceIn(0f, 1f)
                            player.changeSpeed(
                                PlayerController.SpeedMin +
                                    nextFraction * (PlayerController.SpeedMax - PlayerController.SpeedMin),
                            )
                            if (player.speed != lastValue) {
                                lastValue = player.speed
                                tickHaptic()
                            }
                        }
                        try {
                            applyX(down.position.x)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                applyX(change.position.x)
                                change.consume()
                            }
                        } finally {
                            pressed = false
                        }
                    }
                }
            } else {
                Modifier
            }
        Canvas(Modifier.fillMaxSize().then(trackModifier)) {
            val trackHeight = SliderTrackHeight.toPx()
            val outerCorner = SliderTrackOuterCorner.toPx()
            val innerCorner = SliderTrackInnerCorner.toPx()
            val restHandleWidth = SliderHandleWidth.toPx()
            val drawnHandleWidth = handleWidth.toPx()
            val handleHeight = SliderHandleHeight.toPx()
            val handleGap = SliderHandleGap.toPx()
            val pad = SliderStripPadding.toPx()
            val trackLeft = pad
            val trackRight = size.width - pad
            val trackWidth = (trackRight - trackLeft).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackTop = centerY - trackHeight / 2f
            val trackBottom = centerY + trackHeight / 2f
            val thumbCenter =
                trackLeft + restHandleWidth / 2f + (trackWidth - restHandleWidth) * fraction
            val activeEnd = thumbCenter - drawnHandleWidth / 2f - handleGap
            val inactiveStart = thumbCenter + drawnHandleWidth / 2f + handleGap
            if (inactiveStart < trackRight - outerCorner) {
                val inactivePath =
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = inactiveStart,
                                top = trackTop,
                                right = trackRight,
                                bottom = trackBottom,
                                topLeftCornerRadius = CornerRadius(innerCorner),
                                topRightCornerRadius = CornerRadius(outerCorner),
                                bottomRightCornerRadius = CornerRadius(outerCorner),
                                bottomLeftCornerRadius = CornerRadius(innerCorner),
                            ),
                        )
                    }
                drawPath(inactivePath, scheme.secondaryContainer)
            }
            if (activeEnd > trackLeft) {
                val activePath =
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = trackLeft,
                                top = trackTop,
                                right = activeEnd,
                                bottom = trackBottom,
                                topLeftCornerRadius = CornerRadius(outerCorner),
                                topRightCornerRadius = CornerRadius(innerCorner),
                                bottomRightCornerRadius = CornerRadius(innerCorner),
                                bottomLeftCornerRadius = CornerRadius(outerCorner),
                            ),
                        )
                    }
                drawPath(activePath, scheme.primary)
            }
            val textOffset =
                Offset(
                    pad + 16.dp.toPx(),
                    (size.height - valueLayout.size.height) / 2f,
                )
            val thumbLeft = thumbCenter - drawnHandleWidth / 2f
            val thumbRight = thumbCenter + drawnHandleWidth / 2f
            clipRect(0f, 0f, activeEnd.coerceAtLeast(0f), size.height) {
                drawText(valueLayout, color = scheme.onPrimary, topLeft = textOffset)
            }
            clipRect(activeEnd.coerceAtLeast(0f), 0f, thumbLeft.coerceAtMost(size.width), size.height) {
                drawText(valueLayout, color = scheme.onSecondaryContainer, topLeft = textOffset)
            }
            clipRect(thumbRight.coerceAtLeast(0f), 0f, size.width, size.height) {
                drawText(valueLayout, color = scheme.onSecondaryContainer, topLeft = textOffset)
            }
            drawRoundRect(
                color = scheme.primary,
                topLeft = Offset(thumbLeft, centerY - handleHeight / 2f),
                size = Size(drawnHandleWidth, handleHeight),
                cornerRadius = CornerRadius(drawnHandleWidth / 2f),
            )
        }
    }
}

@Composable
private fun SpeedPresetRow(
    label: String,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    GlassMenuRow(
        label = label,
        selected = selected,
        first = first,
        last = last,
        onClick = onClick,
        trailingRes = if (selected) R.drawable.ic_check else null,
    )
}

@Composable
private fun SpeedToneRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    PressHaptics(interactionSource)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(GlassMenuOuterCorner))
                .background(glassMenuRowColor().copy(alpha = 0.6f))
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.speed_change_tone),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AccentSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.padding(start = 4.dp),
            tapOnSwitch = false,
            surroundColor = glassMenuRowColor(),
        )
    }
}
