@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import mxtune.app.theme.pressTarget
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct
import mxtune.app.R
import mxtune.app.theme.ColorTheme
import mxtune.app.theme.CustomAnimationType
import mxtune.app.theme.CustomTheme
import mxtune.app.theme.GradientArea
import mxtune.app.theme.GradientStop
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.MaxGradientStops
import mxtune.app.theme.MinGradientStops
import mxtune.app.theme.ThemeSettings
import mxtune.app.theme.buildCustomThemeColorScheme
import mxtune.app.theme.customThemedBackground
import mxtune.app.theme.defaultGradientStopsFor
import mxtune.app.theme.normalizeCustomTheme
import mxtune.app.theme.themeColorEffect
import mxtune.app.theme.themedBackground
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private val EditorCardGap = 12.dp
private val EditorBottomPadding = 96.dp
private val EditorSwatchSize = 28.dp
private val EditorHexWidth = 96.dp
private val EditorPillHeight = 40.dp
private val EditorSaveHeight = 48.dp
private val GradientBarHeight = 72.dp

@Composable
fun CustomThemeEditor(
    themeId: String?,
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val existing = remember(themeId) { settings.customThemes.firstOrNull { it.id == themeId } }
    val newId = remember(themeId) { UUID.randomUUID().toString() }
    val nextIndex =
        remember(settings.customThemes) {
            val names = settings.customThemes.map { it.name }.toSet()
            var index = 1
            while (names.contains("Моя тема $index")) index++
            index
        }
    val defaultName = stringResource(R.string.custom_theme_default_name, nextIndex)
    val currentDark = scheme.surface.luminance() < 0.5f
    var draft by
        remember(themeId) {
            mutableStateOf(
                existing
                    ?: CustomTheme(
                        id = newId,
                        name = defaultName,
                        dark = currentDark,
                        gradient =
                            mxtune.app.theme.CustomGradient(
                                stops = defaultGradientStopsFor(currentDark),
                            ),
                    ),
            )
        }
    var selectedStop by remember { mutableStateOf(0) }
    var showDelete by remember { mutableStateOf(false) }
    val previewScheme = remember(draft) { buildCustomThemeColorScheme(draft) }
    val editingExisting = existing != null
    val stops = draft.gradient.stops
    val stopIndex = selectedStop.coerceIn(0, stops.lastIndex.coerceAtLeast(0))
    val selectedStopData = stops.getOrNull(stopIndex) ?: GradientStop(0f, 0xFF6750A4.toInt())

    fun updateStop(index: Int, stop: GradientStop) {
        val updated = stops.toMutableList()
        if (index in updated.indices) {
            updated[index] = stop
        }
        draft = draft.copy(gradient = draft.gradient.copy(stops = updated))
    }

    fun updateAreas(area: GradientArea) {
        val areas =
            if (area in draft.gradient.areas) {
                draft.gradient.areas - area
            } else {
                draft.gradient.areas + area
            }
        val animation =
            if (areas.isEmpty() && draft.animation.type == CustomAnimationType.GradientShift) {
                draft.animation.copy(type = CustomAnimationType.HueRotation)
            } else {
                draft.animation
            }
        draft = draft.copy(gradient = draft.gradient.copy(areas = areas), animation = animation)
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        CustomThemePreview(theme = draft, previewScheme = previewScheme)
        Spacer(Modifier.height(EditorCardGap))
        SettingsCard(bottomPadding = 12.dp) {
            SettingHeader(title = stringResource(R.string.custom_theme_name))
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = draft.name,
                onValueChange = { raw -> draft = draft.copy(name = raw.take(40)) },
                singleLine = true,
                textStyle =
                    MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(EditorCardGap))
        SettingsCard(bottomPadding = 12.dp) {
            SettingHeader(title = stringResource(R.string.custom_theme_mode))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val modes =
                    listOf(
                        false to R.string.theme_mode_light,
                        true to R.string.theme_mode_dark,
                    )
                modes.forEachIndexed { index, (darkValue, labelRes) ->
                    ConnectedToggleButton(
                        label = stringResource(labelRes),
                        selected = draft.dark == darkValue,
                        topStartOuter = index == 0,
                        bottomStartOuter = index == 0,
                        topEndOuter = index == modes.lastIndex,
                        bottomEndOuter = index == modes.lastIndex,
                        modifier = Modifier.weight(1f),
                        onClick = { draft = draft.copy(dark = darkValue) },
                    )
                }
            }
        }
        Spacer(Modifier.height(EditorCardGap))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ColorGroupCard(
                title = stringResource(R.string.custom_theme_primary),
                hue = draft.primaryHue,
                chroma = draft.primaryChroma,
                maxChroma = 100f,
                shape = cardClusterShape(top = true, bottom = false),
                onHueChange = { draft = draft.copy(primaryHue = it) },
                onChromaChange = { draft = draft.copy(primaryChroma = it) },
            )
            ColorGroupCard(
                title = stringResource(R.string.custom_theme_secondary),
                hue = draft.secondaryHue,
                chroma = draft.secondaryChroma,
                maxChroma = 100f,
                shape = cardClusterShape(top = false, bottom = false),
                onHueChange = { draft = draft.copy(secondaryHue = it) },
                onChromaChange = { draft = draft.copy(secondaryChroma = it) },
            )
            ColorGroupCard(
                title = stringResource(R.string.custom_theme_tertiary),
                hue = draft.tertiaryHue,
                chroma = draft.tertiaryChroma,
                maxChroma = 100f,
                shape = cardClusterShape(top = false, bottom = false),
                onHueChange = { draft = draft.copy(tertiaryHue = it) },
                onChromaChange = { draft = draft.copy(tertiaryChroma = it) },
            )
            ColorGroupCard(
                title = stringResource(R.string.custom_theme_neutral),
                hue = draft.neutralHue,
                chroma = draft.neutralChroma,
                maxChroma = 40f,
                shape = cardClusterShape(top = false, bottom = true),
                onHueChange = { draft = draft.copy(neutralHue = it) },
                onChromaChange = { draft = draft.copy(neutralChroma = it) },
            )
        }
        Spacer(Modifier.height(EditorCardGap))
        SettingsCard(bottomPadding = 8.dp) {
            EditorSlider(
                label = stringResource(R.string.custom_theme_surface_tone),
                value = draft.surfaceTone,
                range = 0f..1f,
                valueText = stringResource(R.string.color_brightness_value, (draft.surfaceTone * 100f).roundToInt()),
                colors = listOf(Color(0xFF2A2A2A), Color(0xFFE0E0E0)),
                handleColor = MaterialTheme.colorScheme.primary,
                onChange = { draft = draft.copy(surfaceTone = it) },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_contrast),
                value = draft.contrast,
                range = 0f..1f,
                valueText = stringResource(R.string.color_brightness_value, (draft.contrast * 100f).roundToInt()),
                colors =
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.primary,
                    ),
                handleColor = MaterialTheme.colorScheme.primary,
                onChange = { draft = draft.copy(contrast = it) },
            )
        }
        Spacer(Modifier.height(EditorCardGap))
        SettingsCard(bottomPadding = 12.dp) {
            SettingHeader(title = stringResource(R.string.custom_theme_gradient))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val areas =
                    listOf(
                        GradientArea.Background to R.string.custom_theme_gradient_background,
                        GradientArea.Surfaces to R.string.custom_theme_gradient_surfaces,
                        GradientArea.Accents to R.string.custom_theme_gradient_accents,
                    )
                areas.forEachIndexed { index, (area, labelRes) ->
                    ConnectedToggleButton(
                        label = stringResource(labelRes),
                        selected = area in draft.gradient.areas,
                        topStartOuter = index == 0,
                        bottomStartOuter = index == 0,
                        topEndOuter = index == areas.lastIndex,
                        bottomEndOuter = index == areas.lastIndex,
                        modifier = Modifier.weight(1f),
                        onClick = { updateAreas(area) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GradientBarEditor(
                stops = stops,
                selectedIndex = stopIndex,
                onSelect = { selectedStop = it },
                onMove = { index, position ->
                    val stop = stops.getOrNull(index) ?: return@GradientBarEditor
                    updateStop(index, stop.copy(position = position))
                },
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorPillButton(
                    text = stringResource(R.string.custom_theme_gradient_add),
                    iconRes = R.drawable.ic_add,
                    enabled = stops.size < MaxGradientStops,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val (newStops, newIndex) = addGradientStop(stops)
                        draft = draft.copy(gradient = draft.gradient.copy(stops = newStops))
                        selectedStop = newIndex
                    },
                )
                EditorPillButton(
                    text = stringResource(R.string.custom_theme_gradient_delete_stop),
                    iconRes = R.drawable.ic_delete,
                    enabled = stops.size > MinGradientStops,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (stops.size > MinGradientStops) {
                            val updated = stops.toMutableList().also { it.removeAt(stopIndex) }
                            draft = draft.copy(gradient = draft.gradient.copy(stops = updated))
                            selectedStop = stopIndex.coerceAtMost(updated.lastIndex)
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.custom_theme_gradient_stop, stopIndex + 1),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            val stopColor = SelectedStopColor(selectedStopData.colorArgb)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(EditorSwatchSize)
                            .themeColorEffect(LocalThemeColorEffect.current, inverse = true)
                            .clip(CircleShape)
                            .background(stopColor.color),
                )
                Spacer(Modifier.width(8.dp))
                HexField(
                    colorArgb = selectedStopData.colorArgb,
                    onColorChange = { argb ->
                        updateStop(stopIndex, selectedStopData.copy(colorArgb = argb))
                    },
                    modifier = Modifier.width(EditorHexWidth),
                )
            }
            Spacer(Modifier.height(4.dp))
            EditorSlider(
                label = stringResource(R.string.color_hue),
                value = stopColor.hue,
                range = 0f..360f,
                valueText = stringResource(R.string.color_hue_value, stopColor.hue.roundToInt() % 360),
                colors = hueGradient(),
                handleColor = stopColor.color,
                onChange = { hue ->
                    updateStop(
                        stopIndex,
                        selectedStopData.copy(
                            colorArgb =
                                Hct.from(
                                    (((hue % 360f) + 360f) % 360f).toDouble(),
                                    stopColor.chroma.toDouble(),
                                    stopColor.tone.toDouble(),
                                ).toInt(),
                        ),
                    )
                },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_chroma),
                value = stopColor.chroma,
                range = 0f..100f,
                valueText = stringResource(R.string.color_brightness_value, stopColor.chroma.roundToInt()),
                colors =
                    listOf(
                        Color(Hct.from(stopColor.hue.toDouble(), 0.0, stopColor.tone.toDouble()).toInt()),
                        Color(Hct.from(stopColor.hue.toDouble(), 100.0, stopColor.tone.toDouble()).toInt()),
                    ),
                handleColor = stopColor.color,
                onChange = { chroma ->
                    updateStop(
                        stopIndex,
                        selectedStopData.copy(
                            colorArgb =
                                Hct.from(
                                    stopColor.hue.toDouble(),
                                    chroma.toDouble(),
                                    stopColor.tone.toDouble(),
                                ).toInt(),
                        ),
                    )
                },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_tone),
                value = stopColor.tone,
                range = 0f..100f,
                valueText = stringResource(R.string.color_brightness_value, stopColor.tone.roundToInt()),
                colors =
                    listOf(
                        Color(Hct.from(stopColor.hue.toDouble(), stopColor.chroma.toDouble(), 0.0).toInt()),
                        Color(Hct.from(stopColor.hue.toDouble(), stopColor.chroma.toDouble(), 50.0).toInt()),
                        Color(Hct.from(stopColor.hue.toDouble(), stopColor.chroma.toDouble(), 100.0).toInt()),
                    ),
                handleColor = stopColor.color,
                onChange = { tone ->
                    updateStop(
                        stopIndex,
                        selectedStopData.copy(
                            colorArgb =
                                Hct.from(
                                    stopColor.hue.toDouble(),
                                    stopColor.chroma.toDouble(),
                                    tone.toDouble(),
                                ).toInt(),
                        ),
                    )
                },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_gradient_position),
                value = selectedStopData.position,
                range = 0f..1f,
                valueText = stringResource(R.string.color_brightness_value, (selectedStopData.position * 100f).roundToInt()),
                colors =
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.primary,
                    ),
                handleColor = stopColor.color,
                onChange = { raw ->
                    val minPos =
                        if (stopIndex > 0) stops[stopIndex - 1].position + 0.01f else 0f
                    val maxPos =
                        if (stopIndex < stops.lastIndex) stops[stopIndex + 1].position - 0.01f else 1f
                    val clamped = raw.coerceIn(minPos.coerceAtMost(maxPos), maxPos)
                    updateStop(stopIndex, selectedStopData.copy(position = clamped))
                },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_gradient_angle),
                value = draft.gradient.angle,
                range = 0f..360f,
                valueText = stringResource(R.string.color_hue_value, draft.gradient.angle.roundToInt() % 360),
                colors = hueGradient(),
                handleColor = MaterialTheme.colorScheme.primary,
                onChange = { draft = draft.copy(gradient = draft.gradient.copy(angle = it)) },
            )
            EditorSlider(
                label = stringResource(R.string.custom_theme_gradient_strength),
                value = draft.gradient.strength,
                range = 0f..1f,
                valueText = stringResource(R.string.color_brightness_value, (draft.gradient.strength * 100f).roundToInt()),
                colors =
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.primary,
                    ),
                handleColor = MaterialTheme.colorScheme.primary,
                onChange = { draft = draft.copy(gradient = draft.gradient.copy(strength = it)) },
            )
        }
        Spacer(Modifier.height(EditorCardGap))
        SettingsCard(bottomPadding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.custom_theme_animation),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                AccentSwitch(
                    checked = draft.animation.enabled,
                    onCheckedChange = { enabled ->
                        draft = draft.copy(animation = draft.animation.copy(enabled = enabled))
                    },
                )
            }
            if (draft.animation.enabled) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val types =
                        listOf(
                            CustomAnimationType.HueRotation to R.string.custom_theme_anim_rotation,
                            CustomAnimationType.SaturationPulse to R.string.custom_theme_anim_saturation,
                            CustomAnimationType.GradientShift to R.string.custom_theme_anim_gradient,
                        )
                    types.forEachIndexed { index, (type, labelRes) ->
                        val available =
                            type != CustomAnimationType.GradientShift ||
                                draft.gradient.areas.isNotEmpty()
                        ConnectedToggleButton(
                            label = stringResource(labelRes),
                            selected = draft.animation.type == type,
                            enabled = available,
                            topStartOuter = index == 0,
                            bottomStartOuter = index == 0,
                            topEndOuter = index == types.lastIndex,
                            bottomEndOuter = index == types.lastIndex,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                draft =
                                    draft.copy(
                                        animation = draft.animation.copy(type = type),
                                    )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                EditorSlider(
                    label = stringResource(R.string.color_speed),
                    value = draft.animation.speed,
                    range = 0.5f..2f,
                    valueText = stringResource(R.string.color_speed_value, draft.animation.speed),
                    colors =
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        ),
                    handleColor = MaterialTheme.colorScheme.primary,
                    onChange = {
                        draft = draft.copy(animation = draft.animation.copy(speed = it))
                    },
                )
                EditorSlider(
                    label = stringResource(R.string.custom_theme_animation_range),
                    value = draft.animation.range,
                    range = 0f..1f,
                    valueText = stringResource(R.string.color_brightness_value, (draft.animation.range * 100f).roundToInt()),
                    colors =
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.primary,
                        ),
                    handleColor = MaterialTheme.colorScheme.primary,
                    onChange = {
                        draft = draft.copy(animation = draft.animation.copy(range = it))
                    },
                )
            }
        }
        Spacer(Modifier.height(EditorCardGap))
        SaveButton(
            onClick = {
                val normalized =
                    normalizeCustomTheme(
                        draft.copy(name = draft.name.trim().ifBlank { defaultName }),
                    )
                val exists = settings.customThemes.any { it.id == normalized.id }
                val updatedThemes =
                    if (exists) {
                        settings.customThemes.map { theme ->
                            if (theme.id == normalized.id) normalized else theme
                        }
                    } else {
                        settings.customThemes + normalized
                    }
                onSettingsChange(
                    settings.copy(
                        customThemes = updatedThemes,
                        selectedCustomThemeId =
                            if (exists) settings.selectedCustomThemeId else normalized.id,
                        colorTheme =
                            if (exists) settings.colorTheme else ColorTheme.Default,
                        dynamicColor =
                            if (exists) settings.dynamicColor else false,
                    ),
                )
                onClose()
            },
        )
        if (editingExisting) {
            Spacer(Modifier.height(EditorCardGap))
            ClusterRow(
                position = ClusterPosition.Single,
                onClick = { showDelete = true },
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.custom_theme_delete),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(EditorBottomPadding + LocalMiniPlayerBottomSpace.current))
    }

    if (showDelete && editingExisting) {
        MxDialog(
            title = stringResource(R.string.custom_theme_delete_title),
            onDismissRequest = { showDelete = false },
            content = {
                Text(
                    text = stringResource(R.string.custom_theme_delete_message, draft.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            buttons = {
                MxDialogButton(
                    label = stringResource(R.string.action_cancel),
                    position = DialogButtonPosition.Start,
                    onClick = { showDelete = false },
                )
                MxDialogButton(
                    label = stringResource(R.string.playlist_delete),
                    position = DialogButtonPosition.End,
                    onClick = {
                        showDelete = false
                        onSettingsChange(
                            settings.copy(
                                customThemes =
                                    settings.customThemes.filterNot { it.id == draft.id },
                                selectedCustomThemeId =
                                    if (settings.selectedCustomThemeId == draft.id) {
                                        null
                                    } else {
                                        settings.selectedCustomThemeId
                                    },
                            ),
                        )
                        onClose()
                    },
                )
            },
        )
    }
}

@Composable
private fun CustomThemePreview(theme: CustomTheme, previewScheme: androidx.compose.material3.ColorScheme) {
    val effect = LocalThemeColorEffect.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(24.dp))
                .themeColorEffect(effect, inverse = true)
                .customThemedBackground(theme, previewScheme.background, GradientArea.Background)
                .padding(14.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .customThemedBackground(
                        theme,
                        previewScheme.surfaceContainerHigh,
                        GradientArea.Surfaces,
                    )
                    .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.custom_theme_preview_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = previewScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .customThemedBackground(
                                theme,
                                previewScheme.secondaryContainer,
                                GradientArea.Accents,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(previewScheme.primary),
                    )
                }
            }
            Text(
                text = stringResource(R.string.custom_theme_preview_body),
                style = MaterialTheme.typography.bodyMedium,
                color = previewScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .customThemedBackground(
                                theme,
                                previewScheme.primary,
                                GradientArea.Accents,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_preview_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = previewScheme.onPrimary,
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .width(64.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .customThemedBackground(
                                theme,
                                previewScheme.surfaceContainerHighest,
                                GradientArea.Surfaces,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.custom_theme_preview_chip),
                        style = MaterialTheme.typography.labelLarge,
                        color = previewScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorGroupCard(
    title: String,
    hue: Float,
    chroma: Float,
    maxChroma: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onHueChange: (Float) -> Unit,
    onChromaChange: (Float) -> Unit,
) {
    val previewColor =
        remember(hue, chroma) {
            Color(
                Hct.from(
                    (((hue % 360f) + 360f) % 360f).toDouble(),
                    chroma.toDouble().coerceIn(0.0, 100.0),
                    62.0,
                ).toInt(),
            )
        }
    val effect = LocalThemeColorEffect.current
    SettingsCard(bottomPadding = 8.dp, shape = shape) {
        SettingHeader(title = title)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(EditorSwatchSize)
                        .themeColorEffect(effect, inverse = true)
                        .clip(CircleShape)
                        .background(previewColor),
            )
            Spacer(Modifier.width(8.dp))
            HexField(
                colorArgb = previewColor.toArgb(),
                onColorChange = { argb ->
                    val hct = Hct.fromInt(argb)
                    onHueChange(((hct.hue.toFloat() % 360f) + 360f) % 360f)
                    onChromaChange(hct.chroma.toFloat().coerceIn(0f, maxChroma))
                },
                modifier = Modifier.width(EditorHexWidth),
            )
        }
        EditorSlider(
            label = stringResource(R.string.color_hue),
            value = hue,
            range = 0f..360f,
            valueText = stringResource(R.string.color_hue_value, hue.roundToInt() % 360),
            colors = hueGradient(),
            handleColor = previewColor,
            onChange = { onHueChange(((it % 360f) + 360f) % 360f) },
        )
        EditorSlider(
            label = stringResource(R.string.custom_theme_chroma),
            value = (chroma / maxChroma).coerceIn(0f, 1f),
            range = 0f..1f,
            valueText =
                stringResource(
                    R.string.color_brightness_value,
                    (chroma / maxChroma * 100f).roundToInt().coerceIn(0, 100),
                ),
            colors =
                listOf(
                    Color(Hct.from(hue.toDouble(), 0.0, 62.0).toInt()),
                    Color(Hct.from(hue.toDouble(), maxChroma.toDouble(), 62.0).toInt()),
                ),
            handleColor = previewColor,
            onChange = { onChromaChange(it * maxChroma) },
        )
    }
}

@Composable
private fun EditorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    colors: List<Color>,
    handleColor: Color,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    PixelSlider(
        value = value,
        range = range,
        colors = colors,
        handleColor = handleColor,
        label = label,
        onChange = onChange,
    )
}

@Composable
private fun GradientBarEditor(
    stops: List<GradientStop>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onMove: (Int, Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val effect = LocalThemeColorEffect.current
    val currentStops by rememberUpdatedState(stops)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val selectLatest by rememberUpdatedState(onSelect)
    val moveLatest by rememberUpdatedState(onMove)
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(GradientBarHeight)
                .themeColorEffect(effect, inverse = true)
                .pointerInput(Unit) {
                    val padPx = 10.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val stopsNow = currentStops
                        if (stopsNow.isEmpty()) return@awaitEachGesture
                        val available = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val downPos =
                            ((down.position.x - padPx) / available).coerceIn(0f, 1f)
                        val index =
                            stopsNow.indices.minByOrNull {
                                abs(stopsNow[it].position - downPos)
                            } ?: 0
                        selectLatest(index)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val rawPos =
                                ((change.position.x - padPx) / available).coerceIn(0f, 1f)
                            val stopsAtMove = currentStops
                            val safeIndex = index.coerceIn(0, stopsAtMove.lastIndex)
                            val minPos =
                                if (safeIndex > 0) {
                                    stopsAtMove[safeIndex - 1].position + 0.01f
                                } else {
                                    0f
                                }
                            val maxPos =
                                if (safeIndex < stopsAtMove.lastIndex) {
                                    stopsAtMove[safeIndex + 1].position - 0.01f
                                } else {
                                    1f
                                }
                            val clamped = rawPos.coerceIn(minPos.coerceAtMost(maxPos), maxPos)
                            moveLatest(safeIndex, clamped)
                            change.consume()
                        }
                    }
                },
    ) {
        val padPx = 10.dp.toPx()
        val barTop = 8.dp.toPx()
        val barHeight = 36.dp.toPx()
        val handleY = 54.dp.toPx()
        val available = (size.width - padPx * 2f).coerceAtLeast(1f)
        if (stops.size >= MinGradientStops) {
            val colorStops =
                Array(stops.size) { index ->
                    stops[index].position.coerceIn(0f, 1f) to Color(stops[index].colorArgb)
                }
            drawRoundRect(
                brush =
                    Brush.horizontalGradient(
                        colorStops = colorStops,
                        startX = padPx,
                        endX = padPx + available,
                    ),
                topLeft = Offset(padPx, barTop),
                size = Size(available, barHeight),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )
        }
        stops.forEachIndexed { index, stop ->
            val cx = padPx + stop.position.coerceIn(0f, 1f) * available
            val center = Offset(cx, handleY)
            val selected = index == currentSelected
            if (selected) {
                drawCircle(color = scheme.primary, radius = 14.dp.toPx(), center = center)
            }
            drawCircle(
                color = scheme.surfaceContainerHigh,
                radius = if (selected) 12.dp.toPx() else 11.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = Color(stop.colorArgb),
                radius = if (selected) 9.dp.toPx() else 8.dp.toPx(),
                center = center,
            )
        }
    }
}

