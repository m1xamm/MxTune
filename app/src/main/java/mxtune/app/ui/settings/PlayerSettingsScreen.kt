@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.data.LyricLine
import mxtune.app.data.Track
import mxtune.app.player.PlayerColorSource
import mxtune.app.player.PlayerSettings
import mxtune.app.player.ProgressAppearance
import mxtune.app.player.ProgressThumb
import mxtune.app.player.ProgressTrack
import mxtune.app.theme.buildCoverColorScheme
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.drawProgressThumb
import mxtune.app.ui.home.ActiveTrackSegment
import mxtune.app.ui.player.PlayerLyricsSample
import mxtune.app.ui.player.PlayerPaletteTheme
import mxtune.app.ui.player.playerHueSeed
import mxtune.app.ui.player.rememberPlayerThemeScheme
import mxtune.app.ui.player.rememberPlayerTintScheme
import mxtune.app.ui.player.rememberTrackAccent
import mxtune.app.ui.player.withPlayerBrightness
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val PreviewCorner = 28.dp
private val PreviewSeed = Color(0xFF00866F)
private const val PreviewDurationMs = 192_000L
private const val PreviewStartMs = 84_000L

private enum class ProgressPanel(val labelRes: Int) {
    Track(R.string.player_settings_track_section),
    Thumb(R.string.player_settings_thumb_section),
}

@Composable
internal fun PlayerSettingsMenu(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    onNavigate: (SettingsPage) -> Unit,
    onChange: (PlayerSettings) -> Unit,
) {
    val defaults = remember { PlayerSettings() }
    var previousSettings by remember { mutableStateOf<PlayerSettings?>(null) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val undoSettings = previousSettings?.takeIf { settings == defaults }
    val source = playerColorLabel(settings.colorSource)
    val brightness = if (settings.followThemeBrightness) source else stringResource(
        R.string.player_settings_summary,
        source,
        percent(settings.brightness),
    )
    PlayerSettingsList {
        PlayerAppearancePreview(settings, themeBrightness, track)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsRow(
                label = stringResource(SettingsPage.PlayerColor.labelRes),
                description = brightness,
                iconRes = R.drawable.ic_palette,
                iconShape = CircleShape,
                position = ClusterPosition.Top,
                onClick = { onNavigate(SettingsPage.PlayerColor) },
                shape = RoundedCornerShape(topStart = PreviewCorner, topEnd = PreviewCorner, bottomStart = 4.dp, bottomEnd = 4.dp),
                showChevron = true,
            )
            SettingsRow(
                label = stringResource(SettingsPage.PlayerProgress.labelRes),
                description = stringResource(
                    R.string.player_settings_summary,
                    if (settings.progress.showThumb) thumbLabel(settings.progress.thumb) else stringResource(R.string.player_settings_thumb_hidden),
                    trackLabel(settings.progress.track),
                ),
                iconRes = R.drawable.ic_drag_handle,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.PlayerProgress) },
                showChevron = true,
            )
            SettingsRow(
                label = stringResource(SettingsPage.PlayerLyrics.labelRes),
                description = stringResource(
                    R.string.player_settings_summary,
                    lyricsAlignmentLabel(settings.lyrics.centered),
                    stringResource(R.string.player_settings_sp_value, settings.lyrics.fontSizeSp),
                ),
                iconRes = R.drawable.ic_format_quote,
                iconShape = CircleShape,
                position = ClusterPosition.Bottom,
                onClick = { onNavigate(SettingsPage.PlayerLyrics) },
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = PreviewCorner, bottomEnd = PreviewCorner),
                showChevron = true,
            )
        }
        Spacer(Modifier.height(12.dp))
        SettingsRow(
            label = stringResource(if (undoSettings == null) R.string.player_settings_reset else R.string.player_settings_undo_reset),
            description = null,
            iconRes = R.drawable.ic_undo,
            iconShape = CircleShape,
            position = ClusterPosition.Single,
            shape = RoundedCornerShape(24.dp),
            onClick = when {
                undoSettings != null -> ({
                    previousSettings = null
                    onChange(undoSettings)
                })
                settings != defaults -> ({ showResetDialog = true })
                else -> null
            },
        )
    }
    if (showResetDialog) {
        MxDialog(
            title = stringResource(R.string.player_settings_reset_title),
            onDismissRequest = { showResetDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.player_settings_reset_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            buttons = {
                MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, { showResetDialog = false })
                MxDialogButton(stringResource(R.string.player_settings_reset_confirm), DialogButtonPosition.End, {
                    showResetDialog = false
                    previousSettings = settings
                    onChange(defaults)
                })
            },
        )
    }
}

