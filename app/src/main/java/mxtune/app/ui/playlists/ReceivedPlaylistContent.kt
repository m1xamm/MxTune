@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.playlists

import mxtune.app.ui.movingBlur
import mxtune.app.ui.coverParallax
import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mxtune.app.R
import mxtune.app.data.Track
import mxtune.app.sharing.ReceivedPlaylist
import mxtune.app.sharing.ReceivedPlaylistStatus
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.TrackArtwork
import mxtune.app.ui.rememberClickHaptics

@Composable
internal fun PlaylistInvitationDialog(nickname: String, onDismiss: () -> Unit, onAdd: () -> Unit) {
    val displayNickname = remember(nickname) {
        val singleLine = nickname.lineSequence().joinToString(" ")
        if (singleLine.codePointCount(0, singleLine.length) > 48) {
            singleLine.substring(0, singleLine.offsetByCodePoints(0, 48)) + "…"
        } else {
            singleLine
        }
    }
    MxDialog(
        title = stringResource(R.string.received_playlist_invitation, displayNickname),
        onDismissRequest = onDismiss,
        buttons = {
            MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, onDismiss)
            MxDialogButton(stringResource(R.string.selection_add_current), DialogButtonPosition.End, onAdd)
        },
    )
}

@Composable
internal fun ClosedPlaylistDialog(title: String, onKeep: () -> Unit, onRemove: () -> Unit) {
    MxDialog(
        title = stringResource(R.string.received_playlist_closed),
        onDismissRequest = onKeep,
        content = {
            Text(
                stringResource(R.string.received_playlist_remove, title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        },
        buttons = {
            MxDialogButton(stringResource(R.string.received_playlist_keep), DialogButtonPosition.Start, onKeep)
            MxDialogButton(
                stringResource(R.string.playlist_delete),
                DialogButtonPosition.End,
                onRemove,
                contentColor = MaterialTheme.colorScheme.error,
            )
        },
    )
}

internal fun LazyListScope.receivedPlaylistItems(
    entries: List<ReceivedPlaylist>,
    titles: Map<String, String>,
    enabled: Boolean,
    onOpen: (ReceivedPlaylist) -> Unit,
) {
    if (entries.isEmpty()) return
    item(key = "received-heading") {
        Text(
            stringResource(R.string.received_playlists),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.animateItem().fillMaxWidth().padding(start = 16.dp, top = 18.dp, bottom = 6.dp),
        )
    }
    itemsIndexed(entries, key = { _, entry -> "received:${entry.id}" }) { index, entry ->
        val shape = receivedRowShape(index, entries.lastIndex)
        val scheme = MaterialTheme.colorScheme
        val available = entry.status == ReceivedPlaylistStatus.Available || entry.status == ReceivedPlaylistStatus.Loading
        val titleColor by animateColorAsState(
            if (available) scheme.onSurface else scheme.onSurfaceVariant,
            MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "received-playlist-title",
        )
        ClusterRow(
            position = ClusterPosition.Single,
            modifier = Modifier.animateItem(),
            shape = shape,
            containerColor = scheme.surfaceContainerHigh,
            onClick = if (enabled) ({ onOpen(entry) }) else null,
        ) {
            Icon(painterResource(R.drawable.ic_nav_playlists), null, Modifier.size(24.dp), tint = scheme.onSurface)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    titles.getValue(entry.id),
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedContent(
                    targetState = entry.status,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "received-playlist-status",
                ) { status ->
                    if (status == ReceivedPlaylistStatus.Loading) {
                        PlaylistLoading()
                    } else {
                        val label = when (status) {
                            ReceivedPlaylistStatus.Available -> stringResource(
                                R.string.library_copy_detail,
                                pluralStringResource(R.plurals.received_playlist_track_count, entry.tracks.size, entry.tracks.size),
                                remember(entry.tracks) {
                                    mxtune.app.search.formatDuration(entry.tracks.sumOf { it.durationMs.coerceAtLeast(0L) })
                                },
                            )
                            ReceivedPlaylistStatus.Offline -> stringResource(R.string.received_playlist_offline)
                            ReceivedPlaylistStatus.Closed -> stringResource(R.string.received_playlist_closed)
                            ReceivedPlaylistStatus.Loading -> error("handled above")
                        }
                        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReceivedPlaylistTracks(
    entry: ReceivedPlaylist,
    tracks: List<Track>,
    bottomPadding: Dp,
    onClosed: () -> Unit,
    onPlay: (Int, Rect?, Rect?) -> Unit,
) {
    AnimatedContent(
        targetState = entry.status,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = Modifier.fillMaxSize(),
        label = "received-playlist-content",
    ) { status ->
        when (status) {
            ReceivedPlaylistStatus.Loading -> Column(Modifier.padding(16.dp)) { PlaylistLoading() }
            ReceivedPlaylistStatus.Closed -> {
                val haptic = rememberClickHaptics()
                TextButton(onClick = { haptic(); onClosed() }, modifier = Modifier.padding(8.dp)) {
                    Text(
                        stringResource(R.string.received_playlist_closed),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ReceivedPlaylistStatus.Offline -> Text(
                stringResource(R.string.received_playlist_offline),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReceivedPlaylistStatus.Available -> {
                if (entry.tracks.isEmpty()) {
                    Text(stringResource(R.string.playlist_empty), modifier = Modifier.padding(16.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.movingBlur(),
                        contentPadding = PaddingValues(bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(entry.tracks, key = { _, track -> track.id }) { index, track ->
                            var rowBounds by remember { mutableStateOf<Rect?>(null) }
                            var iconBounds by remember { mutableStateOf<Rect?>(null) }
                            ClusterRow(
                                position = ClusterPosition.Single,
                                modifier = Modifier.onGloballyPositioned { rowBounds = it.boundsInWindow() },
                                shape = receivedRowShape(index, entry.tracks.lastIndex),
                                onClick = if (entry.status == ReceivedPlaylistStatus.Available) {
                                    { onPlay(index, rowBounds, iconBounds) }
                                } else {
                                    null
                                },
                            ) {
                                Box(
                                    Modifier.size(40.dp)
                                        .onGloballyPositioned { iconBounds = it.boundsInWindow() }
                                        .clip(RoundedCornerShape(12.dp)),
                                ) {
                                    TrackArtwork(tracks.getOrNull(index), Modifier.fillMaxSize().coverParallax(), iconSize = 24.dp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        track.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (track.artist.isNotBlank()) {
                                        Text(
                                            track.artist, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistLoading() {
    val label = stringResource(R.string.received_playlist_loading)
    var dots by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) {
        if (ValueAnimator.areAnimatorsEnabled()) {
            dots = 1
            while (true) {
                delay(300)
                dots = dots % 3 + 1
            }
        }
    }
    Text(
        text = label + ".".repeat(dots),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clearAndSetSemantics {
            text = AnnotatedString(label)
            liveRegion = LiveRegionMode.Polite
        },
    )
}

private fun receivedRowShape(index: Int, last: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 4.dp
    val bottom = if (index == last) 24.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}
