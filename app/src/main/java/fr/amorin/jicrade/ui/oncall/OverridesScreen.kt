package fr.amorin.jicrade.ui.oncall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.amorin.jicrade.data.repo.ScheduleOverride
import fr.amorin.jicrade.ui.common.EmptyState
import fr.amorin.jicrade.ui.common.relativeIn
import fr.amorin.jicrade.ui.theme.personColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverridesScreen(onBack: () -> Unit, vm: OverridesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editor by remember { mutableStateOf<OverrideDraft?>(null) }
    val look = PeopleLook(state.accountId, state.names) { personColors[state.colors[it] ?: 0] }
    val now = System.currentTimeMillis()
    val (active, upcoming) = state.overrides.partition { it.start <= now }
    val rotations = state.rotations
    fun status(o: ScheduleOverride, timing: String) =
        if (rotations.size > 1 || o.rotationIds.isNotEmpty()) "${rotationLabel(o.rotationIds, rotations)} · $timing" else timing

    LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar(it); vm.clearError() } }
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        vm.clearNotice()
        val result = snackbar.showSnackbar(notice.text, actionLabel = notice.undo?.let { "Undo" }, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = {
                    Column {
                        Text("Overrides")
                        Text(state.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val start = nextFullHour()
                    editor = OverrideDraft(who = Who.Unset, start = start, end = start + 8 * 3_600_000L)
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New override") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        PullToRefreshBox(isRefreshing = state.loading, onRefresh = vm::load, modifier = Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (!state.loading && state.overrides.isEmpty()) {
                    item { EmptyState("No overrides", "Tap a shift in the schedule, or use New override", Modifier.fillParentMaxSize()) }
                }
                if (active.isNotEmpty()) item { Header("Now") }
                items(active, key = { it.alias }) { o ->
                    OverrideRow(o, look, status(o, "ends ${relativeIn(o.end, now)}"), onEdit = { editor = o.toDraft() }, onRemove = { vm.remove(o) })
                }
                if (upcoming.isNotEmpty()) item { Header("Upcoming") }
                items(upcoming, key = { it.alias }) { o ->
                    OverrideRow(o, look, status(o, "starts ${relativeIn(o.start, now)}"), onEdit = { editor = o.toDraft() }, onRemove = { vm.remove(o) })
                }
            }
        }
    }

    editor?.let { draft ->
        OverrideEditorDialog(
            initial = draft,
            look = look,
            people = state.people,
            rotations = state.rotations,
            busy = state::busy,
            onSave = { vm.save(it); editor = null },
            onDismiss = { editor = null },
        )
    }
}

private fun ScheduleOverride.toDraft() = OverrideDraft(
    who = responderId?.let { Who.User(it) } ?: Who.NoOne,
    start = start,
    end = end,
    alias = alias,
    rotationIds = rotationIds,
)

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun OverrideRow(o: ScheduleOverride, look: PeopleLook, status: String, onEdit: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val who = o.responderId?.let { Who.User(it) } ?: Who.NoOne
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (o.responderId != null) Avatar(look.name(o.responderId), look.color(o.responderId), 40)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                look.label(who) + " on call",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (o.responderId == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(formatRange(o.start, o.end), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More actions") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(
                    text = { Text("Remove override", color = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
