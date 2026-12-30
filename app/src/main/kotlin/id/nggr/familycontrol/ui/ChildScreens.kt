package id.nggr.familycontrol.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.nggr.familycontrol.AppViewModel
import id.nggr.familycontrol.ChildController
import id.nggr.familycontrol.FormStatus
import id.nggr.familycontrol.R
import id.nggr.familycontrol.domain.ChildOverview
import id.nggr.familycontrol.domain.Destination
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.UsageReport
import id.nggr.familycontrol.domain.evaluate
import java.time.LocalTime

@Composable
fun ChildScreen(
    destination: Destination,
    session: SessionState.Active,
    controller: ChildController,
    form: FormStatus,
    viewModel: AppViewModel,
) {
    val overview by controller.overview.collectAsStateWithLifecycle()
    when (destination) {
        Destination.CHILD_HOME -> ChildHome(overview, controller, form, viewModel)
        Destination.CHILD_RULES -> ChildRules(overview, controller)
        Destination.CHILD_PRIVACY -> ChildPrivacy(session, overview, viewModel)
        Destination.CHILD_AUDIT -> AuditScreen(controller, viewModel::back)
        Destination.CHILD_RESET -> ResetScreen(Role.CHILD, form, viewModel)
        // Parent destinations are unreachable here: AccessGuard rejects them.
        else -> Unit
    }
}

@Composable
private fun ChildHome(
    load: Load<ChildOverview>,
    controller: ChildController,
    form: FormStatus,
    viewModel: AppViewModel,
) =
    Page(stringResource(R.string.tab_home)) {
        if (viewModel.readsUsage && load !is Load.AccessEnded) NotificationRequest(viewModel::refreshMonitoring)
        val syncFailed by controller.syncFailed.collectAsStateWithLifecycle()
        LoadContent(load) { overview ->
            Panel {
                SectionTitle(stringResource(R.string.monitoring_on))
                Note(stringResource(R.string.guardian_sees, overview.guardianName))
                FactRow(
                    stringResource(R.string.last_updated),
                    relativeTime(overview.lastSync, controller.clock),
                )
                OutlinedButton(
                    onClick = controller::syncNow,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.sync_now)) }
                if (syncFailed) ErrorNote(stringResource(R.string.sync_failed))
            }
            LoadContent(overview.usage) { TodayPanel(it, overview.policy) }
            if (viewModel.readsUsage) {
                UsageAccessRequest(overview.usage is Load.PermissionMissing, controller::syncNow)
            }
        }
        if (load is Load.AccessEnded) {
            form.error?.let { ErrorNote(stringResource(it)) }
            // No code is needed: the server confirms that this phone is already unlinked.
            WideButton(stringResource(R.string.pair_again), busy = form.busy) { viewModel.reset("") }
        }
        SectionTitle(stringResource(R.string.sharing_inactive))
        Note(stringResource(R.string.not_available_child))
    }

@Composable
private fun ChildRules(load: Load<ChildOverview>, controller: ChildController) =
    Page(stringResource(R.string.tab_rules)) {
        LoadContent(load) { overview ->
            val policy = overview.policy
            val used = (overview.usage as? Load.Ready<UsageReport>)?.value?.today?.total
            val status = policy.evaluate(used, LocalTime.now(controller.clock))
            val remaining = status.remaining
            if (status.limitReached || status.isBedtime || remaining != null) {
                Panel(MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        when {
                            status.isBedtime -> stringResource(R.string.bedtime_now)
                            remaining != null && !status.limitReached ->
                                stringResource(R.string.remaining, remaining.label())
                            else -> stringResource(R.string.limit_reached)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Panel {
                FactRow(
                    stringResource(R.string.daily_limit),
                    policy.dailyLimit?.label() ?: stringResource(R.string.none_set),
                )
                FactRow(stringResource(R.string.bedtime), policy.bedtime.label())
            }
        }
        Note(stringResource(R.string.rules_advisory_child))
    }

@Composable
private fun ChildPrivacy(
    session: SessionState.Active,
    load: Load<ChildOverview>,
    viewModel: AppViewModel,
) = Page(stringResource(R.string.privacy_title), stringResource(R.string.phase_note)) {
    Panel {
        FactRow(stringResource(R.string.active_role), stringResource(R.string.role_child))
        FactRow(stringResource(R.string.account), session.binding.displayName)
        (load as? Load.Ready)?.let {
            FactRow(stringResource(R.string.linked_guardian), it.value.guardianName)
        }
    }
    DataDisclosure()
    Note(stringResource(R.string.retention))
    Panel {
        LinkRow(stringResource(R.string.audit_title), { viewModel.open(Destination.CHILD_AUDIT) })
        LinkRow(
            stringResource(R.string.reset_open),
            { viewModel.open(Destination.CHILD_RESET) },
            MaterialTheme.colorScheme.error,
        )
    }
}
