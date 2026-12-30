package id.nggr.familycontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.nggr.familycontrol.AppViewModel
import id.nggr.familycontrol.FormStatus
import id.nggr.familycontrol.ParentController
import id.nggr.familycontrol.R
import id.nggr.familycontrol.domain.BedtimeWindow
import id.nggr.familycontrol.domain.Destination
import id.nggr.familycontrol.domain.DeviceOverview
import id.nggr.familycontrol.domain.DeviceStatus
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Freshness
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.launch

@Composable
fun ParentScreen(
    destination: Destination,
    session: SessionState.Active,
    controller: ParentController,
    form: FormStatus,
    viewModel: AppViewModel,
) {
    when (destination) {
        Destination.PARENT_HOME -> ParentHome(controller)
        Destination.PARENT_ACTIVITY -> ParentActivity(controller)
        Destination.PARENT_RULES -> ParentRules(controller)
        Destination.PARENT_SETTINGS -> ParentSettings(session, viewModel)
        Destination.PARENT_PAIRING -> ParentPairing(controller, viewModel)
        Destination.PARENT_DEVICES -> ParentDevices(controller, viewModel)
        Destination.PARENT_PRIVACY -> Page(
            stringResource(R.string.privacy_title),
            stringResource(R.string.phase_note),
            viewModel::back,
        ) {
            DataDisclosure()
            Note(stringResource(R.string.retention))
        }
        Destination.PARENT_AUDIT -> AuditScreen(controller, viewModel::back)
        Destination.PARENT_RESET -> ResetScreen(Role.PARENT, form, viewModel)
        Destination.PARENT_DELETE -> ParentDelete(form, viewModel)
        // Child destinations are unreachable here: AccessGuard rejects them.
        else -> Unit
    }
}

/** Loads devices, offers the child switcher and shows [content] for the selected child. */
@Composable
private fun SelectedDevice(
    controller: ParentController,
    content: @Composable (DeviceOverview) -> Unit,
) {
    val devices by controller.devices.collectAsStateWithLifecycle()
    val selectedId by controller.selectedDevice.collectAsStateWithLifecycle()
    LoadContent(devices) { list ->
        val selected = list.find { it.status.id == selectedId } ?: list.firstOrNull()
        if (selected == null) {
            LoadContent<Unit>(Load.Empty) {}
            return@LoadContent
        }
        if (list.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (device in list) {
                    FilterChip(
                        selected = device == selected,
                        onClick = { controller.select(device.status.id) },
                        label = { Text(device.status.childName) },
                    )
                }
            }
        }
        // Never carry one child's rules or edits over to another.
        key(selected.status.id) { content(selected) }
    }
}

@Composable
private fun ParentHome(controller: ParentController) = Page(stringResource(R.string.tab_home)) {
    SelectedDevice(controller) { device ->
        val status = device.status
        val policy by remember(status.id) { controller.policy(status.id) }
            .collectAsStateWithLifecycle(FamilyPolicy(0, null, null))
        LoadContent(device.usage) { TodayPanel(it, policy) }
        Panel {
            FactRow(
                stringResource(R.string.last_updated),
                relativeTime(status.lastSync, controller.clock),
            )
            FactRow(
                stringResource(R.string.battery),
                status.batteryPercent?.let { stringResource(R.string.percent, it) }
                    ?: stringResource(R.string.unknown),
            )
            FactRow(stringResource(R.string.next_bedtime), policy.bedtime.label())
            if (Freshness.of(status.lastSync, controller.clock.instant()) != Freshness.RECENT) {
                Note(stringResource(R.string.freshness_delayed))
            }
        }
    }
    NotAvailable(R.string.not_available_parent)
}

@Composable
fun NotAvailable(body: Int) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(stringResource(R.string.not_available_title))
    Note(stringResource(body))
}

@Composable
fun BedtimeWindow?.label(): String =
    if (this == null) {
        stringResource(R.string.none_set)
    } else {
        stringResource(R.string.range, start.label(), end.label())
    }

@Composable
private fun ParentActivity(controller: ParentController) = Page(stringResource(R.string.tab_activity)) {
    SelectedDevice(controller) { device ->
        LoadContent(device.usage) { report ->
            Panel {
                SectionTitle(stringResource(R.string.seven_days))
                report.dailyAverage?.let { Note(stringResource(R.string.daily_average, it.label())) }
                WeekChart(report)
                if (report.days.any { it.usage == null }) Note(stringResource(R.string.missing_days))
            }
            Panel {
                SectionTitle(stringResource(R.string.per_app))
                for (app in report.byApp) FactRow(app.displayName, app.foreground.label())
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Note(stringResource(R.string.estimate_note))
            }
        }
    }
}

