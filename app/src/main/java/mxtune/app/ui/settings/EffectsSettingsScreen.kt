package mxtune.app.ui.settings

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.theme.BlurSettings
import mxtune.app.theme.BlurTarget
import mxtune.app.theme.DetailSettings
import mxtune.app.theme.Effects
import mxtune.app.theme.VisualEffect
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.nav.ActiveTrackSettings
import mxtune.app.ui.nav.MaxNavbarBlurDp
import mxtune.app.ui.nav.NavbarAppearance
import mxtune.app.ui.nav.NavbarLayoutSettings

@Composable
internal fun EffectsMenu(onNavigate: (SettingsPage) -> Unit) {
    SettingsList {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val pages = listOf(SettingsPage.Motion, SettingsPage.Blur, SettingsPage.Details)
            pages.forEachIndexed { index, page ->
                SettingsRow(
                    label = stringResource(page.labelRes),
                    description = page.descriptionRes?.let { stringResource(it) },
                    iconRes = page.iconRes,
                    iconShape = CircleShape,
                    position = when (index) {
                        0 -> ClusterPosition.Top
                        pages.lastIndex -> ClusterPosition.Bottom
                        else -> ClusterPosition.Middle
                    },
                    onClick = { onNavigate(page) },
                )
            }
        }
    }
}

@Composable
internal fun EffectGroup(
    title: Int,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    description: Int? = null,
    controls: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ClusterRow(
            position = if (checked) ClusterPosition.Top else ClusterPosition.Single,
            shape = cardClusterShape(top = true, bottom = !checked),
            modifier = Modifier.semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
            onClick = { onToggle(!checked) },
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingHeader(stringResource(title))
                description?.let {
                    Text(
                        stringResource(it), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AccentSwitch(checked, onToggle, tapOnSwitch = false)
        }
        if (checked) {
            SettingsCard(bottomPadding = 8.dp, shape = cardClusterShape(top = false, bottom = true)) {
                controls()
            }
        }
    }
}

@Composable
internal fun BlurPage(
    settings: ActiveTrackSettings,
    track: Track?,
    appearance: NavbarAppearance,
    layout: NavbarLayoutSettings,
    width: Dp,
    onAppearance: (NavbarAppearance) -> Unit,
) {
    val blur = Effects.blur
    fun update(value: BlurSettings) {
        Effects.update(value)
        if (value.navbar != appearance.blurDp) onAppearance(appearance.copy(blurDp = value.navbar))
    }
    SettingsList {
        NavbarPositionPreview(settings, track, appearance, layout, width, demoTabs = true)
        Spacer(Modifier.height(12.dp))
        EffectGroup(R.string.effects_blur_switch, blur.enabled, { update(blur.copy(enabled = it)) }) {
            RadiusSlider(
                if (blur.detailed) R.string.settings_navbar else R.string.effects_radius,
                blur.navbar,
            ) { update(blur.copy(navbar = it)) }
            if (blur.detailed) {
                BlurTarget.entries.forEach { target ->
                    val label = when (target) {
                        BlurTarget.Menus -> R.string.effects_menus
                        BlurTarget.Sheets -> R.string.effects_sheets
                        BlurTarget.Transitions -> R.string.effects_transitions
                        BlurTarget.Player -> R.string.effects_player
                        BlurTarget.Switches -> R.string.effects_switches
                    }
                    RadiusSlider(label, blur.value(target)) {
                        update(blur.copy(radii = blur.radii + (target to it)))
                    }
                }
            }
        }
        if (blur.enabled) {
            Spacer(Modifier.height(12.dp))
            ClusterRow(
                position = ClusterPosition.Single,
                shape = cardClusterShape(true, true),
                onClick = { update(blur.withDetail(!blur.detailed)) },
                modifier = Modifier.semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(blur.detailed)
                },
            ) {
                Text(
                    stringResource(R.string.effects_fine), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                )
                AccentSwitch(blur.detailed, { update(blur.withDetail(it)) }, tapOnSwitch = false)
            }
        }
        Spacer(Modifier.height(12.dp))
        NavbarReset(blur, BlurSettings(), ::update)
    }
}

@Composable
private fun RadiusSlider(label: Int, radius: Int, onChange: (Int) -> Unit) {
    NavbarSlider(
        stringResource(label), stringResource(R.string.player_settings_dp_value, radius),
        radius, MaxNavbarBlurDp, onChange = onChange,
    )
}

@Composable
internal fun DetailPage(track: Track?) {
    val details = Effects.details
    SettingsList {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!Effects.motion.enabled) {
                Text(
                    stringResource(R.string.effects_motion_required), Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TrackEffectPreview(track)
            }
            if (Build.VERSION.SDK_INT >= 31) {
                DetailGroup(R.string.effects_motion_blur, R.string.effects_motion_blur_desc, details.motionBlur) {
                    Effects.update(details.copy(motionBlur = it))
                }
            }
            DetailGroup(R.string.effects_parallax, R.string.effects_parallax_desc, details.parallax) {
                Effects.update(details.copy(parallax = it))
            }
            DetailGroup(R.string.effects_press, R.string.effects_press_desc, details.press) {
                Effects.update(details.copy(press = it))
            }
            NavbarReset(details, DetailSettings(), Effects::update)
        }
    }
}

@Composable
private fun DetailGroup(title: Int, description: Int, value: VisualEffect, update: (VisualEffect) -> Unit) {
    EffectGroup(title, value.enabled, { update(value.copy(enabled = it)) }, description) {
        NavbarSlider(
            stringResource(R.string.effects_strength), stringResource(R.string.font_percent, value.strength),
            value.strength, 100, minimum = 1,
        ) { update(value.copy(strength = it)) }
    }
}
