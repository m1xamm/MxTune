package mxtune.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mxtune.app.R
import mxtune.app.history.HistoryPeriod
import mxtune.app.history.ListenThreshold
import mxtune.app.history.ListeningHistory
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.DialogButtonPosition
import mxtune.app.ui.MxDialog
import mxtune.app.ui.MxDialogButton

private enum class HistoryDialog { Retention, Clear }

@Composable
internal fun HistorySettingsScreen(openStatistics: () -> Unit) {
    val history = ListeningHistory.get(LocalContext.current)
    val options by history.options.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<HistoryDialog?>(null) }
    SettingsList {
        SettingsRow(
            stringResource(R.string.settings_statistics), stringResource(R.string.settings_statistics_desc),
            R.drawable.ic_statistics, CircleShape, ClusterPosition.Single, openStatistics,
            shape = libraryShape(ClusterPosition.Single), showChevron = true,
        )
        LibraryHeading(R.string.history_listening)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LibrarySwitch(R.string.history_enabled, options.enabled, ClusterPosition.Top, R.string.history_local) {
                history.update(options.copy(enabled = it))
            }
            LibrarySwitch(R.string.history_private, options.privateMode, ClusterPosition.Middle, R.string.history_private_hint) {
                history.update(options.copy(privateMode = it))
            }
            SettingsCard(bottomPadding = 12.dp, shape = libraryShape(ClusterPosition.Bottom)) {
                SettingHeader(stringResource(R.string.history_threshold))
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (threshold in ListenThreshold.entries) {
                        val first = threshold == ListenThreshold.ThirtySeconds
                        val last = threshold == ListenThreshold.Full
                        ConnectedToggleButton(
                            label = when (threshold) {
                                ListenThreshold.ThirtySeconds -> stringResource(R.string.playback_seconds, 30)
                                ListenThreshold.Half -> stringResource(R.string.history_percent, 50)
                                ListenThreshold.Full -> stringResource(R.string.history_percent, 100)
                            },
                            selected = threshold == options.threshold,
                            topStartOuter = first,
                            bottomStartOuter = first,
                            topEndOuter = last,
                            bottomEndOuter = last,
                            modifier = Modifier.weight(1f),
                            onClick = { history.update(options.copy(threshold = threshold)) },
                        )
                    }
                }
            }
        }
        LibraryHeading(R.string.history_storage)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ClusterRow(ClusterPosition.Top, shape = libraryShape(ClusterPosition.Top), onClick = {
                dialog = HistoryDialog.Retention
            }) {
                Column(Modifier.weight(1f)) {
                    SettingHeader(stringResource(R.string.history_retention))
                    LibraryDetail(stringResource(options.retention.label))
                }
                Icon(
                    painterResource(R.drawable.ic_expand_more), null,
                    Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ClusterRow(ClusterPosition.Bottom, shape = libraryShape(ClusterPosition.Bottom), onClick = {
                dialog = HistoryDialog.Clear
            }) {
                Text(
                    stringResource(R.string.history_clear), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error,
                )
                Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
    dialog?.let { action ->
        HistoryPeriodDialog(action, options.retention, dismiss = { dialog = null }) { period ->
            when (action) {
                HistoryDialog.Retention -> history.update(options.copy(retention = period))
                HistoryDialog.Clear -> history.clear(period)
            }
            dialog = null
        }
    }
}

private val HistoryPeriod.label: Int
    get() = when (this) {
        HistoryPeriod.Day -> R.string.history_today
        HistoryPeriod.Week -> R.string.history_week
        HistoryPeriod.Month -> R.string.history_month
        HistoryPeriod.Year -> R.string.history_year
        HistoryPeriod.All -> R.string.history_unlimited
    }

@Composable
private fun HistoryPeriodDialog(
    action: HistoryDialog,
    retention: HistoryPeriod,
    dismiss: () -> Unit,
    confirm: (HistoryPeriod) -> Unit,
) {
    val clear = action == HistoryDialog.Clear
    var period by rememberSaveable(action) { mutableStateOf(if (clear) HistoryPeriod.Day else retention) }
    MxDialog(
        title = stringResource(if (clear) R.string.history_clear_title else R.string.history_retention),
        onDismissRequest = dismiss,
        buttons = {
            MxDialogButton(stringResource(R.string.action_cancel), DialogButtonPosition.Start, dismiss)
            MxDialogButton(
                stringResource(if (clear) R.string.history_clear_action else R.string.action_save),
                DialogButtonPosition.End,
                onClick = { confirm(period) },
                enabled = clear || period != retention,
                contentColor = if (clear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Column(Modifier.selectableGroup()) {
                for (value in HistoryPeriod.entries) {
                    if (!clear && value == HistoryPeriod.Day) continue
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(value == period, role = Role.RadioButton, onClick = { period = value }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = value == period, onClick = null)
                        Text(
                            when {
                                !clear || value == HistoryPeriod.Day -> stringResource(value.label)
                                value == HistoryPeriod.All -> stringResource(R.string.history_all)
                                else -> stringResource(R.string.history_recent_period, stringResource(value.label))
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (clear || period != HistoryPeriod.All) {
                Spacer(Modifier.height(8.dp))
                LibraryDetail(stringResource(if (clear) R.string.history_clear_warning else R.string.history_retention_warning))
            }
        }
    }
}
