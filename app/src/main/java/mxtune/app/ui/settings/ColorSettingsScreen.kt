@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import mxtune.app.theme.pressTarget
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import com.materialkolor.hct.Hct
import mxtune.app.R
import mxtune.app.theme.ColorTheme
import mxtune.app.theme.CustomAnimationType
import mxtune.app.theme.CustomTheme
import mxtune.app.theme.GradientArea
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.ThemeMode
import mxtune.app.theme.ThemeSettings
import mxtune.app.theme.accentChroma
import mxtune.app.theme.customThemeSwatchColors
import mxtune.app.theme.themeColorEffect
import mxtune.app.theme.themeSwatchColors
import mxtune.app.theme.themedBackground
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterMorphShape
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import kotlin.math.abs
import kotlin.math.roundToInt

internal val CardCorner = 24.dp
private val CardPadding = 16.dp
private val CardGap = 12.dp
private val SeamGap = 2.dp
private val ListBottomPadding = 96.dp
private val IconPlateSize = 40.dp
private val RowIconSize = 24.dp
private val IconTextGap = 12.dp
private val SliderTrackHeight = 24.dp
private val SliderHandleWidth = 4.dp
private val SliderPressedHandleWidth = 2.dp
private val SliderHandleHeight = 44.dp
private val SliderHandleGap = 6.dp
private val SliderInnerCorner = 2.dp
private val ConnectedButtonHeight = 40.dp
private val ConnectedTouchHeight = 48.dp
private val ConnectedGap = 2.dp
private val BrightnessTolerance = 0.02f
private val StyleSwatchSize = 46.dp
private val StyleSelectedSize = 58.dp
private val InnerCardCorner = 4.dp
private val ClusterOuterCorner = 20.dp
private val ThemeSwatchSize = 40.dp
private val DisabledAlpha = 0.38f

internal data class BrightnessPreset(val value: Float, val labelRes: Int)

internal val BrightnessStyles =
    listOf(
        BrightnessPreset(0f, R.string.color_style_natural),
        BrightnessPreset(0.33f, R.string.color_style_soft),
        BrightnessPreset(0.66f, R.string.color_style_bright),
        BrightnessPreset(1f, R.string.color_style_bold),
    )

private val ThemeEntries =
    listOf(
        ColorTheme.Monochrome,
        ColorTheme.Rainbow,
        ColorTheme.Aurora,
        ColorTheme.Expressive,
        ColorTheme.Fruit,
        ColorTheme.Contrast,
        ColorTheme.Synthwave,
    )

