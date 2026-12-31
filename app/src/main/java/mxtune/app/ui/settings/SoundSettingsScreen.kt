@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mxtune.app.R
import mxtune.app.player.EqualizerCurve
import mxtune.app.player.SoundPreferences
import mxtune.app.theme.pressTarget
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.rememberClickHaptics

private val factoryPresets = listOf(
    R.string.eq_flat to EqualizerCurve(),
    R.string.eq_deep to EqualizerCurve(listOf(10, 9, 6, 2, 0, -1, -2, 0, 1, 0)),
    R.string.eq_voice to EqualizerCurve(listOf(-6, -5, -3, 0, 3, 6, 7, 4, 0, -2)),
    R.string.eq_bright to EqualizerCurve(listOf(-3, -2, -1, 0, 0, 1, 3, 5, 7, 8)),
    R.string.eq_rock to EqualizerCurve(listOf(6, 5, 2, -2, -4, -1, 3, 6, 5, 3)),
    R.string.eq_electronic to EqualizerCurve(listOf(8, 6, 0, -3, 0, 4, 1, -1, 5, 7)),
)

@Composable
internal fun SoundSettingsScreen() {
    val prefs = SoundPreferences.get(LocalContext.current)
    val click = rememberClickHaptics()
    val settings by prefs.state.collectAsStateWithLifecycle()
    var saving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val presets = settings.presets.toList() + factoryPresets.map { stringResource(it.first) to it.second }
    val selectedIndex = presets.indexOfFirst { it.first == settings.selectedName && it.second == settings.curve }
        .takeIf { it >= 0 } ?: presets.indexOfFirst { it.second == settings.curve }
    SettingsList {
        LibrarySwitch(R.string.eq_title, settings.enabled, ClusterPosition.Top) {
            prefs.save(settings.copy(enabled = it))
        }
        Spacer(Modifier.height(2.dp))
        SettingsCard(shape = libraryShape(ClusterPosition.Bottom), bottomPadding = 8.dp) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (fine in listOf(false, true)) {
                    ConnectedToggleButton(
                        label = stringResource(if (fine) R.string.eq_fine else R.string.eq_simple),
                        selected = settings.fine == fine,
                        topStartOuter = !fine,
                        bottomStartOuter = !fine,
                        topEndOuter = fine,
                        bottomEndOuter = fine,
                        modifier = Modifier.weight(1f),
                        onClick = { prefs.save(settings.copy(fine = fine)) },
                    )
                }
            }
            Crossfade(settings.fine, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) { fine ->
                EqualizerEditor(fine, settings, prefs)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.eq_presets), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = { saving = true }) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_save))
            }
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            presets.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    pair.forEachIndexed { column, (name, curve) ->
                        val index = row * 2 + column
                        PresetTile(
                            name, curve, index == selectedIndex,
                            row == 0, row == presets.lastIndex / 2, column == 0, column == pair.lastIndex,
                            Modifier.weight(1f),
                            onChoose = {
                                click()
                                prefs.save(settings.copy(enabled = true, curve = curve, selectedName = name))
                            },
                            onDelete = if (name in settings.presets) ({ deleting = name }) else null,
                        )
                    }
                }
            }
        }
    }
    if (saving) {
        var name by rememberSaveable { mutableStateOf("") }
        val trimmed = name.trim()
        val duplicate = presets.any { it.first.equals(trimmed, ignoreCase = true) }
        PresetDialog(stringResource(R.string.eq_new), R.string.action_save, trimmed.isNotEmpty() && !duplicate,
            dismiss = { saving = false },
            confirm = {
                prefs.save(settings.copy(presets = linkedMapOf(trimmed to settings.curve) + settings.presets, selectedName = trimmed))
                saving = false
            },
        ) {
            TextField(
                value = name, onValueChange = { if (it.length <= 36) name = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true, isError = duplicate,
                label = { Text(stringResource(R.string.eq_name)) },
                supportingText = if (duplicate) ({ Text(stringResource(R.string.eq_duplicate)) }) else null,
            )
        }
    }
    deleting?.let { name ->
        PresetDialog(stringResource(R.string.eq_delete, name), R.string.playlist_delete, true,
            dismiss = { deleting = null },
            confirm = {
                prefs.save(settings.copy(presets = settings.presets - name))
                deleting = null
            },
        )
    }
}

@Composable
private fun PresetDialog(
    title: String,
    action: Int,
    enabled: Boolean,
    dismiss: () -> Unit,
    confirm: () -> Unit,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    MxDialog(title, dismiss, buttons = {
        MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, dismiss)
        MxDialogButton(
            stringResource(action), DialogButtonPosition.End, confirm, enabled,
            if (content == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }, content = content)
}

@Composable
private fun PresetTile(
    name: String,
    curve: EqualizerCurve,
    selected: Boolean,
    top: Boolean,
    bottom: Boolean,
    left: Boolean,
    right: Boolean,
    modifier: Modifier,
    onChoose: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressTarget(0.96f) else 1f, MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val inner by animateDpAsState(
        when {
            pressed -> 8.dp
            selected -> 36.dp
            else -> 4.dp
        },
        MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val outer by animateDpAsState(
        when {
            pressed -> 12.dp
            selected -> 36.dp
            else -> CardCorner
        },
        MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val fill by animateColorAsState(
        if (selected) colors.primary else colors.surfaceContainerHigh,
        MaterialTheme.motionScheme.fastEffectsSpec(),
    )
    val ink by animateColorAsState(
        if (selected) colors.onPrimary else colors.onSurface,
        MaterialTheme.motionScheme.fastEffectsSpec(),
    )
    val seam = inner.coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(
        if (top && left) outer else seam, if (top && right) outer else seam,
        if (bottom && right) outer else seam, if (bottom && left) outer else seam,
    )
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(fill),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).selectable(
                selected, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onChoose,
            )
                .padding(start = 16.dp, end = if (onDelete == null) 16.dp else 0.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = ink)
            }
            Spacer(Modifier.height(6.dp))
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                drawResponse(curve.steps, if (selected) ink else colors.primary, 2.dp.toPx(), 11f)
            }
        }
        if (onDelete != null) IconButton(onClick = onDelete) {
            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.eq_remove), tint = ink)
        }
    }
}