@Composable
private fun ParentRules(controller: ParentController) = Page(stringResource(R.string.tab_rules)) {
    SelectedDevice(controller) { device ->
        val id = device.status.id
        val saved by remember(id) { controller.policy(id) }.collectAsStateWithLifecycle(null)
        Note(stringResource(R.string.rules_for, device.status.childName))
        saved?.let { RulesEditor(id, it, controller) }
    }
}

private val DefaultBedtime = BedtimeWindow(LocalTime.of(21, 0), LocalTime.of(5, 30))
private const val BEDTIME_STEP_MINUTES = 30L

@Composable
private fun RulesEditor(deviceId: String, saved: FamilyPolicy, controller: ParentController) {
    var draft by remember(deviceId, saved) { mutableStateOf(saved) }
    // Survives the reload that follows a successful save.
    var result by remember(deviceId) { mutableStateOf<Boolean?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val edit = { policy: FamilyPolicy ->
        draft = policy
        result = null
    }

    Panel {
        val limit = draft.dailyLimit
        ToggleRow(stringResource(R.string.daily_limit), limit != null) { on ->
            edit(draft.copy(dailyLimit = if (on) Duration.ofHours(2) else null))
        }
        if (limit != null) {
            Stepper(
                stringResource(R.string.daily_limit),
                limit.label(),
                onDecrease = { edit(draft.copy(dailyLimit = limit - FamilyPolicy.LIMIT_STEP)) }
                    .takeIf { limit > FamilyPolicy.MIN_LIMIT },
                onIncrease = { edit(draft.copy(dailyLimit = limit + FamilyPolicy.LIMIT_STEP)) }
                    .takeIf { limit < FamilyPolicy.MAX_LIMIT },
            )
        }
    }
    Panel {
        val bedtime = draft.bedtime
        ToggleRow(stringResource(R.string.bedtime), bedtime != null) { on ->
            edit(draft.copy(bedtime = if (on) DefaultBedtime else null))
        }
        if (bedtime != null) {
            TimeStepper(stringResource(R.string.bedtime_start), bedtime.start, bedtime.end) {
                edit(draft.copy(bedtime = bedtime.copy(start = it)))
            }
            TimeStepper(stringResource(R.string.bedtime_end), bedtime.end, bedtime.start) {
                edit(draft.copy(bedtime = bedtime.copy(end = it)))
            }
        }
    }
    Note(stringResource(R.string.rules_advisory_parent))
    when (result) {
        true -> Text(stringResource(R.string.rules_saved), color = MaterialTheme.colorScheme.primary)
        false -> ErrorNote(stringResource(R.string.rules_failed))
        null -> Unit
    }
    WideButton(stringResource(R.string.save_rules), draft != saved, saving) {
        saving = true
        scope.launch {
            result = controller.savePolicy(deviceId, draft)
            saving = false
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(checked, role = SemanticsRole.Switch, onValueChange = onChange),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Switch(checked, onCheckedChange = null)
}

/** A null callback disables that direction. */
@Composable
private fun Stepper(
    name: String,
    value: String,
    onDecrease: (() -> Unit)?,
    onIncrease: (() -> Unit)?,
) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    FilledTonalIconButton({ onDecrease?.invoke() }, enabled = onDecrease != null) {
        Icon(AppIcons.Minus, stringResource(R.string.decrease, name))
    }
    Text(
        value,
        Modifier.weight(1f),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
    )
    FilledTonalIconButton({ onIncrease?.invoke() }, enabled = onIncrease != null) {
        Icon(AppIcons.Plus, stringResource(R.string.increase, name))
    }
}

/** Skips [other], because a bedtime cannot start and end at the same time. */
@Composable
private fun TimeStepper(
    name: String,
    value: LocalTime,
    other: LocalTime,
    onChange: (LocalTime) -> Unit,
) {
    fun step(minutes: Long): LocalTime {
        val next = value.plusMinutes(minutes)
        return if (next == other) next.plusMinutes(minutes) else next
    }
    Note(name)
    Stepper(
        name,
        value.label(),
        onDecrease = { onChange(step(-BEDTIME_STEP_MINUTES)) },
        onIncrease = { onChange(step(BEDTIME_STEP_MINUTES)) },
    )
}

@Composable
private fun ParentSettings(session: SessionState.Active, viewModel: AppViewModel) =
    Page(stringResource(R.string.tab_settings)) {
        Panel {
            FactRow(stringResource(R.string.active_role), stringResource(R.string.role_parent))
            FactRow(stringResource(R.string.account), session.binding.displayName)
        }
        Panel {
            LinkRow(stringResource(R.string.pair_device), { viewModel.open(Destination.PARENT_PAIRING) })
            LinkRow(stringResource(R.string.devices_title), { viewModel.open(Destination.PARENT_DEVICES) })
            LinkRow(stringResource(R.string.privacy_title), { viewModel.open(Destination.PARENT_PRIVACY) })
            LinkRow(stringResource(R.string.audit_title), { viewModel.open(Destination.PARENT_AUDIT) })
            LinkRow(
                stringResource(R.string.reset_open),
                { viewModel.open(Destination.PARENT_RESET) },
                MaterialTheme.colorScheme.error,
            )
            LinkRow(
                stringResource(R.string.delete_title),
                { viewModel.open(Destination.PARENT_DELETE) },
                MaterialTheme.colorScheme.error,
            )
        }
    }

@Composable
private fun ParentDelete(form: FormStatus, viewModel: AppViewModel) {
    var confirming by remember { mutableStateOf(false) }
    Page(
        stringResource(R.string.delete_title),
        stringResource(R.string.delete_body),
        viewModel::back,
    ) {
        Panel {
            BulletRow(
                AppIcons.Minus, stringResource(R.string.delete_devices), MaterialTheme.colorScheme.error,
            )
            BulletRow(
                AppIcons.Minus, stringResource(R.string.delete_usage), MaterialTheme.colorScheme.error,
            )
            BulletRow(
                AppIcons.Minus, stringResource(R.string.delete_account), MaterialTheme.colorScheme.error,
            )
        }
        Note(stringResource(R.string.delete_app_note))
        form.error?.let { ErrorNote(stringResource(it)) }
        WideButton(stringResource(R.string.delete_action), busy = form.busy) { confirming = true }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        viewModel.deleteFamily()
                    },
                ) {
                    Text(
                        stringResource(R.string.delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** A one-time code, large enough to read from the other phone. */
@Composable
private fun CodePanel(code: String, expiresAt: Instant, controller: ParentController) =
    Panel(MaterialTheme.colorScheme.primaryContainer) {
        Text(
            code.chunked(3).joinToString(" "),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            stringResource(R.string.code_valid_until, expiresAt.timeLabel(controller.clock)),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }

@Composable
private fun ParentPairing(controller: ParentController, viewModel: AppViewModel) {
    val invitation by controller.invitation.collectAsStateWithLifecycle()
    val busy by controller.busy.collectAsStateWithLifecycle()
    val failed by controller.requestFailed.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { controller.clearRequestError() }
    Page(
        stringResource(R.string.pair_device),
        stringResource(R.string.pair_device_body),
        viewModel::back,
    ) {
        invitation?.let { CodePanel(it.code, it.expiresAt, controller) }
        if (viewModel.demo != null) Note(stringResource(R.string.code_demo_note))
        if (failed) ErrorNote(stringResource(R.string.request_failed))
        WideButton(
            stringResource(R.string.create_code),
            busy = busy,
            onClick = controller::createInvitation,
        )
    }
}

@Composable
private fun ParentDevices(controller: ParentController, viewModel: AppViewModel) {
    val devices by controller.devices.collectAsStateWithLifecycle()
    val unlinkCode by controller.unlinkCode.collectAsStateWithLifecycle()
    val busy by controller.busy.collectAsStateWithLifecycle()
    val failed by controller.requestFailed.collectAsStateWithLifecycle()
    var revoking by remember { mutableStateOf<DeviceStatus?>(null) }
    LaunchedEffect(Unit) { controller.clearRequestError() }
    Page(
        stringResource(R.string.devices_title),
        stringResource(R.string.devices_body),
        viewModel::back,
    ) {
        if (failed) ErrorNote(stringResource(R.string.request_failed))
        LoadContent(devices) { list ->
            for (device in list) key(device.status.id) {
                val status = device.status
                Panel {
                    SectionTitle(status.childName)
                    Note(status.model)
                    unlinkCode?.takeIf { it.deviceId == status.id }
                        ?.let { CodePanel(it.code, it.expiresAt, controller) }
                    OutlinedButton(
                        onClick = { controller.createUnlinkCode(status.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = !busy,
                    ) { Text(stringResource(R.string.create_unlink_code)) }
                    TextButton(
                        onClick = { revoking = status },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = !busy,
                    ) {
                        Text(
                            stringResource(R.string.revoke_device),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
    revoking?.let { status ->
        AlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text(stringResource(R.string.revoke_title, status.childName)) },
            text = { Text(stringResource(R.string.revoke_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revoking = null
                        controller.revokeDevice(status.id)
                    },
                ) {
                    Text(
                        stringResource(R.string.revoke_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { revoking = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
