package mxtune.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.theme.DefaultFontTypography
import mxtune.app.theme.FontPreset
import mxtune.app.theme.FontSettings
import mxtune.app.theme.ImportedFontStore
import mxtune.app.theme.family
import mxtune.app.ui.ClusterMorphShape
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import kotlin.math.roundToInt

@Composable
internal fun FontSettingsScreen(settings: FontSettings, onChange: (FontSettings) -> Unit) {
    val previewTypography = MaterialTheme.typography
    val context = LocalContext.current
    val store = remember(context) { ImportedFontStore(context) }
    val scope = rememberCoroutineScope()
    val latestSettings by rememberUpdatedState(settings)
    val updateSettings by rememberUpdatedState(onChange)
    var importing by remember { mutableStateOf(false) }
    var importFailed by rememberSaveable { mutableStateOf(false) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importing) {
            importing = true
            importFailed = false
            scope.launch {
                val previous = latestSettings.imported
                val imported = withContext(Dispatchers.IO) {
                    runCatching { store.importFont(uri, previous) }.getOrNull()
                }
                importing = false
                importFailed = imported == null
                if (imported != null) {
                    updateSettings(latestSettings.copy(preset = FontPreset.Imported, imported = imported))
                }
            }
        }
    }
    val defaults = FontSettings(imported = settings.imported)

    MaterialTheme(typography = DefaultFontTypography) {
        BoxWithConstraints {
            val pinPreview = maxHeight >= 520.dp && LocalDensity.current.fontScale <= 1.5f
            Column {
                if (pinPreview) {
                    FontPreview(previewTypography, Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
                }
                val viewport = if (pinPreview) {
                    Modifier
                        .padding(start = 16.dp, top = 12.dp, end = 16.dp)
                        .clip(cardClusterShape(top = true, bottom = false))
                } else {
                    Modifier
                }
                val padding = if (pinPreview) PaddingValues(bottom = 16.dp)
                else PaddingValues(horizontal = 16.dp, vertical = 16.dp)
                SettingsList(Modifier.weight(1f).then(viewport), contentPadding = padding) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!pinPreview) FontPreview(previewTypography)
                        FontChoices(
                            settings = settings,
                            importing = importing,
                            onChange = onChange,
                            onImport = { fontPicker.launch(arrayOf("*/*")) },
                            onRemove = {
                                importFailed = false
                                val nextPreset = if (settings.preset == FontPreset.Imported) defaults.preset else settings.preset
                                onChange(settings.copy(preset = nextPreset, imported = null))
                                settings.imported?.let { font ->
                                    scope.launch(Dispatchers.IO) { store.file(font).delete() }
                                }
                            },
                        )
                        if (importFailed) {
                            Text(
                                text = stringResource(R.string.font_import_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp).semantics {
                                    liveRegion = LiveRegionMode.Polite
                                },
                            )
                        }
                        FontAdjustments(settings, onChange)
                        SettingsRow(
                            label = stringResource(R.string.font_reset),
                            description = null,
                            iconRes = R.drawable.ic_undo,
                            iconShape = CircleShape,
                            position = ClusterPosition.Single,
                            shape = cardClusterShape(top = true, bottom = true),
                            onClick = if (settings != defaults && !importing) ({
                                importFailed = false
                                onChange(defaults)
                            }) else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FontChoices(
    settings: FontSettings,
    importing: Boolean,
    onChange: (FontSettings) -> Unit,
    onImport: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            FontPreset.entries.forEach { preset ->
                val label = when (preset) {
                    FontPreset.Nunito -> stringResource(R.string.font_preset_nunito)
                    FontPreset.Regular -> stringResource(R.string.font_preset_regular)
                    FontPreset.Serif -> stringResource(R.string.font_preset_serif)
                    FontPreset.Monospace -> stringResource(R.string.font_preset_monospace)
                    FontPreset.Imported -> settings.imported?.name
                    FontPreset.System -> stringResource(R.string.font_preset_system)
                }
                if (label != null) {
                    FontChoice(
                        preset = preset,
                        label = label,
                        selected = settings.preset == preset,
                        onRemove = onRemove.takeIf { preset == FontPreset.Imported && !importing },
                        onClick = { onChange(settings.copy(preset = preset)) },
                    )
                }
            }
        }
        ClusterRow(
            position = ClusterPosition.Single,
            shape = cardClusterShape(top = true, bottom = true),
            onClick = onImport.takeUnless { importing },
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(
                        if (settings.imported == null) R.string.font_import else R.string.font_replace,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.font_import_formats),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (importing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun FontPreview(typography: Typography, modifier: Modifier = Modifier) {
    Column(modifier) {
        SettingsCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.font_preview),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.font_preview_title),
                    style = typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.font_preview_body),
                    style = typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FontChoice(
    preset: FontPreset,
    label: String,
    selected: Boolean,
    onRemove: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val position = when (preset) {
        FontPreset.Nunito -> ClusterPosition.Top
        FontPreset.System -> ClusterPosition.Bottom
        else -> ClusterPosition.Middle
    }
    val shapeProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "font-choice-shape",
    )
    val shape = remember(position, shapeProgress) {
        ClusterMorphShape(position, shapeProgress, outerCorner = CardCorner)
    }
    ClusterRow(
        position = position,
        shape = shape,
        modifier = Modifier.semantics {
            role = Role.RadioButton
            this.selected = selected
        },
        onClick = onClick,
        containerColor = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = preset.family(null),
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.font_remove),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FontAdjustments(settings: FontSettings, onChange: (FontSettings) -> Unit) {
    SettingsCard(bottomPadding = 4.dp) {
        FontSlider(
            title = stringResource(R.string.font_size),
            reading = stringResource(R.string.font_percent, settings.sizePercent),
            value = settings.sizePercent,
            range = FontSettings.SizeRange,
            onChange = { onChange(settings.copy(sizePercent = it)) },
        )
        FontSlider(
            title = stringResource(R.string.font_weight),
            reading = if (settings.weightOffset == 0) stringResource(R.string.font_weight_default)
            else stringResource(R.string.font_weight_value, settings.weightOffset),
            value = settings.weightOffset,
            range = FontSettings.WeightRange,
            steps = 3,
            onChange = { onChange(settings.copy(weightOffset = it)) },
        )
        FontSlider(
            title = stringResource(R.string.font_letter_spacing),
            reading = stringResource(R.string.font_percent, settings.letterSpacingPercent),
            value = settings.letterSpacingPercent,
            range = FontSettings.LetterSpacingRange,
            onChange = { onChange(settings.copy(letterSpacingPercent = it)) },
        )
        FontSlider(
            title = stringResource(R.string.font_line_height),
            reading = stringResource(R.string.font_percent, settings.lineHeightPercent),
            value = settings.lineHeightPercent,
            range = FontSettings.LineHeightRange,
            onChange = { onChange(settings.copy(lineHeightPercent = it)) },
        )
    }
}

@Composable
private fun FontSlider(
    title: String,
    reading: String,
    value: Int,
    range: IntRange,
    steps: Int = 0,
    onChange: (Int) -> Unit,
) {
    val slider = rememberSliderState(
        value = value.toFloat(),
        trackRange = range.first.toFloat()..range.last.toFloat(),
        steps = steps,
    )
    LaunchedEffect(value) {
        if (slider.value.roundToInt() != value) slider.value = value.toFloat()
    }
    SettingHeader(title, reading)
    Slider(
        state = slider,
        onValueChange = { onChange(it.roundToInt()) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = title },
    )
}