@Composable
private fun HexField(
    colorArgb: Int,
    onColorChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(argbToHex(colorArgb)) }
    LaunchedEffect(colorArgb, focused) {
        if (!focused) text = argbToHex(colorArgb)
    }
    BasicTextField(
        value = text,
        onValueChange = { raw ->
            val cleaned =
                raw.uppercase().filter { it.isDigit() || it in 'A'..'F' || it == '#' }.take(7)
            val withHash = if (cleaned.startsWith("#")) cleaned else "#$cleaned"
            text = withHash.take(7)
            parseHex(withHash)?.let(onColorChange)
        },
        singleLine = true,
        textStyle =
            MaterialTheme.typography.labelLarge.copy(
                color = scheme.onSurface,
                fontFamily = FontFamily.Monospace,
            ),
        cursorBrush = SolidColor(scheme.primary),
        modifier =
            modifier
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surfaceContainerHighest)
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 10.dp, vertical = 9.dp),
    )
}

@Composable
private fun EditorPillButton(
    text: String,
    iconRes: Int?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed && enabled) pressTarget(0.96f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "editor-pill-press",
        )
    Row(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (enabled) 1f else 0.38f
                }
                .height(EditorPillHeight)
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHighest)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SaveButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.98f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "editor-save-press",
        )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .height(EditorSaveHeight)
                .clip(RoundedCornerShape(24.dp))
                .themedBackground(scheme.primary, GradientArea.Accents)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.action_save),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onPrimary,
        )
    }
}

