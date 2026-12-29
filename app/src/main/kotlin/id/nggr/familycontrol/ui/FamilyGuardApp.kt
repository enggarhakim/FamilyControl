package id.nggr.familycontrol.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.nggr.familycontrol.AppUi
import id.nggr.familycontrol.AppViewModel
import id.nggr.familycontrol.ChildController
import id.nggr.familycontrol.DemoControls
import id.nggr.familycontrol.DemoScenario
import id.nggr.familycontrol.ParentController
import id.nggr.familycontrol.R
import id.nggr.familycontrol.domain.Destination
import id.nggr.familycontrol.domain.NavStack
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState

@Composable
fun FamilyGuardApp(viewModel: AppViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            viewModel.demo?.let { DemoBanner(it) }
            Box(Modifier.weight(1f)) { SessionContent(ui, viewModel) }
        }
    }
}

@Composable
private fun SessionContent(ui: AppUi, viewModel: AppViewModel) {
    val toPicker = { viewModel.send(SessionEvent.BackToRolePicker) }
    when (val session = ui.session) {
        null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        SessionState.ChoosingRole ->
            RolePickerScreen { viewModel.send(SessionEvent.PickRole(it)) }
        is SessionState.Onboarding -> {
            BackHandler(onBack = toPicker)
            DisclosureScreen(
                session.role,
                onAccept = { viewModel.send(SessionEvent.AcceptDisclosure) },
                onBack = toPicker,
            )
        }
        is SessionState.Enrolling -> {
            BackHandler(onBack = toPicker)
            when (session.role) {
                Role.PARENT -> GuardianSignInScreen(viewModel, ui.form)
                Role.CHILD -> ChildPairingScreen(viewModel, ui.form)
            }
        }
        is SessionState.Active -> ActiveContent(session, ui, viewModel)
    }
}

@Composable
private fun ActiveContent(session: SessionState.Active, ui: AppUi, viewModel: AppViewModel) {
    val nav = ui.nav ?: return
    val controller = ui.controller
    BackHandler(nav.canGoBack, viewModel::back)
    NavigationFrame(session.role, nav, viewModel::open) {
        // Remember scroll position and form input per screen.
        val holder = rememberSaveableStateHolder()
        holder.SaveableStateProvider(nav.current.name) {
            when (controller) {
                is ParentController -> ParentScreen(nav.current, session, controller, ui.form, viewModel)
                is ChildController -> ChildScreen(nav.current, session, controller, ui.form, viewModel)
                null -> Page(stringResource(R.string.app_name)) {
                    Panel { Text(stringResource(R.string.unconfigured)) }
                }
            }
        }
    }
}

private val Destination.tab: Pair<ImageVector, Int>
    get() = when (this) {
        Destination.PARENT_ACTIVITY -> AppIcons.Chart to R.string.tab_activity
        Destination.PARENT_RULES, Destination.CHILD_RULES -> AppIcons.Clock to R.string.tab_rules
        Destination.PARENT_SETTINGS -> AppIcons.Tune to R.string.tab_settings
        Destination.CHILD_PRIVACY -> AppIcons.Shield to R.string.tab_privacy
        else -> AppIcons.Home to R.string.tab_home
    }

/** Bottom bar on phones, side rail on wide screens. */
@Composable
private fun NavigationFrame(
    role: Role,
    nav: NavStack,
    onOpen: (Destination) -> Unit,
    content: @Composable () -> Unit,
) {
    val tabs = Destination.tabsOf(role)
    val selected = nav.entries.last { it.isTab }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            Row {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    for (tab in tabs) key(tab) {
                        val (icon, label) = tab.tab
                        NavigationRailItem(
                            selected = tab == selected,
                            onClick = { onOpen(tab) },
                            icon = { Icon(icon, null) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Box(Modifier.weight(1f)) { content() }
            }
        } else {
            Column {
                Box(Modifier.weight(1f)) { content() }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    for (tab in tabs) key(tab) {
                        val (icon, label) = tab.tab
                        NavigationBarItem(
                            selected = tab == selected,
                            onClick = { onOpen(tab) },
                            icon = { Icon(icon, null) },
                            label = { Text(stringResource(label), maxLines = 1) },
                        )
                    }
                }
            }
        }
    }
}

private val DemoScenario.label: Int
    get() = when (this) {
        DemoScenario.NORMAL -> R.string.demo_normal
        DemoScenario.LOADING -> R.string.demo_loading
        DemoScenario.EMPTY -> R.string.demo_empty
        DemoScenario.PERMISSION_MISSING -> R.string.demo_permission
        DemoScenario.OFFLINE -> R.string.demo_offline
        DemoScenario.FAILED -> R.string.demo_failed
    }

/** Always visible in demo builds so sample data cannot be mistaken for a real child's data. */
@Composable
private fun DemoBanner(demo: DemoControls) {
    var open by remember { mutableStateOf(false) }
    val current by demo.scenario.collectAsStateWithLifecycle()
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.demo_banner),
                Modifier.weight(1f).padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { open = true }) { Text(stringResource(R.string.demo_change)) }
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) }
            },
            title = { Text(stringResource(R.string.demo_title)) },
            text = {
                Column {
                    for (scenario in DemoScenario.entries) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                selected = scenario == current,
                                role = SemanticsRole.RadioButton,
                            ) {
                                demo.select(scenario)
                                open = false
                            },
                            Arrangement.spacedBy(12.dp),
                            Alignment.CenterVertically,
                        ) {
                            RadioButton(scenario == current, onClick = null)
                            Text(stringResource(scenario.label))
                        }
                    }
                }
            },
        )
    }
}