@Composable
internal fun PlayerColorSettings(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    onChange: (PlayerSettings) -> Unit,
) {
    val followLabel = stringResource(R.string.player_settings_theme)
    val manualLabel = stringResource(R.string.player_settings_custom)
    val brightnessLabel = stringResource(R.string.color_section_brightness)
    val scheme = MaterialTheme.colorScheme
    val trackSeed = rememberTrackAccent(track)
    val coverSeed = if (track == null) PreviewSeed else trackSeed
    val customSeed = remember(settings.hue) { playerHueSeed(settings.hue) }
    val brightness = if (settings.followThemeBrightness) themeBrightness else settings.brightness
    val cover = rememberPlayerTintScheme(coverSeed, brightness)
    val custom = rememberPlayerTintScheme(customSeed, brightness)
    val themeScheme = rememberPlayerThemeScheme(settings)
    val sourcePalette = when (settings.colorSource) {
        PlayerColorSource.Cover -> cover
        PlayerColorSource.Theme -> null
        PlayerColorSource.Custom -> custom
    }
    val playerScheme = sourcePalette ?: themeScheme
    PlayerSettingsList(preview = { PlayerAppearancePreview(settings, playerScheme, sourcePalette != null, track) }) {
        SettingHeader(stringResource(R.string.player_settings_color))
        Spacer(Modifier.height(8.dp))
        PlayerTiles(
            options = PlayerColorSource.entries,
            current = settings.colorSource,
            label = { playerColorLabel(it) },
            graphic = { source, _ ->
                val palette = when (source) {
                    PlayerColorSource.Cover -> cover ?: themeScheme
                    PlayerColorSource.Theme -> themeScheme
                    PlayerColorSource.Custom -> custom ?: themeScheme
                }
                PlayerSwatches(listOf(palette.primary, palette.primaryContainer, palette.secondaryContainer))
            },
            onChoose = { onChange(settings.copy(colorSource = it)) },
        )
        if (settings.colorSource == PlayerColorSource.Custom) {
            Spacer(Modifier.height(12.dp))
            PlayerHueControls(settings.hue) { onChange(settings.copy(hue = it)) }
        }
        Spacer(Modifier.height(16.dp))
        SettingHeader(brightnessLabel, if (settings.followThemeBrightness) null else percent(settings.brightness))
        PlayerChoices(
            options = listOf(true, false),
            current = settings.followThemeBrightness,
            label = { if (it) followLabel else manualLabel },
            onChoose = { selected ->
                onChange(settings.copy(followThemeBrightness = selected))
            },
        )
        if (!settings.followThemeBrightness) {
            val seed = when (settings.colorSource) {
                PlayerColorSource.Cover -> coverSeed
                PlayerColorSource.Theme -> null
                PlayerColorSource.Custom -> customSeed
            }
            val dark = scheme.surface.luminance() < 0.5f
            val presets = remember(seed, scheme, dark) {
                BrightnessStyles.map { preset ->
                    seed?.let { buildCoverColorScheme(it, preset.value, dark) } ?: scheme.withPlayerBrightness(preset.value)
                }
            }
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                PixelSlider(
                    value = settings.brightness,
                    range = 0f..1f,
                    colors = presets.map { it.primary },
                    handleColor = playerScheme.primary,
                    label = brightnessLabel,
                    onChange = { onChange(settings.copy(brightness = it)) },
                )
                Spacer(Modifier.height(8.dp))
                BrightnessPresetRow(settings.brightness, presets.map { listOf(it.primary, it.primaryContainer, it.secondaryContainer) }) {
                    onChange(settings.copy(brightness = it))
                }
            }
        }
    }
}

