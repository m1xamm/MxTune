@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mxtune.app.BuildConfig
import mxtune.app.R
import mxtune.app.theme.pressTarget
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.PressHaptics

@Composable
internal fun AboutSettingsScreen(onUpdates: () -> Unit, updateVersion: String?, onLicenses: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val repository = stringResource(R.string.about_source_url)
    fun open(url: String) {
        try {
            links.openUri(url)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, R.string.about_link_error, Toast.LENGTH_SHORT).show()
        }
    }
    SettingsList {
        AboutHeader()
        Spacer(Modifier.height(24.dp))
        UpdateSection(onUpdates, updateVersion, onReport = { open("$repository/issues/new") })
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AboutAction(R.string.about_support, R.drawable.ic_favorite, ClusterPosition.Top)
            AboutAction(R.string.about_source, R.drawable.ic_code, ClusterPosition.Middle, R.drawable.ic_open_in_new) {
                open(repository)
            }
            AboutAction(R.string.about_credits, R.drawable.ic_license, ClusterPosition.Middle, R.drawable.ic_chevron_right, onClick = onLicenses)
            AboutAction(R.string.about_fdroid, R.drawable.ic_download, ClusterPosition.Bottom, comingSoon = true)
        }
    }
}

@Composable
private fun AboutHeader() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SpinningAppLogo()
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Text(
                stringResource(R.string.app_name), Modifier.alignByBaseline(),
                style = MaterialTheme.typography.headlineMediumEmphasized, color = colors.onSurface,
            )
            Text(
                BuildConfig.VERSION_NAME, Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AboutLabel(R.string.about_free)
            AboutLabel(R.string.about_open)
            AboutLabel(R.string.about_material)
        }
    }
}

@Composable
private fun AboutLabel(label: Int) {
    val colors = MaterialTheme.colorScheme
    Text(
        stringResource(label),
        Modifier.background(colors.surfaceContainerHighest, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun AboutAction(
    label: Int,
    icon: Int,
    position: ClusterPosition,
    trailingIcon: Int? = null,
    comingSoon: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    if (onClick != null) PressHaptics(interaction)
    val scale by
        animateFloatAsState(
            targetValue = if (pressed && onClick != null) pressTarget(0.99f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "about-action-press",
        )
    val shape = cardClusterShape(position == ClusterPosition.Top, position == ClusterPosition.Bottom)
    SegmentedListItem(
        onClick = onClick ?: {},
        enabled = onClick != null,
        interactionSource = interaction,
        modifier = Modifier.heightIn(min = 56.dp).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shapes = ListItemDefaults.shapes(shape = shape, pressedShape = shape),
        colors = ListItemDefaults.segmentedColors(
            containerColor = colors.surfaceContainerHigh,
            disabledContainerColor = colors.surfaceContainerHigh,
            leadingContentColor = colors.onSurfaceVariant,
        ),
        leadingContent = {
            Icon(
                painterResource(icon), null, Modifier.size(24.dp),
                tint = if (onClick != null) colors.primary else LocalContentColor.current,
            )
        },
        trailingContent = when {
            trailingIcon != null -> { { Icon(painterResource(trailingIcon), null, Modifier.size(20.dp)) } }
            comingSoon -> { { AboutLabel(R.string.about_soon) } }
            else -> null
        },
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun LicensesScreen() {
    SettingsList {
        CreditsSection(R.string.about_fonts_icons, R.array.about_font_credits)
        Spacer(Modifier.height(16.dp))
        CreditsSection(R.string.about_libraries, R.array.about_library_credits)
    }
}

@Composable
private fun CreditsSection(title: Int, credits: Int) {
    val entries = stringArrayResource(credits)
    Text(
        stringResource(title), Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.forEachIndexed { index, entry ->
            Column(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, cardClusterShape(index == 0, index == entries.lastIndex))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(entry.substringBefore('\n'), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(entry.substringAfter('\n'), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
