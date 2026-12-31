package mxtune.app.ui.settings

import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.LibraryEntry
import mxtune.app.data.LibraryStats
import mxtune.app.data.duplicateGroups
import mxtune.app.data.libraryStats
import mxtune.app.search.formatDuration
import mxtune.app.ui.AccentSwitch
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.LibraryState
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

@Composable
internal fun LibrarySettingsScreen(state: LibraryState, page: SettingsPage, navigate: (SettingsPage) -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { state.refresh() }
    if (!state.granted) {
        SettingsList {
            SettingsRow(
                stringResource(R.string.playlists_permission), stringResource(R.string.playlists_grant),
                R.drawable.ic_library_music, CircleShape, ClusterPosition.Single,
                onClick = { launcher.launch(state.permission) },
            )
        }
        return
    }
    when (page) {
        SettingsPage.Library -> LibraryMenu(state, navigate)
        SettingsPage.Duplicates -> DuplicatePage(state)
        else -> FolderPage(state, excluded = page == SettingsPage.Exclusions)
    }
}

@Composable
internal fun LibraryHeading(title: Int) {
    Text(
        stringResource(title), Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun LibrarySwitch(
    title: Int,
    checked: Boolean,
    position: ClusterPosition,
    hint: Int? = null,
    change: (Boolean) -> Unit,
) {
    ClusterRow(
        position, shape = libraryShape(position),
        modifier = Modifier.semantics {
            role = Role.Switch
            toggleableState = ToggleableState(checked)
        },
        onClick = { change(!checked) },
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            SettingHeader(stringResource(title))
            if (hint != null) LibraryDetail(stringResource(hint))
        }
        AccentSwitch(checked, change, tapOnSwitch = false)
    }
}

@Composable
internal fun LibraryDetail(value: String) {
    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal fun libraryPosition(index: Int, last: Int) = when {
    last == 0 -> ClusterPosition.Single
    index == 0 -> ClusterPosition.Top
    index == last -> ClusterPosition.Bottom
    else -> ClusterPosition.Middle
}

internal fun libraryShape(position: ClusterPosition) = cardClusterShape(
    top = position == ClusterPosition.Top || position == ClusterPosition.Single,
    bottom = position == ClusterPosition.Bottom || position == ClusterPosition.Single,
)

@Composable
private fun LibraryMenu(state: LibraryState, navigate: (SettingsPage) -> Unit) {
    val filters = state.filters
    val entries = state.entries
    val stats by produceState<LibraryStats?>(null, entries, filters) {
        if (entries != null) value = withContext(Dispatchers.Default) { libraryStats(entries, filters) }
    }
    val context = LocalContext.current
    val source = when {
        filters.wholeDevice -> stringResource(R.string.library_whole_device)
        filters.folders.size == 1 -> filters.folders.first().substringAfterLast('/')
        else -> stringResource(R.string.library_folder_count, filters.folders.size)
    }
    val excluded = when (filters.excluded.size) {
        0 -> stringResource(R.string.library_no_exclusions)
        1 -> filters.excluded.first().substringAfterLast('/')
        else -> stringResource(R.string.library_folder_count, filters.excluded.size)
    }
    val updated = if (state.lastScan == 0L) null else {
        val date = Date(state.lastScan)
        val time = DateFormat.getTimeFormat(context).format(date)
        if (DateUtils.isToday(state.lastScan)) stringResource(R.string.library_last_scan, time)
        else stringResource(R.string.library_scan_date, DateFormat.getDateFormat(context).format(date), time)
    }
    SettingsList(contentPadding = PaddingValues(horizontal = 16.dp)) {
        LibraryHeading(R.string.library_sources)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsRow(
                stringResource(R.string.library_folders), source, R.drawable.ic_folder, CircleShape,
                ClusterPosition.Top, { navigate(SettingsPage.Folders) }, libraryShape(ClusterPosition.Top), true,
            )
            SettingsRow(
                stringResource(R.string.library_excluded), excluded, R.drawable.ic_folder_off, CircleShape,
                ClusterPosition.Bottom, { navigate(SettingsPage.Exclusions) }, libraryShape(ClusterPosition.Bottom), true,
            )
        }
        LibraryHeading(R.string.library_filters)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LibrarySwitch(R.string.library_all_audio, filters.allAudio, ClusterPosition.Top, R.string.library_audio_hint) {
                state.update(filters.copy(allAudio = it))
            }
            SettingsCard(bottomPadding = 8.dp, shape = libraryShape(ClusterPosition.Middle)) {
                NavbarSlider(
                    stringResource(R.string.library_minimum),
                    stringResource(R.string.library_seconds, filters.minimumSeconds),
                    filters.minimumSeconds, 180,
                ) { state.update(filters.copy(minimumSeconds = it)) }
            }
            SettingsRow(
                stringResource(R.string.library_duplicates), null, R.drawable.ic_content_copy, CircleShape,
                ClusterPosition.Bottom, { navigate(SettingsPage.Duplicates) }, libraryShape(ClusterPosition.Bottom), true,
            )
        }
        LibraryHeading(R.string.library_update)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LibrarySwitch(R.string.library_automatic, filters.automatic, ClusterPosition.Top) {
                state.update(filters.copy(automatic = it))
            }
            SettingsRow(
                stringResource(if (state.scanning) R.string.library_scanning else R.string.library_refresh),
                updated, R.drawable.ic_refresh, CircleShape, ClusterPosition.Bottom,
                onClick = if (state.scanning) null else state::refresh,
                shape = libraryShape(ClusterPosition.Bottom),
            )
        }
        stats?.let {
            LibraryHeading(R.string.library_stats)
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatRow(R.string.library_total, it.count.toString())
                    StatRow(R.string.library_duration, formatDuration(it.durationMs))
                    StatRow(R.string.library_size, Formatter.formatFileSize(context, it.bytes))
                    StatRow(R.string.library_hidden_copies, it.hidden.toString())
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatRow(title: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun NoDuplicates(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .background(scheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_check), null,
                modifier = Modifier.size(32.dp), tint = scheme.primary,
            )
            Text(
                stringResource(R.string.library_duplicates_empty),
                style = MaterialTheme.typography.titleMedium, color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DuplicatePage(state: LibraryState) {
    val entries = state.entries
    val filters = state.filters
    val matches by produceState<Pair<List<List<LibraryEntry>>, List<LibraryEntry>>?>(null, entries, filters) {
        if (entries != null) value = withContext(Dispatchers.Default) {
            duplicateGroups(entries.filter(filters::visible)) to entries.filter { it.track.id in filters.hidden }
        }
    }
    val result = matches
    LazyColumn(
        Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp + LocalMiniPlayerBottomSpace.current),
    ) {
        if (result == null) {
            item { LibraryDetail(stringResource(if (state.scanning || entries != null) R.string.library_scanning else R.string.library_read_failed)) }
            return@LazyColumn
        }
        val (groups, hidden) = result
        item {
            if (groups.isEmpty()) {
                NoDuplicates(if (hidden.isEmpty()) Modifier.fillParentMaxSize() else Modifier.fillMaxWidth())
            } else {
                LibraryDetail(stringResource(R.string.library_duplicates_hint))
            }
        }
        groups.forEach { group ->
            val song = group.first().track
            item {
                Text(
                    listOf(song.title, song.artist).filter(String::isNotBlank).joinToString(" · "),
                    Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
            }
            itemsIndexed(group) { index, entry ->
                CopyRow(entry, libraryPosition(index, group.lastIndex), false, state)
            }
        }
        if (hidden.isNotEmpty()) {
            item { LibraryHeading(R.string.library_hidden_copies) }
            itemsIndexed(hidden) { index, entry ->
                CopyRow(entry, libraryPosition(index, hidden.lastIndex), true, state)
            }
        }
    }
}

@Composable
private fun CopyRow(entry: LibraryEntry, position: ClusterPosition, hidden: Boolean, state: LibraryState) {
    val track = entry.track
    val size = Formatter.formatFileSize(LocalContext.current, entry.bytes)
    ClusterRow(position, shape = libraryShape(position), onClick = {
        val filters = state.filters
        state.update(filters.copy(hidden = if (hidden) filters.hidden - track.id else filters.hidden + track.id))
    }) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                track.path.removePrefix(state.preferences.storage + "/").ifBlank { track.title },
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
            )
            LibraryDetail(stringResource(R.string.library_copy_detail, formatDuration(track.durationMs), size))
        }
        Text(
            stringResource(if (hidden) R.string.library_restore else R.string.library_hide),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
        )
    }
}