@Composable
private fun PlayerHueControls(hue: Float, onHue: (Float) -> Unit) {
    SettingHeader(stringResource(R.string.color_hue), stringResource(R.string.color_hue_value, hue.roundToInt()))
    val colors = remember { hueGradient() }
    PixelSlider(
        value = hue,
        range = 0f..359f,
        colors = colors,
        handleColor = playerHueSeed(hue),
        label = stringResource(R.string.color_hue),
        onChange = { onHue(it.roundToInt().toFloat()) },
    )
}

@Composable
internal fun PlayerSettingsList(
    preview: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val pinPreview = preview != null && maxHeight / LocalDensity.current.fontScale >= 530.dp
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
            if (pinPreview) {
                Box(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)) { preview?.invoke() }
            }
            val viewport = if (pinPreview) {
                Modifier
                    .padding(start = 16.dp, top = 12.dp, end = 16.dp)
                    .clip(cardClusterShape(top = true, bottom = false))
            } else {
                Modifier
            }
            val padding = if (pinPreview) PaddingValues(top = 12.dp, bottom = 16.dp)
            else PaddingValues(horizontal = 16.dp, vertical = 16.dp)
            SettingsList(Modifier.weight(1f).then(viewport), contentPadding = padding) {
                if (preview != null && !pinPreview) {
                    preview()
                    Spacer(Modifier.height(16.dp))
                }
                content()
            }
        }
    }
}

@Composable
private fun PlayerAppearancePreview(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    animateInitially: Boolean = false,
) {
    val palette = rememberPlayerTintScheme(track, settings, themeBrightness, PreviewSeed)
    val scheme = palette ?: rememberPlayerThemeScheme(settings)
    PlayerAppearancePreview(settings, scheme, palette != null, track, animateInitially)
}

@Composable
private fun PlayerAppearancePreview(
    settings: PlayerSettings,
    scheme: ColorScheme,
    tinted: Boolean,
    track: Track?,
    animateInitially: Boolean = false,
) {
    var playing by rememberSaveable { mutableStateOf(animateInitially) }
    var position by rememberSaveable { mutableLongStateOf(PreviewStartMs) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(250L)
            position = (position + 250L) % PreviewDurationMs
        }
    }
    PlayerPaletteTheme(scheme = scheme, tinted = tinted) {
        ActiveTrackSegment(
            track = track,
            isPlaying = playing,
            positionMs = position,
            durationMs = PreviewDurationMs,
            onToggle = { playing = !playing },
            onPrevious = null,
            onNext = null,
            onSeek = { position = (it * PreviewDurationMs).toLong() },
            level = { 0.55f },
            progressAppearance = settings.progress,
            sampleTitle = stringResource(R.string.player_settings_sample_track),
        )
    }
}

@Composable
private fun PlayerSwatches(colors: List<Color>) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        colors.forEach { color ->
            Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}

@Composable
internal fun PlayerProgressSettings(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    onChange: (PlayerSettings) -> Unit,
) {
    val progress = settings.progress
    val update: (ProgressAppearance) -> Unit = { onChange(settings.copy(progress = it)) }
    var panel by rememberSaveable { mutableStateOf(ProgressPanel.Track) }
    PlayerSettingsList(preview = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerAppearancePreview(settings, themeBrightness, track, animateInitially = true)
            PlayerChoices(
                options = ProgressPanel.entries,
                current = panel,
                label = { stringResource(it.labelRes) },
                onChoose = { panel = it },
            )
        }
    }) {
        when (panel) {
            ProgressPanel.Track -> ProgressTrackControls(progress, update)
            ProgressPanel.Thumb -> ProgressThumbControls(progress, update)
        }
    }
}

