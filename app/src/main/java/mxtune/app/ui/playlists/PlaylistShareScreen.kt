@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.playlists

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionSpring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.common.BitMatrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.Playlist
import mxtune.app.sharing.ALL_TRACKS_SHARE_KEY
import mxtune.app.sharing.PlaylistShareTarget
import mxtune.app.sharing.PlaylistSharing
import mxtune.app.sharing.PlaylistSharingConnection
import mxtune.app.sharing.ShareNicknameMaxBytes
import mxtune.app.sharing.playlistShareLink
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton
import mxtune.app.ui.PressHaptics
import mxtune.app.ui.rememberClickHaptics
import mxtune.app.ui.rememberTickHaptics

@Composable
internal fun PlaylistShareScreen(initial: PlaylistSharePage, playlists: List<Playlist>, bottomPadding: Dp) {
    val context = LocalContext.current
    val sharing = remember(context) { PlaylistSharing.get(context) }
    val publications by sharing.publications.collectAsStateWithLifecycle()
    val connection by sharing.connection.collectAsStateWithLifecycle()
    val all = stringResource(R.string.playlists_all_tracks)
    val favorites = stringResource(R.string.playlists_favorites)
    val choices = remember(playlists, all, favorites) {
        listOf(PlaylistSharePage(ALL_TRACKS_SHARE_KEY, all), PlaylistSharePage(FAVORITES_PLAYLIST_KEY, favorites)) +
            playlists.map { PlaylistSharePage(it.id, it.name) }
    }
    var selected by rememberSaveable(initial.id) { mutableStateOf(initial.id) }
    val page = choices.firstOrNull { it.id == selected } ?: initial
    val publication = publications.firstOrNull { it.playlistId == page.id }
    val address = (connection as? PlaylistSharingConnection.Ready)?.endpointId
    val host = stringResource(R.string.playlist_share_host)
    val link = remember(host, address, publication) {
        if (address == null || publication == null) null else {
            playlistShareLink(host, PlaylistShareTarget(address, publication.id), publication.nickname).toString()
        }
    }
    val qr by key(link) {
        produceState<BitMatrix?>(null) {
            value = link?.let { withContext(Dispatchers.Default) { encodeQr(it) } }
        }
    }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val click = rememberClickHaptics()
    val tick = rememberTickHaptics()
    val spinner = remember(page.id, scope, tick) { PlaylistSpinner(scope, tick) }
    DisposableEffect(spinner) { onDispose { spinner.stop() } }
    var confirmStop by remember(publication?.id) { mutableStateOf(false) }
    var nickname by rememberSaveable(page.id, publication?.nickname) {
        mutableStateOf(publication?.nickname ?: sharing.lastNickname())
    }
    var editing by rememberSaveable(page.id) { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember(page.id) { mutableStateOf<Int?>(null) }
    var copied by remember(link) { mutableStateOf(false) }
    val name = nickname.trim()
    val tooLong = name.encodeToByteArray().size > ShareNicknameMaxBytes
    val valid = name.isNotBlank() && !tooLong
    fun update(operation: suspend () -> Unit) {
        focus.clearFocus()
        working = true
        error = null
        scope.launch {
            try {
                operation()
                editing = false
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error = R.string.playlist_share_error
            } finally {
                working = false
            }
        }
    }
    fun start() = update { sharing.publish(page.id, name) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && sharing.notificationsAvailable()) start()
        else error = R.string.playlist_share_notifications_required
    }
    fun requestStart() {
        if (sharing.notificationsAvailable()) {
            start()
        } else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            error = R.string.playlist_share_notifications_required
        }
    }
    fun finishEdit() {
        if (!valid || working) return
        if (publication != null && publication.nickname != name) {
            requestStart()
        } else {
            focus.clearFocus()
            nickname = name
            editing = false
        }
    }
    fun cancelEdit() {
        focus.clearFocus()
        if (publication != null) nickname = publication.nickname
        editing = false
    }
    BackHandler(choosing || editing) {
        if (choosing) choosing = false else cancelEdit()
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_600)
            copied = false
        }
    }
    val status = when {
        publication == null -> R.string.playlist_share_start
        link != null && qr != null -> R.string.playlist_share_qr
        connection == PlaylistSharingConnection.Offline -> R.string.playlist_share_offline
        else -> R.string.playlist_share_connecting
    }
    val scheme = MaterialTheme.colorScheme
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    if (confirmStop && publication != null) {
        MxDialog(
            title = stringResource(R.string.playlist_share_stop_title),
            onDismissRequest = { confirmStop = false },
            content = {
                Text(
                    stringResource(R.string.playlist_share_stop_message, page.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            buttons = {
                MxDialogButton(
                    label = stringResource(R.string.action_cancel),
                    position = DialogButtonPosition.Start,
                    onClick = { confirmStop = false },
                )
                MxDialogButton(
                    label = stringResource(R.string.playlist_share_confirm_stop),
                    position = DialogButtonPosition.End,
                    contentColor = scheme.error,
                    onClick = {
                        confirmStop = false
                        update { sharing.revoke(publication.id) }
                    },
                )
            },
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val diameter = minOf(maxWidth, 360.dp, (maxHeight - bottomPadding - 204.dp).coerceAtLeast(248.dp))
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShareFields(
                nickname, editing, valid, page, choices, choosing, working,
                onEdit = { click(); choosing = false; editing = true },
                onChange = { nickname = it.removePrefix("@") },
                onDone = { click(); finishEdit() },
                onExpand = {
                    click()
                    cancelEdit()
                    choosing = !choosing
                },
                onSelect = {
                    click()
                    selected = it.id
                    choosing = false
                },
            )
            val message = if (tooLong) R.string.playlist_share_long_nickname else error
            AnimatedVisibility(message != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (message != null) Text(stringResource(message), color = scheme.error, textAlign = TextAlign.Center)
                    if (message == R.string.playlist_share_notifications_required) {
                        TextButton(onClick = {
                            click()
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }) { Text(stringResource(R.string.playlist_share_enable_notifications)) }
                    }
                }
            }
            val shape = MaterialShapes.Cookie12Sided.toShape()
            Box(
                Modifier.size(diameter).spinPlaylistShape(spinner),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.matchParentSize().graphicsLayer { rotationZ = spinner.angle }
                        .background(scheme.surfaceContainerHigh, shape),
                )
                AnimatedContent(
                    targetState = status to qr,
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        (scaleIn(spatial, initialScale = 0.86f) + fadeIn()) togetherWith
                            (scaleOut(targetScale = 0.88f) + fadeOut())
                    },
                    label = "share-code",
                    modifier = Modifier.fillMaxSize(),
                ) { (state, matrix) ->
                    when {
                        matrix != null -> PlaylistQr(matrix, enabled = matrix === qr && !editing && !working)
                        state == R.string.playlist_share_start -> Button(
                            onClick = {
                                click()
                                spinner.start(spatial)
                                requestStart()
                            },
                            shapes = ButtonDefaults.shapes(),
                            enabled = valid && !working && publication == null,
                            modifier = Modifier.wrapContentSize().heightIn(min = 56.dp),
                        ) { Text(stringResource(state), textAlign = TextAlign.Center) }
                        else -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.wrapContentSize().fillMaxWidth(0.68f),
                        ) {
                            if (state == R.string.playlist_share_connecting) LoadingIndicator()
                            Text(stringResource(state), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = publication != null,
                enter = expandVertically() + fadeIn() + scaleIn(spatial, initialScale = 0.94f),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val ready = link != null && !editing && !working
                val copy = remember { MutableInteractionSource() }
                val sendLink = remember { MutableInteractionSource() }
                val stop = remember { MutableInteractionSource() }
                val left = copy.expansion()
                val middle = sendLink.expansion()
                val right = stop.expansion()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ShareAction(
                        copy, 1f + left - middle / 2f,
                        if (copied) R.drawable.ic_check else R.drawable.ic_content_copy,
                        if (copied) R.string.playlist_share_copied else R.string.playlist_share_copy,
                        ready, first = true,
                    ) {
                        if (link != null) {
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                ClipData.newPlainText(page.name, link),
                            )
                            copied = true
                        }
                    }
                    ShareAction(
                        sendLink, 1f + middle - left - right,
                        R.drawable.ic_share, R.string.playlist_share_send, ready,
                    ) {
                        if (link != null) {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                            context.startActivity(Intent.createChooser(send, context.getString(R.string.playlist_share_send)))
                        }
                    }
                    ShareAction(
                        stop, 1f + right - middle / 2f,
                        R.drawable.ic_do_not_disturb_on, R.string.playlist_share_stop,
                        !working && !editing && publication != null, last = true,
                    ) {
                        confirmStop = true
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareFields(
    nickname: String,
    editing: Boolean,
    valid: Boolean,
    page: PlaylistSharePage,
    choices: List<PlaylistSharePage>,
    choosing: Boolean,
    working: Boolean,
    onEdit: () -> Unit,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    onExpand: () -> Unit,
    onSelect: (PlaylistSharePage) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleMedium.copy(color = scheme.onSurface)
    val nick = stringResource(R.string.playlist_share_nickname)
    val focus = remember { FocusRequester() }
    val rotation by animateFloatAsState(
        if (choosing) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "share-chevron",
    )
    val inner = 4.dp
    val outer = 24.dp
    val bottom by animateDpAsState(
        if (choosing) inner else outer, MaterialTheme.motionScheme.fastSpatialSpec(), label = "share-picker-corner",
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(outer, outer, inner, inner))
                .background(scheme.surfaceContainerHigh)
                .then(if (editing) Modifier else Modifier.clickable(enabled = !working, onClick = onEdit))
                .heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editing) {
                Text(stringResource(R.string.playlist_share_prefix), style = style)
                BasicTextField(
                    value = nickname,
                    onValueChange = onChange,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    textStyle = style,
                    cursorBrush = SolidColor(scheme.primary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    decorationBox = { field ->
                        Box {
                            if (nickname.isEmpty()) Text(nick, style = style, color = scheme.onSurfaceVariant)
                            field()
                        }
                    },
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Text(
                    stringResource(R.string.playlist_share_at_nickname, nickname.ifBlank { nick }),
                    Modifier.weight(1f), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (nickname.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                )
            }
            IconButton(onClick = if (editing) onDone else onEdit, enabled = !working && (!editing || valid)) {
                AnimatedContent(editing, label = "share-edit") { save ->
                    Icon(
                        painterResource(if (save) R.drawable.ic_check else R.drawable.ic_edit),
                        stringResource(if (save) R.string.action_save else R.string.playlist_share_edit_nick),
                        tint = if (save && !valid) scheme.onSurfaceVariant else scheme.onSurface,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(inner, inner, bottom, bottom))
                .background(scheme.surfaceContainerHigh).clickable(enabled = !working, onClick = onExpand)
                .heightIn(min = 60.dp).padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(page.name, modifier = Modifier.weight(1f).padding(end = 12.dp), label = "share-title") {
                Text(it, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                painterResource(R.drawable.ic_expand_more), stringResource(R.string.playlist_share_choose),
                Modifier.size(24.dp).graphicsLayer { rotationZ = rotation }, tint = scheme.onSurface,
            )
        }
        AnimatedVisibility(choosing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 224.dp).clip(RoundedCornerShape(inner, inner, outer, outer)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(choices, key = { _, it -> it.id }) { _, choice ->
                    val selected = choice.id == page.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(inner))
                            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
                            .clickable { onSelect(choice) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            choice.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                        )
                        if (selected) Icon(painterResource(R.drawable.ic_check), null, tint = scheme.onSecondaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun MutableInteractionSource.expansion(): Float {
    val pressed by collectIsPressedAsState()
    val value by animateFloatAsState(
        if (pressed) 0.15f else 0f,
        motionSpring(dampingRatio = 0.9f, stiffness = 1400f),
        label = "share-action-width",
    )
    return value
}

@Composable
private fun RowScope.ShareAction(
    source: MutableInteractionSource,
    width: Float,
    icon: Int,
    label: Int,
    enabled: Boolean,
    first: Boolean = false,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    PressHaptics(source)
    val pressed by source.collectIsPressedAsState()
    val motion = MaterialTheme.motionScheme
    val inner by animateDpAsState(if (pressed) 4.dp else 8.dp, motion.fastSpatialSpec(), label = "share-joint")
    val outer by animateDpAsState(if (pressed) 12.dp else 28.dp, motion.fastSpatialSpec(), label = "share-edge")
    val start = if (first) outer else inner
    val end = if (last) outer else inner
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(label)
    Box(
        Modifier.weight(width).heightIn(min = 56.dp).clip(RoundedCornerShape(start, end, end, start))
            .background(scheme.surfaceContainerHigh)
            .clickable(interactionSource = source, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            icon, label = "share-action",
            transitionSpec = { fadeIn() togetherWith fadeOut() },
        ) {
            Icon(
                painterResource(it), description,
                Modifier.size(24.dp),
                tint = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
            )
        }
    }
}
