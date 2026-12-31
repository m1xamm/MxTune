@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package mxtune.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.HazeState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mxtune.app.BuildConfig
import mxtune.app.R
import mxtune.app.ui.GlassBottomSheet
import mxtune.app.ui.PressHaptics
import mxtune.app.update.InvalidUpdate
import mxtune.app.update.UpdateCheck
import mxtune.app.update.checkForUpdate
import mxtune.app.update.downloadUpdate
import mxtune.app.update.installUpdate

private const val UpdateCheckIntervalMillis = 15 * 60 * 1000L
private val ReleaseNoteHeading = Regex("""#{1,6} .+""")

internal sealed interface UpdateDownload {
    data class Running(val percent: Int) : UpdateDownload
    data class Failed(val message: Int) : UpdateDownload
    data class Ready(val file: File, val message: Int? = null) : UpdateDownload
}

internal class AppUpdates(
    private val context: Context,
    private val scope: CoroutineScope,
    private val lifecycle: Lifecycle,
) {
    var sheetOpen by mutableStateOf(false)
        private set
    var check by mutableStateOf<UpdateCheck?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var checkFailed by mutableStateOf(false)
        private set
    var download by mutableStateOf<UpdateDownload?>(null)
        private set

    val offer: UpdateCheck.Available? get() = check as? UpdateCheck.Available

    private var lastCheckAt: Long? = null

    fun open() {
        sheetOpen = true
        checkAutomatically()
    }

    fun close() {
        sheetOpen = false
    }

    fun checkAutomatically() {
        val previous = lastCheckAt
        if (previous == null || SystemClock.elapsedRealtime() - previous >= UpdateCheckIntervalMillis) {
            refresh()
        }
    }

    fun refresh() {
        if (checking || download is UpdateDownload.Running || download is UpdateDownload.Ready) return
        lastCheckAt = SystemClock.elapsedRealtime()
        checking = true
        checkFailed = false
        scope.launch {
            try {
                val result = checkForUpdate()
                if (result != check) download = null
                check = result
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                checkFailed = true
            } finally {
                checking = false
            }
        }
    }

    fun startDownload() {
        val release = offer ?: return
        if (checking || download is UpdateDownload.Running || download is UpdateDownload.Ready) return
        download = UpdateDownload.Running(0)
        scope.launch {
            try {
                val file = downloadUpdate(context, release.apk) { percent ->
                    scope.launch {
                        if (download is UpdateDownload.Running) download = UpdateDownload.Running(percent)
                    }
                }
                val permissionMessage = if (context.packageManager.canRequestPackageInstalls()) null else R.string.update_permission
                download = UpdateDownload.Ready(file, permissionMessage)
                if (permissionMessage == null && sheetOpen && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    install()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: InvalidUpdate) {
                download = UpdateDownload.Failed(R.string.update_invalid)
            } catch (_: Exception) {
                download = UpdateDownload.Failed(R.string.update_failed)
            }
        }
    }

    fun install() {
        val ready = download as? UpdateDownload.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            download = ready.copy(message = R.string.update_permission)
            return
        }
        try {
            installUpdate(context, ready.file)
            download = ready.copy(message = null)
        } catch (_: Exception) {
            installFailed()
        }
    }

    fun installFailed() {
        val ready = download as? UpdateDownload.Ready ?: return
        download = ready.copy(message = R.string.update_install_failed)
    }
}

@Composable
internal fun rememberAppUpdates(): AppUpdates {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val updates = remember(context, scope, lifecycle) { AppUpdates(context, scope, lifecycle) }
    LaunchedEffect(updates, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                updates.checkAutomatically()
                delay(UpdateCheckIntervalMillis)
            }
        }
    }
    return updates
}

@Composable
internal fun UpdateSection(onUpdates: () -> Unit, updateVersion: String?, onReport: () -> Unit) {
    val height = ButtonDefaults.MediumContainerHeight
    val report = stringResource(R.string.about_report)
    val colors = MaterialTheme.colorScheme
    val reportInteraction = remember { MutableInteractionSource() }
    val reportPressed by reportInteraction.collectIsPressedAsState()
    val reportCorner by animateDpAsState(
        targetValue = if (reportPressed) 12.dp else height / 2,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "report-button-shape",
    )
    val updateStatus = updateVersion?.let { stringResource(R.string.update_available_badge, it) }
    PressHaptics(reportInteraction)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            UpdateButton(
                stringResource(R.string.update_title),
                onUpdates,
                Modifier.fillMaxWidth().semantics {
                    if (updateStatus != null) stateDescription = updateStatus
                },
            )
            if (updateVersion != null) {
                Badge(
                    Modifier.align(Alignment.TopEnd).padding(end = 4.dp).offset(y = (-4).dp).size(8.dp),
                    containerColor = colors.primary,
                )
            }
        }
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(report) } },
            state = rememberTooltipState(),
        ) {
            FilledTonalIconButton(
                onClick = onReport,
                interactionSource = reportInteraction,
                modifier = Modifier.size(height),
                shape = RoundedCornerShape(reportCorner),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colors.surfaceContainerHighest, contentColor = colors.primary,
                ),
            ) {
                Icon(painterResource(R.drawable.ic_bug_report), report, Modifier.size(24.dp))
            }
        }
    }
}