@Composable
private fun ProgressTrackControls(progress: ProgressAppearance, update: (ProgressAppearance) -> Unit) {
    PlayerTiles(
        options = ProgressTrack.entries,
        current = progress.track,
        label = { trackLabel(it) },
        graphic = { track, tint ->
            Canvas(Modifier.size(width = 40.dp, height = 20.dp)) {
                val mid = center.y
                val width = 3.dp.toPx()
                when (track) {
                    ProgressTrack.Wave -> drawPath(
                        path = Path().apply {
                            moveTo(0f, mid)
                            cubicTo(size.width / 6, 0f, size.width / 3, size.height, size.width / 2, mid)
                            cubicTo(size.width * 2 / 3, 0f, size.width * 5 / 6, size.height, size.width, mid)
                        },
                        color = tint,
                        style = Stroke(width = width, cap = StrokeCap.Round),
                    )
                    ProgressTrack.Flat -> drawLine(tint, Offset(0f, mid), Offset(size.width, mid), width, StrokeCap.Round)
                    ProgressTrack.Segmented -> {
                        val step = size.width / 3
                        repeat(3) { index ->
                            val start = step * index
                            drawLine(tint, Offset(start, mid), Offset(start + step * 0.62f, mid), width, StrokeCap.Round)
                        }
                    }
                }
            }
        },
        onChoose = { update(progress.copy(track = it)) },
    )
    Spacer(Modifier.height(12.dp))
    PlayerControls {
        PlayerSlider(
            title = stringResource(R.string.player_settings_track_thickness),
            reading = dpValue(progress.thicknessDp),
            value = progress.thicknessDp.toFloat(),
            range = 2f..8f,
            onChange = { update(progress.copy(thicknessDp = it.roundToInt())) },
        )
        if (progress.track == ProgressTrack.Wave) {
            PlayerSlider(
                title = stringResource(R.string.player_settings_wave),
                reading = percent(progress.waveStrength),
                value = progress.waveStrength,
                range = 0.05f..2f,
                onChange = { update(progress.copy(waveStrength = it)) },
            )
            PlayerSlider(
                title = stringResource(R.string.player_settings_wavelength),
                reading = dpValue(progress.wavelengthDp),
                value = progress.wavelengthDp.toFloat(),
                range = 12f..48f,
                onChange = { update(progress.copy(wavelengthDp = it.roundToInt())) },
            )
        }
    }
}

@Composable
private fun ProgressThumbControls(progress: ProgressAppearance, update: (ProgressAppearance) -> Unit) {
    Column {
        PlayerSettingToggle(
            title = stringResource(R.string.player_settings_show_thumb),
            checked = progress.showThumb,
            onToggle = { update(progress.copy(showThumb = it)) },
        )
        if (progress.showThumb) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth / LocalDensity.current.fontScale < 312.dp) 2 else 3
                PlayerTiles(
                    options = ProgressThumb.entries,
                    columns = columns,
                    current = progress.thumb,
                    label = { thumbLabel(it) },
                    graphic = { thumb, tint ->
                        Canvas(Modifier.size(20.dp)) {
                            drawProgressThumb(thumb, SolidColor(tint), center, customThumb = progress.customThumb)
                        }
                    },
                    onChoose = { update(progress.copy(thumb = it)) },
                )
            }
            if (progress.thumb == ProgressThumb.Custom) {
                Spacer(Modifier.height(12.dp))
                CustomThumbControls(progress, update)
            }
        }
    }
}