@Composable
fun ColorSettingsScreen(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    onEditCustomTheme: (String?) -> Unit,
) {
    val activeCustomTheme =
        if (!settings.dynamicColor) {
            settings.customThemes.firstOrNull { it.id == settings.selectedCustomThemeId }
        } else {
            null
        }
    val hueEnabled =
        activeCustomTheme == null &&
            when (settings.colorTheme) {
                ColorTheme.Monochrome,
                ColorTheme.Rainbow,
                ColorTheme.Aurora,
                ColorTheme.Synthwave,
                -> false
                else -> true
            }
    val brightnessEnabled =
        activeCustomTheme == null && settings.colorTheme != ColorTheme.Monochrome
    val animatedTheme =
        if (activeCustomTheme == null && !settings.dynamicColor) {
            settings.colorTheme.takeIf {
                it == ColorTheme.Rainbow || it == ColorTheme.Aurora
            }
        } else {
            null
        }
    val animatedCustomTheme =
        activeCustomTheme?.takeIf {
            it.animation.enabled &&
                (it.animation.type != CustomAnimationType.GradientShift ||
                    it.gradient.areas.isNotEmpty())
        }
    val shownMode =
        activeCustomTheme?.let { if (it.dark) ThemeMode.Dark else ThemeMode.Light }
            ?: settings.mode
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
            AccentCard(
                settings = settings,
                onSettingsChange = onSettingsChange,
                enabled = hueEnabled,
                shape = cardClusterShape(top = true, bottom = false),
            )
            BrightnessCard(
                settings = settings,
                onSettingsChange = onSettingsChange,
                enabled = brightnessEnabled,
                shape = cardClusterShape(top = false, bottom = true),
            )
        }
        Spacer(Modifier.height(CardGap))
        SettingsCard(bottomPadding = 12.dp) {
            SettingHeader(title = stringResource(R.string.color_section_theme))
            Spacer(Modifier.height(8.dp))
            ThemeModeGroup(
                mode = shownMode,
                enabled = activeCustomTheme == null,
                onPick = { onSettingsChange(settings.copy(mode = it)) },
            )
        }
        Spacer(Modifier.height(CardGap))
        Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
            SwitchRow(
                label = stringResource(R.string.color_dynamic),
                description = stringResource(R.string.color_dynamic_desc),
                checked = settings.dynamicColor,
                position = ClusterPosition.Top,
                onCheckedChange = { onSettingsChange(settings.copy(dynamicColor = it)) },
            )
            SwitchRow(
                label = stringResource(R.string.color_amoled),
                description = stringResource(R.string.color_amoled_desc),
                checked = settings.amoled,
                position = ClusterPosition.Bottom,
                onCheckedChange = { onSettingsChange(settings.copy(amoled = it)) },
            )
        }
        Spacer(Modifier.height(CardGap))
        ThemePicker(settings = settings, onSettingsChange = onSettingsChange)
        Spacer(Modifier.height(CardGap))
        MyThemesPicker(
            settings = settings,
            onSettingsChange = onSettingsChange,
            onEditCustomTheme = onEditCustomTheme,
        )
        if (animatedTheme != null) {
            Spacer(Modifier.height(CardGap))
            SpeedCard(
                speed =
                    if (animatedTheme == ColorTheme.Rainbow) {
                        settings.rainbowSpeed
                    } else {
                        settings.auroraSpeed
                    },
                onChange = { speed ->
                    onSettingsChange(
                        if (animatedTheme == ColorTheme.Rainbow) {
                            settings.copy(rainbowSpeed = speed)
                        } else {
                            settings.copy(auroraSpeed = speed)
                        },
                    )
                },
            )
        } else if (animatedCustomTheme != null) {
            Spacer(Modifier.height(CardGap))
            SpeedCard(
                speed = animatedCustomTheme.animation.speed,
                onChange = { speed ->
                    onSettingsChange(
                        settings.copy(
                            customThemes =
                                settings.customThemes.map { custom ->
                                    if (custom.id == animatedCustomTheme.id) {
                                        custom.copy(
                                            animation = custom.animation.copy(speed = speed),
                                        )
                                    } else {
                                        custom
                                    }
                                },
                        ),
                    )
                },
            )
        }
        Spacer(Modifier.height(CardGap))
        ClusterRow(
            position = ClusterPosition.Single,
            onClick = {
                onSettingsChange(ThemeSettings(customThemes = settings.customThemes, font = settings.font))
            },
        ) {
            Box(
                modifier =
                    Modifier
                        .size(IconPlateSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_undo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(RowIconSize),
                )
            }
            Spacer(Modifier.width(IconTextGap))
            Text(
                text = stringResource(R.string.color_reset),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(ListBottomPadding + LocalMiniPlayerBottomSpace.current))
    }
}

@Composable
private fun AccentCard(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    enabled: Boolean,
    shape: Shape,
) {
    val scheme = MaterialTheme.colorScheme
    val rainbow = remember { hueGradient() }
    SettingsCard(bottomPadding = 4.dp, shape = shape) {
        SettingHeader(
            title = stringResource(R.string.color_hue),
            value = stringResource(R.string.color_hue_value, settings.accentHue.roundToInt() % 360),
            enabled = enabled,
        )
        PixelSlider(
            value = settings.accentHue,
            range = 0f..360f,
            colors = rainbow,
            handleColor = scheme.primary,
            label = stringResource(R.string.color_hue),
            enabled = enabled,
            onChange = { onSettingsChange(settings.copy(accentHue = it, dynamicColor = false)) },
        )
    }
}