private class SelectedStopColor(colorArgb: Int) {
    val color: Color = Color(colorArgb)
    private val hct = Hct.fromInt(colorArgb)
    val hue: Float = hct.hue.toFloat()
    val chroma: Float = hct.chroma.toFloat()
    val tone: Float = hct.tone.toFloat()
}

private fun addGradientStop(stops: List<GradientStop>): Pair<List<GradientStop>, Int> {
    val sorted = stops.sortedBy { it.position }
    var bestIndex = 0
    var bestGap = -1f
    for (index in 0 until sorted.lastIndex) {
        val gap = sorted[index + 1].position - sorted[index].position
        if (gap > bestGap) {
            bestGap = gap
            bestIndex = index
        }
    }
    val left = sorted[bestIndex]
    val right = sorted[bestIndex + 1]
    val position = ((left.position + right.position) / 2f).coerceIn(0f, 1f)
    val color = lerp(Color(left.colorArgb), Color(right.colorArgb), 0.5f).toArgb()
    val newStops =
        sorted.toMutableList().apply {
            add(bestIndex + 1, GradientStop(position, color))
        }
    return newStops to (bestIndex + 1)
}

private fun argbToHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

private fun parseHex(text: String): Int? {
    val clean = text.trim().removePrefix("#")
    if (clean.length != 6 || clean.any { it.digitToIntOrNull(16) == null }) return null
    return 0xFF000000.toInt() or clean.toInt(16)
}
