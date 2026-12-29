package id.nggr.familycontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.nggr.familycontrol.AppViewModel
import id.nggr.familycontrol.FormStatus
import id.nggr.familycontrol.R
import id.nggr.familycontrol.RoleController
import id.nggr.familycontrol.domain.AuditType
import id.nggr.familycontrol.domain.InvitationLedger
import id.nggr.familycontrol.domain.Role

@Composable
fun AuditScreen(controller: RoleController, onBack: () -> Unit) {
    val events by controller.audit.collectAsStateWithLifecycle()
    Page(stringResource(R.string.audit_title), onBack = onBack) {
        LoadContent(events) { list ->
            Panel {
                list.forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(event.type.label), style = MaterialTheme.typography.bodyLarge)
                        Note(
                            stringResource(
                                R.string.audit_row,
                                event.actor,
                                event.at.dateTimeLabel(controller.clock),
                            ),
                        )
                    }
                }
            }
        }
    }
}

private val AuditType.label: Int
    get() = when (this) {
        AuditType.DEVICE_PAIRED -> R.string.audit_paired
        AuditType.DEVICE_UNLINKED -> R.string.audit_unlinked
        AuditType.POLICY_CHANGED -> R.string.audit_policy
        AuditType.SHARING_REQUESTED -> R.string.audit_requested
        AuditType.SHARING_DECLINED -> R.string.audit_declined
    }

/** The only screen that can leave a role. */
@Composable
fun ResetScreen(role: Role, form: FormStatus, viewModel: AppViewModel) {
    var code by rememberSaveable { mutableStateOf("") }
    val isChild = role == Role.CHILD
    Page(
        stringResource(R.string.reset_title),
        stringResource(if (isChild) R.string.reset_child_body else R.string.reset_parent_body),
        viewModel::back,
    ) {
        if (isChild) {
            CodeField(code, stringResource(R.string.approval_code)) { code = it }
            viewModel.demo?.let { Note(stringResource(R.string.reset_demo_hint, it.approvalCode)) }
        }
        form.error?.let { ErrorNote(stringResource(it)) }
        WideButton(
            stringResource(R.string.reset_action),
            !isChild || InvitationLedger.isWellFormed(code),
            form.busy,
        ) { viewModel.reset(code) }
    }
}