@Composable
private fun BrightnessCard(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    enabled: Boolean,
    shape: Shape,
) {
    val scheme = MaterialTheme.colorScheme
    val gradient = remember(settings.accentHue, settings.colorTheme) {
        brightnessGradient(settings.colorTheme, settings.accentHue)
    }
    val previews =
        remember(settings.accentHue, settings.colorTheme) {
            BrightnessStyles.map { preset ->
                themeSwatchColors(settings.colorTheme, settings.accentHue, preset.value)
            }
        }
    SettingsCard(shape = shape) {
        SettingHeader(
            title = stringResource(R.string.color_section_brightness),
            value =
                stringResource(
                    R.string.color_brightness_value,
                    (settings.accentBrightness * 100f).roundToInt(),
                ),
            enabled = enabled,
        )
        PixelSlider(
            value = settings.accentBrightness,
            range = 0f..1f,
            colors = gradient,
            handleColor = scheme.primary,
            label = stringResource(R.string.color_section_brightness),
            enabled = enabled,
            onChange = {
                onSettingsChange(settings.copy(accentBrightness = it, dynamicColor = false))
            },
        )
        BrightnessPresetRow(settings.accentBrightness, previews, enabled) { brightness ->
            onSettingsChange(settings.copy(accentBrightness = brightness, dynamicColor = false))
        }
    }
}

@Composable
internal fun BrightnessPresetRow(
    brightness: Float,
    swatches: List<List<Color>>,
    enabled: Boolean = true,
    onSelect: (Float) -> Unit,
) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = if (maxWidth / fontScale < 288.dp) 2 else BrightnessStyles.size
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BrightnessStyles.indices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    row.forEach { index ->
                        val preset = BrightnessStyles[index]
                        StylePresetItem(
                            label = stringResource(preset.labelRes),
                            colors = swatches[index],
                            selected = abs(brightness - preset.value) < BrightnessTolerance,
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(preset.value) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    bottomPadding: Dp = CardPadding,
    shape: Shape = RoundedCornerShape(CardCorner),
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .themedBackground(MaterialTheme.colorScheme.surfaceContainerHigh, GradientArea.Surfaces)
                .padding(
                    PaddingValues(
                        start = CardPadding,
                        top = CardPadding,
                        end = CardPadding,
                        bottom = bottomPadding,
                    ),
                ),
    ) {
        content()
    }
}

internal fun cardClusterShape(top: Boolean, bottom: Boolean): Shape =
    RoundedCornerShape(
        topStart = if (top) CardCorner else InnerCardCorner,
        topEnd = if (top) CardCorner else InnerCardCorner,
        bottomStart = if (bottom) CardCorner else InnerCardCorner,
        bottomEnd = if (bottom) CardCorner else InnerCardCorner,
    )

@Composable
internal fun SettingHeader(
    title: String,
    value: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color =
                    if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DisabledAlpha)
                    },
            )
        }
    }
}

