@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import mxtune.app.theme.Effects
import mxtune.app.theme.pressTarget
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import mxtune.app.theme.motionTween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.chrisbanes.haze.HazeState
import mxtune.app.ui.interfaceSource
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.theme.GradientArea
import mxtune.app.theme.MxTuneTheme
import mxtune.app.theme.themedBackground
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterMorphShape
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.nav.ActiveTrackSettings
import mxtune.app.ui.nav.CapsuleIndicatorRoundingRange
import mxtune.app.ui.nav.CapsuleIndicatorVerticalInsetRange
import mxtune.app.ui.nav.MainTab
import mxtune.app.ui.nav.MaxNavbarBlurDp
import mxtune.app.ui.nav.MiniExpandedHeight
import mxtune.app.ui.nav.MiniPlayerPosition
import mxtune.app.ui.nav.MiniPlayerStyle
import mxtune.app.ui.nav.MxBottomNav
import mxtune.app.ui.nav.MxMiniPlayer
import mxtune.app.ui.nav.NavbarAppearance
import mxtune.app.ui.nav.NavbarLayoutSettings
import mxtune.app.ui.nav.NavbarSelectionMotion
import mxtune.app.ui.nav.NavbarStyle
import mxtune.app.ui.nav.PreviewTrackMotionMillis
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.rememberTickHaptics
import kotlin.math.roundToInt

