@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import mxtune.app.R
import mxtune.app.backup.BackupController
import mxtune.app.backup.BackupFile
import mxtune.app.backup.BackupProgress
import mxtune.app.backup.RestoreResult
import mxtune.app.backup.SongList
import mxtune.app.backup.TrackChoice
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.search.formatDuration
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.LibraryState
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

private val BackupDate = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
private val BackupSeam = 2.dp
private val SectionGap = 16.dp

@Composable
internal fun BackupSettingsScreen(backup: BackupController, library: LibraryState) {
    val choice = backup.choice
    val progress = backup.progress
    val result = backup.result
    when {
        choice != null -> key(choice) { MatchPicker(choice, backup::cancel) }
        progress != null -> BackupWorking(progress, backup::cancel)
        result != null -> BackupReport(result, backup::reset)
        else -> BackupForm(backup, library)
    }
}

@Composable
private fun backupPadding() = PaddingValues(
    start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp + LocalMiniPlayerBottomSpace.current,
)

@Composable
private fun BackupHeading(title: Int, first: Boolean = false) {
    Text(
        stringResource(title),
        Modifier.padding(start = 16.dp, top = if (first) 0.dp else SectionGap - BackupSeam, bottom = 8.dp - BackupSeam),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun BackupForm(backup: BackupController, library: LibraryState) {
    val context = LocalContext.current
    val source = backup.source
    val restoring = source != null
    val hasSettings = !restoring || source.settings != null
    val hasMusic = !restoring || source.lists.isNotEmpty()
    val hasStatistics = !restoring || source.listens != null
    var settings by remember(source) { mutableStateOf(hasSettings) }
    var music by remember(source) { mutableStateOf(restoring && hasMusic) }
    var statistics by remember(source) { mutableStateOf(hasStatistics) }
    val toggles = buildList {
        if (hasSettings) add(0)
        if (hasMusic) add(1)
        if (hasStatistics) add(2)
    }
    val togglePosition = { id: Int -> libraryPosition(toggles.indexOf(id), toggles.lastIndex) }
    var selected by remember(source) { mutableStateOf(source?.lists.orEmpty().map { it.name }.toSet()) }
    val names = if (music) selected else emptySet()
    val tracks = if (music && !restoring) library.tracks else null
    val snapshot by produceState<BackupFile?>(null, tracks) {
        value = tracks?.let { backup.snapshot(it) }
    }
    val lists = (source ?: snapshot)?.lists.orEmpty()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backup.open(uri)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.mxtune.backup")) { uri ->
        if (uri != null) backup.save(uri, snapshot, settings, names, statistics)
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        library.refresh()
    }
    val needed = buildList {
        if (!library.granted) add(library.permission)
        if (restoring && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
    val ready = if (music) needed.isEmpty() && lists.any { it.name in names }
    else (settings && hasSettings) || (statistics && hasStatistics)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = backupPadding(), verticalArrangement = Arrangement.spacedBy(BackupSeam)) {
        if (!restoring) item {
            SettingsRow(
                stringResource(R.string.backup_open), stringResource(R.string.backup_open_hint),
                R.drawable.ic_folder, MaterialShapes.Cookie9Sided.toShape(), ClusterPosition.Single, { open.launch(arrayOf("*/*")) },
                libraryShape(ClusterPosition.Single), showChevron = true,
            )
        }
        item { BackupHeading(if (restoring) R.string.backup_apply else R.string.backup_include, first = restoring) }
        if (hasSettings) item {
            LibrarySwitch(
                R.string.nav_settings, settings, togglePosition(0),
                if (restoring && settings) R.string.backup_settings_hint else null,
            ) { settings = it }
        }
        if (hasMusic) item {
            LibrarySwitch(
                R.string.search_section_tracks, music, togglePosition(1),
                if (restoring) R.string.backup_restore_hint else R.string.backup_songs_hint,
            ) { music = it }
        }
        if (hasStatistics) item {
            LibrarySwitch(
                R.string.settings_statistics, statistics, togglePosition(2),
                when {
                    !restoring -> R.string.settings_statistics_desc
                    statistics -> R.string.backup_statistics_restore_hint
                    else -> null
                },
            ) { statistics = it }
        }
        if (music) {
            item { BackupHeading(R.string.backup_choose) }
            when {
                needed.isNotEmpty() -> item {
                    SettingsRow(
                        stringResource(R.string.playlists_permission), stringResource(R.string.playlists_grant),
                        R.drawable.ic_library_music, CircleShape, ClusterPosition.Single,
                        { permissions.launch(needed.toTypedArray()) }, libraryShape(ClusterPosition.Single),
                    )
                }
                lists.isEmpty() -> item {
                    SettingsRow(
                        stringResource(if (library.scanning || tracks != null) R.string.library_scanning else R.string.library_read_failed),
                        null, R.drawable.ic_refresh, CircleShape, ClusterPosition.Single, library::refresh,
                    )
                }
                else -> {
                    itemsIndexed(lists) { index, list ->
                        val checked = list.name in selected
                        BackupListRow(list, checked, libraryPosition(index, lists.lastIndex)) {
                            selected = if (checked) selected - list.name else selected + list.name
                        }
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = SectionGap - BackupSeam),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (restoring) TextButton(onClick = backup::reset) { Text(stringResource(R.string.action_cancel)) }
                val height = ButtonDefaults.MediumContainerHeight
                Button(
                    enabled = ready,
                    modifier = Modifier.weight(1f).heightIn(min = height),
                    shapes = ButtonDefaults.shapesFor(height),
                    contentPadding = ButtonDefaults.contentPaddingFor(height),
                    onClick = {
                        if (restoring) backup.restore(settings, names, statistics)
                        else save.launch("MxTune-${LocalDateTime.now().format(BackupDate)}.mxtune")
                    },
                ) {
                    Icon(
                        painterResource(if (restoring) R.drawable.ic_refresh else R.drawable.ic_download),
                        contentDescription = null, modifier = Modifier.size(ButtonDefaults.MediumIconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
                    Text(
                        stringResource(if (restoring) R.string.backup_restore else R.string.backup_create),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        backup.message?.let { message ->
            item {
                val saved = message == R.string.backup_saved
                val color = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(if (saved) R.drawable.ic_check else R.drawable.ic_info), null, Modifier.size(20.dp), color)
                    Text(stringResource(message), style = MaterialTheme.typography.bodyMedium, color = color)
                }
            }
        }
    }
}

@Composable
private fun BackupListRow(list: SongList, checked: Boolean, position: ClusterPosition, toggle: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    PressHaptics(interaction)
    val scheme = MaterialTheme.colorScheme
    val shape = libraryShape(position)
    val title = when (list.name) {
        null -> stringResource(R.string.playlists_all_tracks)
        FAVORITES_PLAYLIST_KEY -> stringResource(R.string.playlists_favorites)
        else -> list.name
    }
    val icon = when (list.name) {
        null -> R.drawable.ic_library_music
        FAVORITES_PLAYLIST_KEY -> R.drawable.ic_favorite
        else -> R.drawable.ic_nav_playlists
    }
    val count = list.indices.size
    SegmentedListItem(
        checked = checked,
        onCheckedChange = { toggle() },
        interactionSource = interaction,
        shapes = ListItemDefaults.shapes(shape = shape, selectedShape = shape),
        modifier = Modifier.heightIn(min = 56.dp),
        colors = ListItemDefaults.segmentedColors(
            containerColor = scheme.surfaceContainerHigh,
            selectedContainerColor = scheme.secondaryContainer,
        ),
        leadingContent = {
            Icon(painterResource(icon), null, Modifier.size(24.dp), if (checked) scheme.primary else scheme.onSurfaceVariant)
        },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.received_playlist_track_count, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (checked) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                )
                FolderMark(checked, inherited = false)
            }
        },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (checked) scheme.onSecondaryContainer else scheme.onSurface)
    }
}

@Composable
private fun BackupWorking(progress: BackupProgress, cancel: () -> Unit) {
    SettingsList {
        SettingsCard {
            val count = if (progress.total > 0) stringResource(R.string.backup_progress, progress.done, progress.total) else null
            SettingHeader(stringResource(progress.title), count)
            Spacer(Modifier.height(12.dp))
            if (progress.total > 0 && progress.done < progress.total) {
                LinearWavyProgressIndicator({ progress.done.toFloat() / progress.total }, Modifier.fillMaxWidth())
            } else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
        if (progress.title == R.string.backup_restoring) {
            TextButton(onClick = cancel, modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

@Composable
private fun MatchPicker(choice: TrackChoice, cancel: () -> Unit) {
    SettingsList {
        SettingsCard {
            SettingHeader(choice.song.title, formatDuration(choice.song.durationMs))
            LibraryDetail(choice.song.artist)
        }
        LibraryHeading(R.string.backup_match)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            choice.candidates.forEachIndexed { index, track ->
                val position = libraryPosition(index, choice.candidates.lastIndex)
                ClusterRow(position, shape = libraryShape(position), onClick = { choice.response.complete(track) }) {
                    Column {
                        SettingHeader(track.title)
                        LibraryDetail(stringResource(
                            R.string.backup_candidate, track.artist, formatDuration(track.durationMs), stringResource(track.source.labelRes),
                        ))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = cancel) { Text(stringResource(R.string.action_cancel)) }
            TextButton(onClick = { choice.response.complete(null) }) { Text(stringResource(R.string.backup_skip)) }
        }
    }
}

@Composable
private fun BackupReport(result: RestoreResult, close: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = backupPadding(), verticalArrangement = Arrangement.spacedBy(BackupSeam)) {
        item {
            val complete = result.missing.isEmpty() && result.failed.isEmpty() && result.skipped.isEmpty()
            ClusterRow(ClusterPosition.Single, shape = libraryShape(ClusterPosition.Single)) {
                Icon(
                    painterResource(if (complete) R.drawable.ic_check else R.drawable.ic_info),
                    null, Modifier.size(24.dp), MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingHeader(stringResource(R.string.backup_complete))
                    if (result.lists.isNotEmpty()) LibraryDetail(stringResource(R.string.backup_summary, result.local, result.downloaded))
                }
                MxIconButton(R.drawable.ic_close, stringResource(R.string.action_close), close, morphOnPress = true)
            }
        }
        for ((title, songs) in listOf(
            R.string.backup_missing to result.missing,
            R.string.backup_failed to result.failed,
            R.string.backup_skipped to result.skipped,
        )) {
            if (songs.isEmpty()) continue
            item { BackupHeading(title) }
            itemsIndexed(songs) { index, song ->
                val position = libraryPosition(index, songs.lastIndex)
                ClusterRow(position, shape = libraryShape(position)) {
                    Column {
                        SettingHeader(song.title, formatDuration(song.durationMs))
                        if (song.artist.isNotBlank()) LibraryDetail(song.artist)
                    }
                }
            }
        }
    }
}
