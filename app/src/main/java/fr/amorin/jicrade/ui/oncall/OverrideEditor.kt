package fr.amorin.jicrade.ui.oncall

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.amorin.jicrade.data.local.OnCallPeriodEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

sealed interface Who {
    data class User(val id: String) : Who
    data object NoOne : Who
    data object Unset : Who
}

data class OverrideDraft(
    val who: Who,
    val start: Long,
    val end: Long,
    val alias: String? = null,
    val replacing: String? = null,
    val shift: OnCallPeriodEntity? = null,
    val rotationIds: List<String> = emptyList(),
)

data class Rotation(val id: String, val name: String)

fun scheduleRotations(periods: List<OnCallPeriodEntity>): List<Rotation> =
    periods.mapNotNull { p -> p.rotationId?.let { Rotation(it, p.rotationName.ifBlank { "Unnamed rotation" }) } }.distinctBy { it.id }

fun rotationLabel(ids: List<String>, rotations: List<Rotation>): String =
    if (ids.isEmpty()) "All rotations"
    else ids.joinToString { id -> rotations.firstOrNull { it.id == id }?.name ?: "Unknown rotation" }

data class OverridePeople(val inSchedule: List<String>, val others: List<String>)

fun overridePeople(me: String, scheduleResponders: Collection<String>, known: Collection<String>): OverridePeople {
    val inSchedule = scheduleResponders.filter { it != me }.distinct()
    return OverridePeople(inSchedule, known.filter { it != me && it !in inSchedule }.distinct())
}

fun busyDuring(periods: List<OnCallPeriodEntity>, start: Long, end: Long): Set<String> =
    periods.filter { it.start < end && it.end > start }.flatMapTo(mutableSetOf()) { it.responderIds }