@Composable
internal fun NavbarStyleSettingsScreen(
    navbarLayout: NavbarLayoutSettings,
    activeTrack: ActiveTrackSettings,
    track: Track?,
    appearance: NavbarAppearance,
    availableWidth: Dp,
    onChange: (NavbarLayoutSettings) -> Unit,
) {
    val style = navbarLayout.style
    val options = navbarLayout.options
    val preview: @Composable () -> Unit = {
        NavbarPositionPreview(activeTrack, track, appearance, navbarLayout, availableWidth, demoTabs = true)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pinned = maxHeight / LocalDensity.current.fontScale >= 530.dp
        Column(Modifier.fillMaxSize()) {
            if (pinned) {
                Box(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)) { preview() }
            }
            SettingsList(Modifier.weight(1f), PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                if (!pinned) {
                    preview()
                    Spacer(Modifier.height(12.dp))
                }
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    NavbarStyle.entries.forEachIndexed { index, option ->
                        NavbarStyleRow(
                            label = stringResource(option.labelRes),
                            selected = style == option,
                            position = when (index) {
                                0 -> ClusterPosition.Top
                                NavbarStyle.entries.lastIndex -> ClusterPosition.Bottom
                                else -> ClusterPosition.Middle
                            },
                            onClick = { onChange(navbarLayout.copy(style = option)) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                NavbarChoices(
                    title = stringResource(R.string.navbar_selection_motion),
                    options = NavbarSelectionMotion.entries,
                    selected = options.motion,
                    label = { stringResource(it.labelRes) },
                ) { onChange(navbarLayout.withOptions(options.copy(motion = it))) }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.animateContentSize(motionTween(300, easing = FastOutSlowInEasing))) {
                    key(style) {
                        SettingsCard(bottomPadding = 8.dp) {
                            NavbarDimensionSlider(R.string.navbar_height, options.heightDp, style.heightRange) {
                                onChange(navbarLayout.withOptions(options.copy(heightDp = it)))
                            }
                            Spacer(Modifier.height(4.dp))
                            NavbarDimensionSlider(
                                style.widthLabelRes,
                                options.width,
                                style.widthRange,
                                percent = style != NavbarStyle.Modern,
                            ) { onChange(navbarLayout.withOptions(options.copy(width = it))) }
                            if (style != NavbarStyle.Capsule) {
                                Spacer(Modifier.height(4.dp))
                                NavbarDimensionSlider(style.spacingLabelRes, options.spacingDp, style.spacingRange) {
                                    onChange(navbarLayout.withOptions(options.copy(spacingDp = it)))
                                }
                            }
                            if (style != NavbarStyle.Docked) {
                                Spacer(Modifier.height(4.dp))
                                NavbarDimensionSlider(R.string.navbar_bottom_spacing, options.bottomDp, style.bottomRange) {
                                    onChange(navbarLayout.withOptions(options.copy(bottomDp = it)))
                                }
                            }
                        }
                        if (style == NavbarStyle.Capsule) {
                            Spacer(Modifier.height(12.dp))
                            SettingHeader(stringResource(R.string.navbar_active_indicator))
                            Spacer(Modifier.height(4.dp))
                            SettingsCard(bottomPadding = 8.dp) {
                                NavbarDimensionSlider(style.spacingLabelRes, options.spacingDp, style.spacingRange) {
                                    onChange(navbarLayout.withOptions(options.copy(spacingDp = it)))
                                }
                                Spacer(Modifier.height(4.dp))
                                NavbarDimensionSlider(
                                    R.string.navbar_indicator_vertical_inset,
                                    options.indicatorVerticalInsetDp,
                                    CapsuleIndicatorVerticalInsetRange,
                                ) { onChange(navbarLayout.withOptions(options.copy(indicatorVerticalInsetDp = it))) }
                                Spacer(Modifier.height(4.dp))
                                NavbarDimensionSlider(
                                    R.string.navbar_indicator_rounding,
                                    options.indicatorRounding,
                                    CapsuleIndicatorRoundingRange,
                                    percent = true,
                                ) { onChange(navbarLayout.withOptions(options.copy(indicatorRounding = it))) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        NavbarReset(options, style.defaults) { onChange(navbarLayout.withOptions(it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavbarStyleRow(label: String, selected: Boolean, position: ClusterPosition, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val rounded by animateFloatAsState(
        if (selected) 1f else if (pressed) 0.3f else 0f,
        motionTween(280, easing = FastOutSlowInEasing),
        label = "navbar-style-row-shape",
    )
    val scale by animateFloatAsState(
        if (pressed) pressTarget(0.985f) else 1f,
        motionTween(if (pressed) 100 else 210, easing = FastOutSlowInEasing),
        label = "navbar-style-row-press",
    )
    val fill by animateColorAsState(
        if (selected) scheme.primary else scheme.surfaceContainerHigh,
        motionTween(220),
        label = "navbar-style-row-fill",
    )
    val textColor by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurface,
        motionTween(180),
        label = "navbar-style-row-label",
    )
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(ClusterMorphShape(position, rounded, outerCorner = 24.dp))
            .themedBackground(fill, if (selected) GradientArea.Accents else GradientArea.Surfaces)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = textColor)
    }
}

@Composable
private fun NavbarDimensionSlider(
    labelRes: Int,
    value: Int,
    range: IntRange,
    percent: Boolean = false,
    onChange: (Int) -> Unit,
) {
    NavbarSlider(
        title = stringResource(labelRes),
        reading = stringResource(if (percent) R.string.font_percent else R.string.player_settings_dp_value, value),
        value = value,
        minimum = range.first,
        maximum = range.last,
        onChange = onChange,
    )
}

@Composable
internal fun ActiveTrackPositionSettings(
    settings: ActiveTrackSettings,
    track: Track?,
    appearance: NavbarAppearance,
    navbarLayout: NavbarLayoutSettings,
    availableWidth: Dp,
    onChange: (ActiveTrackSettings) -> Unit,
) {
    val docked = navbarLayout.style == NavbarStyle.Docked
    val onMove: ((MiniPlayerPosition) -> Unit)? =
        if (docked) null else { position -> onChange(settings.copy(position = position)) }
    val effectivePosition = navbarLayout.effectivePosition(settings.position, settings.style, availableWidth)
    SettingsList {
        NavbarPositionPreview(settings, track, appearance, navbarLayout, availableWidth, onChange = onMove)
        Spacer(Modifier.height(12.dp))
        if (docked) {
            SettingHeader(stringResource(R.string.navbar_track_position), stringResource(R.string.navbar_track_above))
        } else {
            NavbarChoices(
                title = stringResource(R.string.navbar_track_position),
                options = MiniPlayerPosition.entries,
                selected = settings.position,
                label = { stringResource(it.labelRes) },
            ) { onChange(settings.copy(position = it)) }
            if (effectivePosition != settings.position) {
                Text(
                    stringResource(R.string.navbar_track_narrow_position),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        NavbarChoices(
            title = stringResource(R.string.navbar_track_style),
            options = MiniPlayerStyle.entries,
            selected = settings.style,
            label = { stringResource(it.labelRes) },
        ) { onChange(settings.copy(style = it)) }
        Spacer(Modifier.height(12.dp))
        NavbarReset(settings, ActiveTrackSettings(), onChange)
    }
}

@Composable
internal fun <T> NavbarChoices(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onChange: (T) -> Unit,
) {
    SettingHeader(title)
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            ConnectedToggleButton(
                label = label(option),
                selected = selected == option,
                topStartOuter = index == 0,
                bottomStartOuter = index == 0,
                topEndOuter = index == options.lastIndex,
                bottomEndOuter = index == options.lastIndex,
                modifier = Modifier.weight(1f),
                onClick = { onChange(option) },
            )
        }
    }
}

@Composable
internal fun NavbarGlassSettings(
    settings: ActiveTrackSettings,
    track: Track?,
    appearance: NavbarAppearance,
    navbarLayout: NavbarLayoutSettings,
    availableWidth: Dp,
    onChange: (NavbarAppearance) -> Unit,
) {
    val transparency = appearance.transparencyFor(MaterialTheme.colorScheme.surface)
    SettingsList {
        NavbarPositionPreview(settings, track, appearance, navbarLayout, availableWidth)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsCard(bottomPadding = 8.dp, shape = cardClusterShape(top = true, bottom = false)) {
                NavbarSlider(
                    title = stringResource(R.string.navbar_transparency),
                    reading = stringResource(R.string.font_percent, transparency),
                    value = transparency,
                    maximum = 100,
                    onChange = { onChange(appearance.copy(transparency = it)) },
                )
                Spacer(Modifier.height(4.dp))
                NavbarSlider(
                    title = stringResource(R.string.navbar_blur),
                    reading = stringResource(R.string.player_settings_dp_value, appearance.blurDp),
                    value = appearance.blurDp,
                    enabled = Effects.blur.enabled,
                    maximum = MaxNavbarBlurDp,
                    onChange = { onChange(appearance.copy(blurDp = it)) },
                )
                Spacer(Modifier.height(4.dp))
                NavbarSlider(
                    title = stringResource(R.string.navbar_brightness),
                    reading = stringResource(R.string.font_percent, appearance.brightness),
                    value = appearance.brightness,
                    maximum = 100,
                    onChange = { onChange(appearance.copy(brightness = it)) },
                )
            }
            NavbarSwitch(
                title = stringResource(R.string.navbar_shadow),
                checked = appearance.shadow,
                position = ClusterPosition.Middle,
                onChange = { onChange(appearance.copy(shadow = it)) },
            )
            NavbarSwitch(
                title = stringResource(R.string.navbar_outline),
                checked = appearance.outline,
                position = ClusterPosition.Bottom,
                onChange = { onChange(appearance.copy(outline = it)) },
            )
        }
        Spacer(Modifier.height(12.dp))
        NavbarReset(appearance, NavbarAppearance(), onChange)
    }
}

@Composable
internal fun <T : Any> NavbarReset(value: T, defaults: T, onChange: (T) -> Unit) {
    var previous by remember { mutableStateOf<T?>(null) }
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val undo = previous?.takeIf { value == defaults }
    SettingsRow(
        label = stringResource(if (undo == null) R.string.navbar_reset_settings else R.string.player_settings_undo_reset),
        description = null,
        iconRes = R.drawable.ic_undo,
        iconShape = CircleShape,
        position = ClusterPosition.Single,
        shape = RoundedCornerShape(24.dp),
        onClick = when {
            undo != null -> ({
                previous = null
                onChange(undo)
            })
            value != defaults -> ({ showDialog = true })
            else -> null
        },
    )
    if (showDialog) {
        MxDialog(
            title = stringResource(R.string.navbar_reset_title),
            onDismissRequest = { showDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.navbar_reset_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            buttons = {
                MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, { showDialog = false })
                MxDialogButton(stringResource(R.string.player_settings_reset_confirm), DialogButtonPosition.End, {
                    showDialog = false
                    previous = value
                    onChange(defaults)
                })
            },
        )
    }
}

@Composable
internal fun NavbarSlider(
    title: String,
    reading: String,
    value: Int,
    maximum: Int,
    minimum: Int = 0,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    val slider = rememberSliderState(value = value.toFloat(), trackRange = minimum.toFloat()..maximum.toFloat())
    LaunchedEffect(value) {
        if (slider.value != value.toFloat()) slider.value = value.toFloat()
    }
    Column {
        SettingHeader(title, reading, enabled)
        Slider(
            enabled = enabled,
            state = slider,
            onValueChange = { amount ->
                val rounded = amount.roundToInt()
                if (rounded != value) onChange(rounded)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = title },
        )
    }
}

@Composable
private fun NavbarSwitch(title: String, checked: Boolean, position: ClusterPosition, onChange: (Boolean) -> Unit) {
    ClusterRow(
        position = position,
        shape = cardClusterShape(top = false, bottom = position == ClusterPosition.Bottom),
        modifier = Modifier.semantics {
            role = Role.Switch
            toggleableState = ToggleableState(checked)
        },
        onClick = { onChange(!checked) },
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        AccentSwitch(checked = checked, onCheckedChange = onChange, tapOnSwitch = false)
    }
}

@Composable
internal fun NavbarPositionPreview(
    settings: ActiveTrackSettings,
    track: Track?,
    appearance: NavbarAppearance,
    navbarLayout: NavbarLayoutSettings,
    availableWidth: Dp,
    demoTabs: Boolean = false,
    onChange: ((MiniPlayerPosition) -> Unit)? = null,
) {
    val hazeState = remember { HazeState() }
    val currentPosition by rememberUpdatedState(settings.position)
    val changePosition by rememberUpdatedState(onChange)
    val click = rememberClickHaptics()
    val tick = rememberTickHaptics()
    val density = LocalDensity.current
    val topPadding = with(density) { navbarLayout.topPadding.toPx() }
    val bottomPadding = with(density) { navbarLayout.bottomPadding.toPx() }
    val barHeight = navbarLayout.options.heightDp.dp
    val raiseThreshold = with(density) { (barHeight / 2 + 26.dp).toPx() }
    val hysteresis = with(density) { 10.dp.toPx() }
    var previewBounds by remember { mutableStateOf(Rect.Zero) }
    var miniBounds by remember { mutableStateOf(Rect.Zero) }
    var draggedCenter by remember { mutableStateOf(Offset.Zero) }
    var dragPosition by remember { mutableStateOf<MiniPlayerPosition?>(null) }
    val releaseFraction = remember { Animatable(0f) }
    val dragging = dragPosition != null
    LaunchedEffect(dragging) {
        if (dragging) releaseFraction.snapTo(1f)
        else releaseFraction.animateTo(0f, motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing))
    }
    val lift by animateFloatAsState(
        targetValue = if (dragPosition != null) 1.04f else 1f,
        animationSpec = motionTween(PreviewTrackMotionMillis, easing = FastOutSlowInEasing),
        label = "mini-preview-lift",
    )
    val previewPosition = navbarLayout.effectivePosition(dragPosition ?: settings.position, settings.style, availableWidth)
    val previewHeight by animateDpAsState(
        targetValue = maxOf(156.dp, barHeight + MiniExpandedHeight + navbarLayout.topPadding + navbarLayout.bottomPadding + 12.dp),
        animationSpec = motionTween(340, easing = FastOutSlowInEasing),
        label = "navbar-preview-height",
    )
    var selectedDemoTab by remember { mutableStateOf(MainTab.Home) }
    val scheme = MaterialTheme.colorScheme
    val backdrop =
        if (scheme.surface.luminance() < 0.5f) lerp(scheme.surfaceDim, scheme.surfaceContainer, 0.45f)
        else scheme.surfaceDim
    Box(
        Modifier.fillMaxWidth().height(previewHeight)
            .onGloballyPositioned { previewBounds = Rect(it.positionInRoot(), it.size.toSize()) }
            .clip(RoundedCornerShape(28.dp))
            .then(if (demoTabs) Modifier else Modifier.clearAndSetSemantics {}),
    ) {
        Box(
            Modifier.fillMaxSize().interfaceSource(hazeState)
                .themedBackground(backdrop, GradientArea.Background),
        ) {
            val gridColor = lerp(backdrop, scheme.onSurface, 0.25f)
            Spacer(
                Modifier.fillMaxSize().drawWithCache {
                    val spacing = 12.dp.toPx()
                    val grid = Path().apply {
                        for (column in 1..(size.width / spacing).toInt()) {
                            val x = column * spacing
                            moveTo(x, 0f)
                            lineTo(x, size.height)
                        }
                        for (row in 1..(size.height / spacing).toInt()) {
                            val y = row * spacing
                            moveTo(0f, y)
                            lineTo(size.width, y)
                        }
                    }
                    val stroke = Stroke(1.5.dp.toPx())
                    onDrawBehind { drawPath(grid, gridColor, style = stroke) }
                },
            )
        }
        MxBottomNav(
            selected = selectedDemoTab,
            onSelect = { selectedDemoTab = it },
            hazeState = hazeState,
            modifier = Modifier.fillMaxSize(),
            miniPosition = previewPosition,
            miniStyle = settings.style,
            appearance = appearance,
            navbarLayout = navbarLayout,
            preview = true,
            previewTabsInteractive = demoTabs,
            previewReferenceWidth = availableWidth.takeIf { it > 0.dp },
            animatePreviewPosition = onChange != null,
            previewDragCenter = { draggedCenter },
            previewDragFraction = { if (dragging) 1f else releaseFraction.value },
            miniPlayer = { glassShape ->
                MxMiniPlayer(
                    hazeState = hazeState,
                    isPlaying = false,
                    loading = false,
                    progress = 0.42f,
                    art = { TrackArtwork(track, Modifier.fillMaxSize(), iconSize = 12.dp) },
                    onBounds = { miniBounds = it },
                    onCoverBounds = {},
                    onOpen = {},
                    onPlayPause = {},
                    onClose = {},
                    expanded = previewPosition == MiniPlayerPosition.Above,
                    title = track?.title ?: stringResource(R.string.player_settings_sample_track),
                    artist = track?.artist?.takeIf { it.isNotBlank() } ?: stringResource(R.string.artist_unknown),
                    onPrevious = {},
                    onNext = {},
                    preview = true,
                    appearance = appearance,
                    glassShape = glassShape,
                    modifier = if (onChange == null) Modifier.clearAndSetSemantics {} else Modifier
                        .pointerInput(topPadding, bottomPadding, raiseThreshold, hysteresis, click, tick) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggedCenter = miniBounds.center - previewBounds.topLeft - Offset(0f, topPadding)
                                    dragPosition = currentPosition
                                    click()
                                },
                                onDrag = { _, amount ->
                                    val old = dragPosition ?: currentPosition
                                    val width = previewBounds.width
                                    val height = (previewBounds.height - topPadding - bottomPadding).coerceAtLeast(0f)
                                    val center = draggedCenter + amount
                                    draggedCenter = Offset(center.x.coerceIn(0f, width), center.y.coerceIn(0f, height))
                                    val upperBoundary = height - raiseThreshold +
                                        if (old == MiniPlayerPosition.Above) hysteresis else 0f
                                    val fromCenter = draggedCenter.x - width / 2
                                    val target = when {
                                        draggedCenter.y < upperBoundary -> MiniPlayerPosition.Above
                                        fromCenter < -hysteresis -> MiniPlayerPosition.Left
                                        fromCenter > hysteresis -> MiniPlayerPosition.Right
                                        old != MiniPlayerPosition.Above -> old
                                        fromCenter < 0f -> MiniPlayerPosition.Left
                                        else -> MiniPlayerPosition.Right
                                    }
                                    if (target != old) {
                                        dragPosition = target
                                        tick()
                                    }
                                },
                                onDragEnd = {
                                    dragPosition?.let { target ->
                                        if (target != currentPosition) {
                                            changePosition?.invoke(target)
                                            click()
                                        }
                                    }
                                    dragPosition = null
                                },
                                onDragCancel = { dragPosition = null },
                            )
                        }
                        .graphicsLayer {
                            scaleX = lift
                            scaleY = lift
                        },
                )
            },
        )
    }
}

@Preview(widthDp = 360, heightDp = 430)
@Composable
private fun ActiveTrackSettingsPreview() {
    MxTuneTheme {
        var settings by remember { mutableStateOf(ActiveTrackSettings(position = MiniPlayerPosition.Above)) }
        ActiveTrackPositionSettings(settings, null, NavbarAppearance(), NavbarLayoutSettings(), 360.dp) { settings = it }
    }
}