@Composable
private fun CustomThumbControls(progress: ProgressAppearance, update: (ProgressAppearance) -> Unit) {
    val thumb = progress.customThumb
    PlayerControls {
        PlayerSlider(
            title = stringResource(R.string.player_settings_thumb_width),
            reading = dpValue(thumb.widthDp),
            value = thumb.widthDp.toFloat(),
            range = 3f..20f,
            onChange = { update(progress.copy(customThumb = thumb.copy(widthDp = it.roundToInt()))) },
        )
        PlayerSlider(
            title = stringResource(R.string.player_settings_thumb_height),
            reading = dpValue(thumb.heightDp),
            value = thumb.heightDp.toFloat(),
            range = 6f..20f,
            onChange = { update(progress.copy(customThumb = thumb.copy(heightDp = it.roundToInt()))) },
        )
        PlayerSlider(
            title = stringResource(R.string.player_settings_thumb_corner),
            reading = percent(thumb.cornerPercent / 100f),
            value = thumb.cornerPercent.toFloat(),
            range = 0f..100f,
            onChange = { update(progress.copy(customThumb = thumb.copy(cornerPercent = it.roundToInt()))) },
        )
    }
}

@Composable
internal fun PlayerLyricsSettings(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    onChange: (PlayerSettings) -> Unit,
) {
    val appearance = settings.lyrics
    val lines = listOf(
        LyricLine(0L, stringResource(R.string.player_settings_lyrics_sample_first)),
        LyricLine(3000L, stringResource(R.string.player_settings_lyrics_sample_second)),
        LyricLine(6000L, stringResource(R.string.player_settings_lyrics_sample_third)),
    )
    PlayerSettingsList(preview = {
        InPlayerPalette(settings, themeBrightness, track) {
            PlayerLyricsSample(
                lines = lines,
                appearance = appearance,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(192.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            )
        }
    }) {
        SettingHeader(stringResource(R.string.player_settings_lyrics_align))
        Spacer(Modifier.height(8.dp))
        PlayerTiles(
            options = listOf(false, true),
            current = appearance.centered,
            label = { lyricsAlignmentLabel(it) },
            graphic = { centered, tint ->
                Canvas(Modifier.size(width = 32.dp, height = 20.dp)) {
                    listOf(1f, 0.6f, 0.82f).forEachIndexed { index, width ->
                        val lineWidth = size.width * width
                        val left = if (centered) (size.width - lineWidth) / 2f else 0f
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(left, (2 + index * 7).dp.toPx()),
                            size = Size(lineWidth, 2.dp.toPx()),
                            cornerRadius = CornerRadius(1.dp.toPx()),
                        )
                    }
                }
            },
            onChoose = { onChange(settings.copy(lyrics = appearance.copy(centered = it))) },
        )
        Spacer(Modifier.height(12.dp))
        PlayerControls {
            PlayerSlider(
                title = stringResource(R.string.player_settings_lyrics_font_size),
                reading = stringResource(R.string.player_settings_sp_value, appearance.fontSizeSp),
                value = appearance.fontSizeSp.toFloat(),
                range = 16f..34f,
                onChange = { onChange(settings.copy(lyrics = appearance.copy(fontSizeSp = it.roundToInt()))) },
            )
            PlayerSlider(
                title = stringResource(R.string.player_settings_lyrics_spacing),
                reading = percent(appearance.spacingPercent / 100f),
                value = appearance.spacingPercent.toFloat(),
                range = 80f..150f,
                onChange = { onChange(settings.copy(lyrics = appearance.copy(spacingPercent = it.roundToInt()))) },
            )
        }
    }
}

@Composable
private fun InPlayerPalette(
    settings: PlayerSettings,
    themeBrightness: Float,
    track: Track?,
    content: @Composable () -> Unit,
) {
    val palette = rememberPlayerTintScheme(track, settings, themeBrightness, PreviewSeed)
    PlayerPaletteTheme(scheme = palette ?: rememberPlayerThemeScheme(settings), tinted = palette != null, content = content)
}

@Composable
private fun PlayerSettingToggle(title: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        AccentSwitch(
            checked = checked,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = title },
            surroundColor = MaterialTheme.colorScheme.surfaceContainer,
        )
    }
}

