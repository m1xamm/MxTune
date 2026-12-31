@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.inside
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.LibraryState
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

@Composable
internal fun FolderMark(checked: Boolean, inherited: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val progress by animateFloatAsState(
        if (checked) 1f else 0f, motion.fastSpatialSpec(), label = "folder-shape",
    )
    val fill by animateColorAsState(
        when {
            !checked -> scheme.primary.copy(alpha = 0f)
            inherited -> scheme.onSurface.copy(alpha = 0.38f)
            else -> scheme.primary
        },
        motion.fastEffectsSpec(), label = "folder-fill",
    )
    Box(
        modifier = Modifier.size(24.dp).drawBehind {
            val fraction = progress.coerceIn(0f, 1f)
            val side = (18.dp.toPx() + 6.dp.toPx() * progress)
            val inset = (size.width - side) / 2f
            val origin = Offset(inset, inset)
            val bounds = Size(side, side)
            val radius = CornerRadius((5f + 3f * fraction).dp.toPx())
            drawRoundRect(fill, origin, bounds, radius)
            if (fraction < 1f) {
                drawRoundRect(
                    scheme.onSurfaceVariant, origin, bounds, radius,
                    alpha = 1f - fraction, style = Stroke(2.dp.toPx()),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_check), null,
            tint = if (inherited) scheme.surfaceContainerHigh else scheme.onPrimary,
            modifier = Modifier.size(24.dp).graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                scaleX = progress.coerceAtLeast(0f)
                scaleY = scaleX
            },
        )
    }
}

@Composable
internal fun FolderPage(state: LibraryState, excluded: Boolean) {
    val filters = state.filters
    val selected = if (excluded) filters.excluded else filters.folders
    val storage = state.preferences.storage
    val music = state.preferences.music
    val entries = state.entries
    val paths by produceState(listOf(music), entries, selected) {
        value = withContext(Dispatchers.Default) {
            val folders = mutableSetOf(music)
            for (entry in entries.orEmpty()) {
                var path = entry.folder
                while (path.isNotEmpty() && path != storage && path != "/storage" && path != "/storage/emulated") {
                    if (!folders.add(path)) break
                    path = path.substringBeforeLast('/', "")
                }
            }
            folders.addAll(selected)
            folders.sortedWith(compareBy({ it != music }, { it.removePrefix("$storage/").lowercase() }))
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp + LocalMiniPlayerBottomSpace.current),
    ) {
        if (!excluded) {
            item {
                LibrarySwitch(R.string.library_whole_device, filters.wholeDevice, ClusterPosition.Single) {
                    state.update(filters.copy(wholeDevice = it))
                }
            }
            if (filters.wholeDevice) return@LazyColumn
        }
        item {
            Text(
                stringResource(R.string.library_subfolders), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(paths, key = { _, path -> path }) { index, path ->
            val inherited = path.substringBeforeLast('/', "").inside(selected)
            val checked = inherited || path in selected
            val position = libraryPosition(index, paths.lastIndex)
            val toggle = {
                val next = if (checked) selected - path else selected + path
                state.update(if (excluded) filters.copy(excluded = next) else filters.copy(folders = next))
            }
            ClusterRow(
                position, shape = libraryShape(position),
                modifier = Modifier.semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(checked)
                    if (inherited) disabled()
                },
                onClick = if (inherited) null else toggle,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        path.removePrefix("$storage/"), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    when {
                        inherited -> LibraryDetail(stringResource(R.string.library_inherited))
                        !excluded && path.inside(filters.excluded) -> LibraryDetail(stringResource(R.string.library_excluded))
                    }
                }
                FolderMark(checked, inherited)
            }
        }
    }
}