fun nextFullHour(now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(now).atZone(zone).withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli()

private val dateTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun formatRange(start: Long, end: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val s = Instant.ofEpochMilli(start).atZone(zone)
    val e = Instant.ofEpochMilli(end).atZone(zone)
    return if (s.toLocalDate() == e.toLocalDate()) "${dateTimeFormat.format(s)} – ${timeFormat.format(e)}"
    else "${dateTimeFormat.format(s)} → ${dateTimeFormat.format(e)}"
}

class PeopleLook(val me: String, val names: Map<String, String>, val color: (String) -> Color) {
    fun name(id: String): String = names[id] ?: id.takeLast(6)
    fun label(who: Who): String = when (who) {
        is Who.User -> if (who.id == me) "Me (${name(who.id)})" else name(who.id)
        Who.NoOne -> "No one"
        Who.Unset -> "Choose a person"
    }
}

private enum class Field { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverrideEditorDialog(
    initial: OverrideDraft,
    look: PeopleLook,
    people: OverridePeople,
    rotations: List<Rotation>,
    busy: (Long, Long) -> Set<String>,
    onSave: (OverrideDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var picking by remember { mutableStateOf(false) }
    var choosingRotation by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Field?>(null) }
    var pendingDate by remember { mutableStateOf<LocalDate?>(null) }
    val zone = ZoneId.systemDefault()
    val error = when {
        draft.who == Who.Unset -> "Choose who takes the shift"
        draft.end <= draft.start -> "The end must be after the start"
        else -> null
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cancel") } },
                        title = { Text(if (draft.alias == null) "New override" else "Edit override") },
                        actions = {
                            Button(onClick = { onSave(draft) }, enabled = error == null, modifier = Modifier.padding(end = 8.dp)) { Text("Save") }
                        },
                    )
                },
            ) { padding ->
                Column(
                    Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    draft.replacing?.let { replacing ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text("Replacing", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(replacing, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Who takes the shift")
                        PickerField(look.label(draft.who), leading = { WhoAvatar(draft.who, look) }, onClick = { picking = true })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = draft.who == Who.User(look.me), onClick = { draft = draft.copy(who = Who.User(look.me)) }, label = { Text("Me") })
                            FilterChip(selected = draft.who == Who.NoOne, onClick = { draft = draft.copy(who = Who.NoOne) }, label = { Text("No one") })
                        }
                        if (draft.who == Who.NoOne) {
                            Text(
                                "Nobody will be on call during this time: alerts reach no one.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    if (rotations.size > 1 || draft.rotationIds.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel("Rotation")
                            Box {
                                PickerField(rotationLabel(draft.rotationIds, rotations), onClick = { choosingRotation = true })
                                DropdownMenu(expanded = choosingRotation, onDismissRequest = { choosingRotation = false }) {
                                    DropdownMenuItem(
                                        text = { Text("All rotations") },
                                        onClick = { draft = draft.copy(rotationIds = emptyList()); choosingRotation = false },
                                    )
                                    rotations.forEach { r ->
                                        DropdownMenuItem(
                                            text = { Text(r.name) },
                                            onClick = { draft = draft.copy(rotationIds = listOf(r.id)); choosingRotation = false },
                                        )
                                    }
                                }
                            }
                            if (draft.rotationIds.isEmpty()) {
                                Text(
                                    "Replaces everyone on call in this schedule during this time.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("When")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            draft.shift?.let { shift ->
                                FilterChip(
                                    selected = draft.start == shift.start && draft.end == shift.end,
                                    onClick = { draft = draft.copy(start = shift.start, end = shift.end) },
                                    label = { Text("Whole shift") },
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { draft = draft.copy(start = System.currentTimeMillis()) },
                                label = { Text("From now") },
                            )
                        }
                        PickerField("Starts  ${dateTimeFormat.format(Instant.ofEpochMilli(draft.start).atZone(zone))}", onClick = { editing = Field.START })
                        PickerField("Ends  ${dateTimeFormat.format(Instant.ofEpochMilli(draft.end).atZone(zone))}", onClick = { editing = Field.END })
                    }

                    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }

        if (picking) {
            PersonPickerSheet(
                look = look,
                people = people,
                busy = remember(draft.start, draft.end) { busy(draft.start, draft.end) },
                replacedId = draft.shift?.responderIds?.firstOrNull(),
                onPick = { draft = draft.copy(who = it); picking = false },
                onDismiss = { picking = false },
            )
        }

        val field = editing
        if (field != null) {
            val current = Instant.ofEpochMilli(if (field == Field.START) draft.start else draft.end).atZone(zone)
            val date = pendingDate
            if (date == null) {
                val state = rememberDatePickerState(initialSelectedDateMillis = current.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                DatePickerDialog(
                    onDismissRequest = { editing = null },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingDate = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: current.toLocalDate()
                        }) { Text("Next") }
                    },
                    dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
                ) { DatePicker(state) }
            } else {
                val state = rememberTimePickerState(initialHour = current.hour, initialMinute = current.minute, is24Hour = true)
                AlertDialog(
                    onDismissRequest = { editing = null; pendingDate = null },
                    text = { TimePicker(state) },
                    confirmButton = {
                        TextButton(onClick = {
                            val millis = date.atTime(LocalTime.of(state.hour, state.minute)).atZone(zone).toInstant().toEpochMilli()
                            draft = if (field == Field.START) draft.copy(start = millis) else draft.copy(end = millis)
                            editing = null
                            pendingDate = null
                        }) { Text("OK") }
                    },
                    dismissButton = { TextButton(onClick = { editing = null; pendingDate = null }) { Text("Cancel") } },
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PickerField(text: String, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            leading?.invoke()
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WhoAvatar(who: Who, look: PeopleLook) {
    when (who) {
        is Who.User -> Avatar(look.name(who.id), look.color(who.id))
        Who.NoOne -> NoOneAvatar()
        Who.Unset -> Unit
    }
}

@Composable
fun Avatar(name: String, color: Color, size: Int = 32) {
    Box(Modifier.size(size.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            initials(name),
            color = if (color.luminance() > 0.5f) Color.Black else Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun NoOneAvatar(size: Int = 32) {
    Box(Modifier.size(size.dp).background(MaterialTheme.colorScheme.errorContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size((size * 0.6).dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonPickerSheet(
    look: PeopleLook,
    people: OverridePeople,
    busy: Set<String>,
    replacedId: String?,
    onPick: (Who) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    fun matches(id: String) = query.isBlank() || look.name(id).contains(query.trim(), ignoreCase = true)
    fun hint(id: String) = when {
        id == replacedId -> "Currently on this shift"
        id in busy -> "Already on call during part of this time"
        else -> null
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text("Who takes the shift", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search people") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyColumn {
            if (matches(look.me)) {
                item { PersonRow(look.label(Who.User(look.me)), "Take the shift yourself", { Avatar(look.name(look.me), look.color(look.me), 40) }) { onPick(Who.User(look.me)) } }
            }
            val inSchedule = people.inSchedule.filter(::matches)
            if (inSchedule.isNotEmpty()) item { GroupLabel("In this schedule") }
            items(inSchedule, key = { "s$it" }) { id ->
                PersonRow(look.name(id), hint(id), { Avatar(look.name(id), look.color(id), 40) }) { onPick(Who.User(id)) }
            }
            val others = people.others.filter(::matches).sortedBy { look.name(it) }
            if (others.isNotEmpty()) item { GroupLabel("Other people") }
            items(others, key = { "o$it" }) { id ->
                PersonRow(look.name(id), hint(id), { Avatar(look.name(id), look.color(id), 40) }) { onPick(Who.User(id)) }
            }
            item {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                PersonRow("No one", "Leaves the slot uncovered: alerts reach nobody", { NoOneAvatar(40) }, danger = true) { onPick(Who.NoOne) }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun PersonRow(name: String, hint: String?, avatar: @Composable () -> Unit, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        avatar()
        Column {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