@Composable
internal fun AppUpdateSheet(updates: AppUpdates, hazeState: HazeState) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updates.install()
    }
    val offer = updates.offer
    val transfer = updates.download
    val version = offer?.apk?.version ?: BuildConfig.VERSION_NAME
    val size = offer?.let { Formatter.formatShortFileSize(context, it.apk.size) }
    val notes = (offer?.notes ?: (updates.check as? UpdateCheck.Current)?.notes).orEmpty().ifBlank {
        if (offer == null && version == "1.0.0") stringResource(R.string.update_notes_1_0_0)
        else stringResource(R.string.update_notes_missing)
    }
    val message = when (transfer) {
        is UpdateDownload.Failed -> transfer.message
        is UpdateDownload.Ready -> transfer.message
        is UpdateDownload.Running -> null
        null -> when {
            offer != null || updates.checking -> null
            updates.checkFailed -> R.string.update_check_failed
            updates.check is UpdateCheck.Current -> R.string.update_current
            updates.check is UpdateCheck.MissingApk -> R.string.update_apk_missing
            else -> R.string.update_no_releases
        }
    }

    GlassBottomSheet(
        hazeState = hazeState,
        title = stringResource(R.string.update_title),
        onDismiss = updates::close,
        scrollContent = false,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UpdateVersionHeader(version, size, message.takeIf { transfer == null })
            ReleaseNotes(notes, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message != null && transfer != null) UpdateMessage(message)
                when {
                    transfer is UpdateDownload.Running -> UpdateProgress(transfer.percent)
                    updates.checking -> UpdateProgress()
                    transfer is UpdateDownload.Ready -> UpdateButton(
                        stringResource(R.string.update_install),
                        onClick = {
                            if (context.packageManager.canRequestPackageInstalls()) {
                                updates.install()
                            } else {
                                try {
                                    permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                                } catch (_: RuntimeException) {
                                    updates.installFailed()
                                }
                            }
                        },
                    )
                    offer != null -> UpdateButton(
                        stringResource(R.string.update_download),
                        updates::startDownload,
                    )
                    else -> UpdateButton(stringResource(R.string.about_check_updates), updates::refresh)
                }
            }
        }
    }
}

@Composable
private fun UpdateVersionHeader(version: String, size: String?, message: Int?) {
    val colors = MaterialTheme.colorScheme
    val containerColor = if (colors.surface.luminance() < 0.5f) colors.surfaceContainerHigh else colors.surfaceContainerLowest
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = cardClusterShape(top = true, bottom = size == null),
                color = containerColor,
                contentColor = colors.onSurface,
            ) {
                Box(
                    Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        stringResource(R.string.update_version, version),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            if (size != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = cardClusterShape(top = false, bottom = true),
                    color = containerColor,
                    contentColor = colors.onSurface,
                ) {
                    Row(
                        Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.update_file_size),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(size, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (message != null) UpdateMessage(message)
    }
}

@Composable
private fun ReleaseNotes(notes: String, modifier: Modifier) {
    val headingStyle = MaterialTheme.typography.titleSmall.toSpanStyle()
    val formatted = remember(notes, headingStyle) {
        buildAnnotatedString {
            notes.lineSequence().forEachIndexed { index, line ->
                if (index > 0) append('\n')
                when {
                    line.matches(ReleaseNoteHeading) -> withStyle(headingStyle) { append(line.substringAfter(' ')) }
                    line.startsWith("- ") || line.startsWith("* ") -> append("• " + line.drop(2))
                    else -> append(line)
                }
            }
        }
    }
    Text(
        formatted,
        modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun UpdateMessage(message: Int) {
    Text(
        stringResource(message),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UpdateProgress(percent: Int? = null) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            if (percent == null) stringResource(R.string.update_checking) else stringResource(R.string.update_downloading, percent),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (percent == null) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearWavyProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UpdateButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val height = ButtonDefaults.MediumContainerHeight
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    PressHaptics(interaction)
    val corner by animateDpAsState(
        targetValue = if (pressed) 12.dp else height / 2,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "update-button-shape",
    )
    Button(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.heightIn(min = height),
        shape = RoundedCornerShape(corner),
        contentPadding = ButtonDefaults.contentPaddingFor(height),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}