@Composable
internal fun PixelSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: List<Color>,
    handleColor: Color,
    label: String,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    val state = rememberSliderState(value = value, trackRange = range)
    LaunchedEffect(value) {
        if (state.value != value) state.value = value
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    PressHaptics(interaction)
    val active = pressed || focused || state.isDragging
    val shownColors = if (enabled) colors else colors.map { it.toGray() }
    val shownHandle = if (enabled) handleColor else handleColor.toGray()
    val handleWidth by
        animateDpAsState(
            targetValue = if (active) SliderPressedHandleWidth else SliderHandleWidth,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "slider-handle-width",
        )
    val handleColorAnimated by
        animateColorAsState(
            targetValue = shownHandle,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "slider-handle-color",
        )
    val sliderColors = SliderDefaults.colors(thumbColor = handleColorAnimated)
    Slider(
        state = state,
        onValueChange = onChange,
        enabled = enabled,
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (enabled) 1f else DisabledAlpha }
                .semantics { contentDescription = label },
        colors = sliderColors,
        interactionSource = interaction,
        thumb = {
            Box(
                modifier =
                    Modifier
                        .width(0.dp)
                        .height(48.dp)
                        .drawBehind {
                            val handleWidthPx = handleWidth.toPx()
                            val handleHeightPx = SliderHandleHeight.toPx()
                            drawRoundRect(
                                color = handleColorAnimated,
                                topLeft =
                                    Offset(
                                        -handleWidthPx / 2f,
                                        (size.height - handleHeightPx) / 2f,
                                    ),
                                size = Size(handleWidthPx, handleHeightPx),
                                cornerRadius = CornerRadius(handleWidthPx / 2f),
                            )
                        },
            )
        },
        track = { sliderState ->
            Canvas(Modifier.fillMaxWidth().height(SliderTrackHeight)) {
                val bleed = 2.dp.toPx()
                val trackLeft = -bleed
                val trackRight = size.width + bleed
                val outer = size.height / 2f
                val inner = SliderInnerCorner.toPx()
                val gapHalf = handleWidth.toPx() / 2f + SliderHandleGap.toPx()
                val centerX = sliderState.coercedValueAsFraction * size.width
                val leftEnd = (centerX - gapHalf).coerceIn(trackLeft, trackRight)
                val rightStart = (centerX + gapHalf).coerceIn(trackLeft, trackRight)
                val brush =
                    Brush.horizontalGradient(
                        colors = shownColors,
                        startX = trackLeft,
                        endX = trackRight,
                    )
                if (leftEnd > trackLeft) {
                    val path =
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    rect = Rect(trackLeft, 0f, leftEnd, size.height),
                                    topLeft = CornerRadius(outer),
                                    bottomLeft = CornerRadius(outer),
                                    topRight = CornerRadius(inner),
                                    bottomRight = CornerRadius(inner),
                                ),
                            )
                        }
                    drawPath(path = path, brush = brush)
                }
                if (rightStart < trackRight) {
                    val path =
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    rect = Rect(rightStart, 0f, trackRight, size.height),
                                    topLeft = CornerRadius(inner),
                                    bottomLeft = CornerRadius(inner),
                                    topRight = CornerRadius(outer),
                                    bottomRight = CornerRadius(outer),
                                ),
                            )
                        }
                    drawPath(path = path, brush = brush)
                }
            }
        },
    )
}