@Composable
private fun PlayerControls(content: @Composable ColumnScope.() -> Unit) {
    SettingsCard(bottomPadding = 8.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
private fun PlayerSlider(
    title: String,
    reading: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val slider = rememberSliderState(value = value.coerceIn(range), trackRange = range)
    LaunchedEffect(value) {
        if (slider.value != value) slider.value = value.coerceIn(range)
    }
    Column {
        SettingHeader(title, reading)
        Slider(
            state = slider,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = title },
        )
    }
}

@Composable
private fun <T> PlayerChoices(
    options: List<T>,
    current: T,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            ConnectedToggleButton(
                label = label(option),
                selected = current == option,
                topStartOuter = index == 0,
                bottomStartOuter = index == 0,
                topEndOuter = index == options.lastIndex,
                bottomEndOuter = index == options.lastIndex,
                modifier = Modifier.weight(1f),
                innerCorner = 4.dp,
                onClick = { onChoose(option) },
            )
        }
    }
}

@Composable
internal fun <T> PlayerTiles(
    options: List<T>,
    current: T?,
    label: @Composable (T) -> String,
    graphic: @Composable (T, Color) -> Unit,
    columns: Int = options.size,
    onChoose: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rows = options.chunked(columns)
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEachIndexed { index, option ->
                    val selected = current == option
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    PressHaptics(interaction)
                    val joint by animateDpAsState(
                        targetValue = if (selected) 20.dp else if (pressed) 12.dp else 4.dp,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "player-option-corner",
                    )
                    val outer = if (pressed) 18.dp else 24.dp
                    val shape = RoundedCornerShape(
                        topStart = if (rowIndex == 0 && index == 0) outer else joint,
                        topEnd = if (rowIndex == 0 && index == row.lastIndex) outer else joint,
                        bottomStart = if (rowIndex == rows.lastIndex && index == 0) outer else joint,
                        bottomEnd = if (rowIndex == rows.lastIndex && index == row.lastIndex) outer else joint,
                    )
                    val container by animateColorAsState(
                        targetValue = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "player-option-container",
                    )
                    val foreground = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(container)
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { onChoose(option) },
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
                            graphic(option, foreground)
                        }
                        Text(
                            text = label(option),
                            textAlign = TextAlign.Center,
                            color = foreground,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun percent(value: Float): String = stringResource(R.string.color_brightness_value, (value * 100f).roundToInt())

@Composable
private fun dpValue(value: Int): String = stringResource(R.string.player_settings_dp_value, value)

@Composable
private fun trackLabel(track: ProgressTrack): String = stringResource(
    when (track) {
        ProgressTrack.Wave -> R.string.player_settings_track_wave
        ProgressTrack.Flat -> R.string.player_settings_track_flat
        ProgressTrack.Segmented -> R.string.player_settings_track_segments
    },
)

@Composable
private fun playerColorLabel(source: PlayerColorSource): String = stringResource(
    when (source) {
        PlayerColorSource.Cover -> R.string.player_settings_cover
        PlayerColorSource.Theme -> R.string.player_settings_theme
        PlayerColorSource.Custom -> R.string.player_settings_custom_color
    },
)

@Composable
private fun lyricsAlignmentLabel(centered: Boolean): String =
    stringResource(if (centered) R.string.player_settings_lyrics_center else R.string.player_settings_lyrics_start)

@Composable
private fun thumbLabel(thumb: ProgressThumb): String = stringResource(
    when (thumb) {
        ProgressThumb.Bar -> R.string.player_settings_thumb_bar
        ProgressThumb.Circle -> R.string.player_settings_thumb_circle
        ProgressThumb.Square -> R.string.player_settings_thumb_square
        ProgressThumb.Diamond -> R.string.player_settings_thumb_diamond
        ProgressThumb.Triangle -> R.string.player_settings_thumb_triangle
        ProgressThumb.Custom -> R.string.player_settings_thumb_custom
    },
)
