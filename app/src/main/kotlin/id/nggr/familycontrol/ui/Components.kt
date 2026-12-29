package id.nggr.familycontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.nggr.familycontrol.R
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.UsageReport

/** Scrolling page with a readable line length on wide screens. */
@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onBack != null) {
                IconButton(onBack, Modifier.padding(start = 0.dp)) {
                    Icon(AppIcons.Back, stringResource(R.string.back))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) Note(subtitle, MaterialTheme.typography.bodyLarge)
            }
            content()
        }
    }
}

@Composable
fun Note(
    text: String,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
) = Text(text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun ErrorNote(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

@Composable
fun SectionTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.semantics { heading() },
)

@Composable
fun Panel(
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, color) {
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), content = content)
}

/** One label with its value. Read as a single item by screen readers. */
@Composable
fun FactRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(16.dp),
    ) {
        Note(label)
        Text(
            value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun BulletRow(icon: ImageVector, text: String, tint: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun LinkRow(text: String, onClick: () -> Unit, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyLarge)
        Icon(AppIcons.Forward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun WideButton(text: String, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = enabled && !busy,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Shows the right message for every state other than data, plus stale data when offline. */
@Composable
fun <T> LoadContent(load: Load<T>, content: @Composable (T) -> Unit) {
    when (load) {
        is Load.Ready -> content(load.value)
        Load.Loading -> {
            val description = stringResource(R.string.state_loading)
            Panel {
                Text(description, style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().semantics { contentDescription = description },
                )
            }
        }
        Load.Empty -> StateMessage(R.string.state_empty_title, R.string.state_empty_body)
        Load.PermissionMissing ->
            StateMessage(R.string.state_permission_title, R.string.state_permission_body)
        Load.Failed -> StateMessage(R.string.state_failed_title, R.string.state_failed_body)
        Load.AccessEnded -> StateMessage(R.string.state_ended_title, R.string.state_ended_body)
        is Load.Offline -> {
            val cached = load.cached
            StateMessage(
                R.string.state_offline_title,
                if (cached == null) R.string.state_offline_body else R.string.state_offline_cached,
            )
            if (cached != null) content(cached)
        }
    }
}

@Composable
private fun StateMessage(title: Int, body: Int) = Panel(MaterialTheme.colorScheme.tertiaryContainer) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
    )
    Text(
        stringResource(body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

/** Today's total as the main figure, with progress towards the limit when there is one. */
@Composable
fun TodayPanel(report: UsageReport, policy: FamilyPolicy) = Panel(
    MaterialTheme.colorScheme.primaryContainer,
) {
    val used = report.today?.total
    val limit = policy.dailyLimit
    val onColor = MaterialTheme.colorScheme.onPrimaryContainer
    Text(stringResource(R.string.used_today), color = onColor)
    if (used == null) {
        Text(
            stringResource(R.string.no_data_today),
            style = MaterialTheme.typography.titleLarge,
            color = onColor,
        )
        return@Panel
    }
    Text(used.label(), style = MaterialTheme.typography.displaySmall, color = onColor)
    if (limit != null) {
        LinearProgressIndicator(
            progress = { (used.toMinutes().toFloat() / limit.toMinutes()).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clearAndSetSemantics {},
            trackColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        Text(stringResource(R.string.of_limit, limit.label()), color = onColor)
    } else {
        Text(stringResource(R.string.no_limit), color = onColor)
    }
}

/** Seven daily bars. A day without data is drawn as a dash, never as a zero bar. */
@Composable
fun WeekChart(report: UsageReport) {
    val longest = report.days.maxOf { it.usage?.total?.toMinutes() ?: 0L }.coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().height(180.dp), Arrangement.spacedBy(8.dp)) {
        report.days.forEachIndexed { index, day ->
            val total = day.usage?.total
            val description = stringResource(
                R.string.day_value,
                day.date.format(DayLongFormat),
                total?.label() ?: stringResource(R.string.no_data),
            )
            val isToday = index == report.days.lastIndex
            Column(
                Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics {
                    contentDescription = description
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) {
                    val shape = RoundedCornerShape(6.dp)
                    if (total == null) {
                        Box(
                            Modifier.width(16.dp).height(3.dp)
                                .background(MaterialTheme.colorScheme.outline, shape),
                        )
                    } else {
                        Box(
                            Modifier.widthIn(max = 36.dp).fillMaxWidth()
                                .fillMaxHeight((total.toMinutes().toFloat() / longest).coerceIn(0.02f, 1f))
                                .background(
                                    if (isToday) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    },
                                    shape,
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(day.date.format(DayShortFormat), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