@Composable
private fun StylePresetItem(
    label: String,
    colors: List<Color>,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scheme = MaterialTheme.colorScheme
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.94f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "style-press",
        )
    val labelColor by
        animateColorAsState(
            targetValue = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            animationSpec = motionTween(180),
            label = "style-label",
        )
    val shownColors = if (enabled) colors else colors.map { it.toGray() }
    val brush = remember(shownColors) { Brush.linearGradient(shownColors) }
    val morph by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "style-morph",
        )
    val swatchSize = StyleSwatchSize.value
    val selectedSize = StyleSelectedSize.value
    val ringSize = (swatchSize + (selectedSize - swatchSize) * morph).dp
    val gapSize = (swatchSize + (54f - swatchSize) * morph).dp
    val ringCorner = (swatchSize / 2f + (19f - swatchSize / 2f) * morph).dp
    val gapCorner = (swatchSize / 2f + (17f - swatchSize / 2f) * morph).dp
    val swatchCorner = (swatchSize / 2f + (13f - swatchSize / 2f) * morph).dp
    Column(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (enabled) 1f else DisabledAlpha
                }
                .clip(RoundedCornerShape(16.dp))
                .selectable(
                    selected = selected,
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.height(StyleSelectedSize).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(ringSize)
                        .clip(RoundedCornerShape(ringCorner))
                        .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(gapSize)
                            .clip(RoundedCornerShape(gapCorner))
                            .background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(StyleSwatchSize)
                                .themeColorEffect(LocalThemeColorEffect.current, inverse = true)
                                .clip(RoundedCornerShape(swatchCorner))
                                .background(brush),
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = labelColor,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemePicker(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val previews =
        remember(settings.accentHue, settings.accentBrightness) {
            ThemeEntries.associateWith { theme ->
                themeSwatchColors(theme, settings.accentHue, settings.accentBrightness)
            }
        }
    val bottomCorner by
        animateDpAsState(
            targetValue = if (expanded) InnerCardCorner else ClusterOuterCorner,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "theme-header-corner",
        )
    val headerShape =
        RoundedCornerShape(
            topStart = ClusterOuterCorner,
            topEnd = ClusterOuterCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        )
    val chevronRotation by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "theme-chevron",
        )
    Column {
        ClusterRow(
            position = ClusterPosition.Single,
            shape = headerShape,
            onClick = { expanded = !expanded },
        ) {
            Box(
                modifier =
                    Modifier
                        .size(IconPlateSize)
                        .clip(CircleShape)
                        .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_palette),
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(RowIconSize),
                )
            }
            Spacer(Modifier.width(IconTextGap))
            Text(
                text = stringResource(R.string.color_theme_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .size(RowIconSize)
                        .graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter =
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                ) + fadeIn(),
            exit =
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                ) + fadeOut(),
        ) {
            Column(
                modifier = Modifier.padding(top = SeamGap),
                verticalArrangement = Arrangement.spacedBy(SeamGap),
            ) {
                val customActive =
                    !settings.dynamicColor &&
                        settings.customThemes.any { it.id == settings.selectedCustomThemeId }
                ThemeEntries.forEachIndexed { index, theme ->
                    val selected =
                        !settings.dynamicColor && !customActive && settings.colorTheme == theme
                    ThemeRow(
                        label = stringResource(colorThemeLabelRes(theme)),
                        colors = previews[theme].orEmpty(),
                        selected = selected,
                        position =
                            if (index == ThemeEntries.lastIndex) {
                                ClusterPosition.Bottom
                            } else {
                                ClusterPosition.Middle
                            },
                        onClick = {
                            onSettingsChange(
                                settings.copy(
                                    colorTheme = if (selected) ColorTheme.Default else theme,
                                    dynamicColor = false,
                                    selectedCustomThemeId = null,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MyThemesPicker(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    onEditCustomTheme: (String?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val activeCustomId =
        if (!settings.dynamicColor) settings.selectedCustomThemeId else null
    val bottomCorner by
        animateDpAsState(
            targetValue = if (expanded) InnerCardCorner else ClusterOuterCorner,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "my-themes-header-corner",
        )
    val headerShape =
        RoundedCornerShape(
            topStart = ClusterOuterCorner,
            topEnd = ClusterOuterCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        )
    val chevronRotation by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "my-themes-chevron",
        )
    Column {
        ClusterRow(
            position = ClusterPosition.Single,
            shape = headerShape,
            onClick = { expanded = !expanded },
        ) {
            Box(
                modifier =
                    Modifier
                        .size(IconPlateSize)
                        .clip(CircleShape)
                        .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_colorize),
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(RowIconSize),
                )
            }
            Spacer(Modifier.width(IconTextGap))
            Text(
                text = stringResource(R.string.color_my_themes_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .size(RowIconSize)
                        .graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter =
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                ) + fadeIn(),
            exit =
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                ) + fadeOut(),
        ) {
            Column(
                modifier = Modifier.padding(top = SeamGap),
                verticalArrangement = Arrangement.spacedBy(SeamGap),
            ) {
                settings.customThemes.forEach { custom ->
                    val selected = activeCustomId == custom.id
                    CustomThemeRow(
                        theme = custom,
                        selected = selected,
                        position = ClusterPosition.Middle,
                        onClick = {
                            onSettingsChange(
                                if (selected) {
                                    settings.copy(selectedCustomThemeId = null)
                                } else {
                                    settings.copy(
                                        selectedCustomThemeId = custom.id,
                                        colorTheme = ColorTheme.Default,
                                        dynamicColor = false,
                                    )
                                },
                            )
                        },
                        onEdit = { onEditCustomTheme(custom.id) },
                    )
                }
                ClusterRow(
                    position = ClusterPosition.Bottom,
                    onClick = { onEditCustomTheme(null) },
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(IconPlateSize)
                                .clip(CircleShape)
                                .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(RowIconSize),
                        )
                    }
                    Spacer(Modifier.width(IconTextGap))
                    Text(
                        text = stringResource(R.string.custom_theme_create),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomThemeRow(
    theme: CustomTheme,
    selected: Boolean,
    position: ClusterPosition,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    val shapeProgress by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "custom-theme-row-shape",
        )
    val shape = remember(position, shapeProgress) { ClusterMorphShape(position, shapeProgress) }
    ClusterRow(
        position = position,
        shape = shape,
        containerColor = container,
        onClick = onClick,
    ) {
        ThemeSwatch(
            colors = remember(theme) { customThemeSwatchColors(theme) },
            size = ThemeSwatchSize,
            selected = selected,
        )
        Spacer(Modifier.width(IconTextGap))
        Text(
            text = theme.name,
            style = MaterialTheme.typography.titleMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = stringResource(R.string.custom_theme_edit),
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ThemeRow(
    label: String,
    colors: List<Color>,
    selected: Boolean,
    position: ClusterPosition,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    val shapeProgress by
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "theme-row-shape",
        )
    val shape = remember(position, shapeProgress) { ClusterMorphShape(position, shapeProgress) }
    ClusterRow(
        position = position,
        shape = shape,
        containerColor = container,
        onClick = onClick,
    ) {
        ThemeSwatch(colors = colors, size = ThemeSwatchSize, selected = selected)
        Spacer(Modifier.width(IconTextGap))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun ThemeSwatch(colors: List<Color>, size: Dp, selected: Boolean) {
    val brush = remember(colors) { Brush.linearGradient(colors) }
    val corner by animateDpAsState(
        targetValue = if (selected) InnerCardCorner else size / 2f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "theme-swatch-shape",
    )
    Box(
        modifier =
            Modifier
                .size(size)
                .themeColorEffect(LocalThemeColorEffect.current, inverse = true)
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                .background(brush),
    )
}

@Composable
private fun SpeedCard(
    speed: Float,
    onChange: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors =
        listOf(
            scheme.primary.copy(alpha = 0.35f),
            scheme.primary,
            scheme.tertiary,
        )
    SettingsCard(bottomPadding = 4.dp) {
        SettingHeader(
            title = stringResource(R.string.color_speed),
            value = stringResource(R.string.color_speed_value, speed),
        )
        PixelSlider(
            value = speed,
            range = 0.5f..2f,
            colors = colors,
            handleColor = scheme.primary,
            label = stringResource(R.string.color_speed),
            onChange = onChange,
        )
    }
}

private fun colorThemeLabelRes(theme: ColorTheme): Int =
    when (theme) {
        ColorTheme.Default -> R.string.color_theme_default
        ColorTheme.Monochrome -> R.string.color_theme_monochrome
        ColorTheme.Rainbow -> R.string.color_theme_rainbow
        ColorTheme.Aurora -> R.string.color_theme_aurora
        ColorTheme.Expressive -> R.string.color_theme_expressive
        ColorTheme.Fruit -> R.string.color_theme_fruit
        ColorTheme.Contrast -> R.string.color_theme_contrast
        ColorTheme.Synthwave -> R.string.color_theme_synthwave
    }

@Composable
private fun ThemeModeGroup(
    mode: ThemeMode,
    enabled: Boolean,
    onPick: (ThemeMode) -> Unit,
) {
    val modes =
        listOf(
            ThemeMode.System to stringResource(R.string.theme_mode_system),
            ThemeMode.Light to stringResource(R.string.theme_mode_light),
            ThemeMode.Dark to stringResource(R.string.theme_mode_dark),
        )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ConnectedGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        modes.forEachIndexed { index, (value, label) ->
            val first = index == 0
            val last = index == modes.lastIndex
            ConnectedToggleButton(
                label = label,
                selected = mode == value,
                enabled = enabled,
                topStartOuter = first,
                bottomStartOuter = first,
                topEndOuter = last,
                bottomEndOuter = last,
                modifier = Modifier.weight(1f),
                onClick = { onPick(value) },
            )
        }
    }
}

@Composable
internal fun ConnectedToggleButton(
    label: String,
    selected: Boolean,
    topStartOuter: Boolean,
    bottomStartOuter: Boolean,
    topEndOuter: Boolean,
    bottomEndOuter: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    innerCorner: Dp = 8.dp,
    icon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scheme = MaterialTheme.colorScheme
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.96f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "connected-button-press",
        )
    val innerTarget = if (pressed) 4.dp else innerCorner
    val topStartCorner by
        animateDpAsState(
            targetValue = if (selected || topStartOuter) 20.dp else innerTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "connected-button-top-start",
        )
    val bottomStartCorner by
        animateDpAsState(
            targetValue = if (selected || bottomStartOuter) 20.dp else innerTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "connected-button-bottom-start",
        )
    val topEndCorner by
        animateDpAsState(
            targetValue = if (selected || topEndOuter) 20.dp else innerTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "connected-button-top-end",
        )
    val bottomEndCorner by
        animateDpAsState(
            targetValue = if (selected || bottomEndOuter) 20.dp else innerTarget,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "connected-button-bottom-end",
        )
    val shape =
        RoundedCornerShape(
            topStart = topStartCorner,
            bottomStart = bottomStartCorner,
            topEnd = topEndCorner,
            bottomEnd = bottomEndCorner,
        )
    val container by
        animateColorAsState(
            targetValue = if (selected) scheme.primary else scheme.surfaceContainerHighest,
            animationSpec = motionTween(180),
            label = "connected-button-container",
        )
    val content by
        animateColorAsState(
            targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            animationSpec = motionTween(180),
            label = "connected-button-content",
        )
    Box(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (enabled) 1f else 0.6f
                }
                .height(ConnectedTouchHeight)
                .then(if (icon != null) Modifier.semantics { contentDescription = label } else Modifier)
                .selectable(
                    selected = selected,
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(ConnectedButtonHeight)
                    .clip(shape)
                    .then(
                        if (selected) {
                            Modifier.themedBackground(container, GradientArea.Accents)
                        } else {
                            Modifier.background(container)
                        },
                    )
                    .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                icon(content)
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    position: ClusterPosition,
    onCheckedChange: (Boolean) -> Unit,
) {
    ClusterRow(position = position, onClick = { onCheckedChange(!checked) }) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        AccentSwitch(checked = checked, onCheckedChange = onCheckedChange, tapOnSwitch = false)
    }
}

internal fun hueGradient(): List<Color> =
    (0..12).map { index -> Color(Hct.from(index * 30.0, 85.0, 65.0).toInt()) }

private fun Color.toGray(): Color {
    val luminance = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    return Color(luminance, luminance, luminance, alpha)
}

private fun brightnessGradient(theme: ColorTheme, hue: Float): List<Color> {
    val shownHue =
        when (theme) {
            ColorTheme.Rainbow -> 300.0
            ColorTheme.Aurora -> 150.0
            ColorTheme.Synthwave -> 330.0
            else -> hue.toDouble()
        }
    return listOf(0f, 0.33f, 0.66f, 1f).map { value ->
        Color(Hct.from(shownHue, accentChroma(value), 68.0 - 12.0 * value).toInt())
    }
}


