package id.nggr.familycontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.nggr.familycontrol.AppViewModel
import id.nggr.familycontrol.FormStatus
import id.nggr.familycontrol.R
import id.nggr.familycontrol.domain.InvitationLedger
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionEvent

@Composable
fun RolePickerScreen(onPick: (Role) -> Unit) = Page(
    stringResource(R.string.welcome_title),
    stringResource(R.string.welcome_body),
) {
    RoleCard(AppIcons.People, R.string.pick_parent, R.string.pick_parent_body) {
        onPick(Role.PARENT)
    }
    RoleCard(AppIcons.Person, R.string.pick_child, R.string.pick_child_body) {
        onPick(Role.CHILD)
    }
    Note(stringResource(R.string.welcome_note))
}

@Composable
private fun RoleCard(icon: ImageVector, title: Int, body: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(20.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(36.dp), MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Note(stringResource(body))
            }
            Icon(AppIcons.Forward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What is and is not collected. Shown during onboarding and later on the privacy screen. */
@Composable
fun DataDisclosure() {
    val yes = MaterialTheme.colorScheme.primary
    val no = MaterialTheme.colorScheme.onSurfaceVariant
    Panel {
        SectionTitle(stringResource(R.string.collected_title))
        for (id in listOf(R.string.collected_usage, R.string.collected_battery, R.string.collected_sync)) {
            BulletRow(AppIcons.Check, stringResource(id), yes)
        }
    }
    Panel {
        SectionTitle(stringResource(R.string.not_collected_title))
        for (id in listOf(R.string.not_messages, R.string.not_media, R.string.not_location, R.string.not_screen)) {
            BulletRow(AppIcons.Close, stringResource(id), no)
        }
    }
}

@Composable
fun DisclosureScreen(role: Role, onAccept: () -> Unit, onBack: () -> Unit) {
    val isParent = role == Role.PARENT
    var agreed by rememberSaveable { mutableStateOf(false) }
    Page(
        stringResource(if (isParent) R.string.disclosure_parent_title else R.string.disclosure_child_title),
        stringResource(if (isParent) R.string.disclosure_parent_body else R.string.disclosure_child_body),
        onBack,
    ) {
        DataDisclosure()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .toggleable(agreed, role = SemanticsRole.Checkbox) { agreed = it },
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Checkbox(agreed, onCheckedChange = null)
            Text(stringResource(if (isParent) R.string.agree_parent else R.string.agree_child))
        }
        WideButton(stringResource(R.string.continue_action), agreed, onClick = onAccept)
    }
}

/** Digits-only field shared by the invitation and the unlink approval. */
@Composable
fun CodeField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = { text ->
        onChange(text.filter { it in '0'..'9' }.take(InvitationLedger.CODE_LENGTH))
    },
    modifier = Modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = true,
    textStyle = MaterialTheme.typography.headlineSmall,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
)

@Composable
fun GuardianSignInScreen(viewModel: AppViewModel, form: FormStatus) = Page(
    stringResource(R.string.signin_title),
    stringResource(R.string.signin_body),
    onBack = { viewModel.send(SessionEvent.BackToRolePicker) },
) {
    if (viewModel.canEnroll) {
        form.error?.let { ErrorNote(stringResource(it)) }
        WideButton(
            stringResource(R.string.signin_action),
            busy = form.busy,
            onClick = viewModel::signInGuardian,
        )
    } else {
        Panel { Text(stringResource(R.string.unconfigured)) }
    }
}

@Composable
fun ChildPairingScreen(viewModel: AppViewModel, form: FormStatus) {
    var code by rememberSaveable { mutableStateOf("") }
    val guardian = form.guardianName
    Page(
        if (guardian == null) {
            stringResource(R.string.pair_title)
        } else {
            stringResource(R.string.pair_found, guardian)
        },
        stringResource(if (guardian == null) R.string.pair_body else R.string.pair_found_body),
        onBack = { viewModel.send(SessionEvent.BackToRolePicker) },
    ) {
        if (!viewModel.canEnroll) {
            Panel { Text(stringResource(R.string.unconfigured)) }
        } else if (guardian == null) {
            CodeField(code, stringResource(R.string.pair_code)) { code = it }
            viewModel.demo?.let { Note(stringResource(R.string.pair_demo_hint, it.invitationCode)) }
            form.error?.let { ErrorNote(stringResource(it)) }
            WideButton(
                stringResource(R.string.pair_check),
                InvitationLedger.isWellFormed(code),
                form.busy,
            ) { viewModel.checkInvitation(code) }
        } else {
            WideButton(stringResource(R.string.pair_accept), busy = form.busy) {
                viewModel.acceptInvitation(code)
            }
            TextButton(
                onClick = {
                    code = ""
                    viewModel.clearForm()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.pair_reject)) }
        }
    }
}
