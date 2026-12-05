package com.aslanbek.fitclub.ui.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aslanbek.fitclub.model.ActivityType
import com.aslanbek.fitclub.ui.components.ChoiceChipRow
import com.aslanbek.fitclub.ui.components.ConfirmDialog
import com.aslanbek.fitclub.ui.components.EmptyState
import com.aslanbek.fitclub.ui.components.SectionHeader
import com.aslanbek.fitclub.ui.components.StatCard
import com.aslanbek.fitclub.ui.components.WorkoutTypeIcon
import com.aslanbek.fitclub.ui.util.ObserveAsEvents

@Composable
fun ActivityRoute(
    onOpenWorkout: (Int) -> Unit,
    onMessage: (String) -> Unit,
    viewModel: ActivityViewModel = viewModel(factory = ActivityViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.messages, onMessage)
    ActivityScreen(
        state = state,
        onFilterChange = viewModel::onFilterChange,
        onOpenWorkout = onOpenWorkout,
        onRestore = viewModel::restore,
        onDeleteForever = viewModel::deleteForever,
        onClearHistory = viewModel::clearHistory
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onFilterChange: (ActivityFilter) -> Unit,
    onOpenWorkout: (Int) -> Unit,
    onRestore: (Int) -> Unit,
    onDeleteForever: (Int) -> Unit,
    onClearHistory: () -> Unit
) {
    var deleteForeverId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Activity") },
                actions = {
                    if (state.hasHistory) {
                        IconButton(onClick = { showClearDialog = true }, enabled = !state.isBusy) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear history")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                ActivityList(
                    state = state,
                    onFilterChange = onFilterChange,
                    onOpenWorkout = onOpenWorkout,
                    onRestore = onRestore,
                    onDeleteForever = { deleteForeverId = it }
                )
            }
        }
    }

    deleteForeverId?.let { id ->
        val title = state.trash.firstOrNull { it.workout.id == id }?.workout?.title ?: "this class"
        ConfirmDialog(
            icon = Icons.Filled.DeleteForever,
            title = "Delete \"$title\" forever?",
            text = "The class and all its bookings are removed from the database. This can't be undone.",
            confirmLabel = "Delete forever",
            onConfirm = {
                deleteForeverId = null
                onDeleteForever(id)
            },
            onDismiss = { deleteForeverId = null }
        )
    }

    if (showClearDialog) {
        ConfirmDialog(
            icon = Icons.Filled.DeleteSweep,
            title = "Clear history?",
            text = "All entries in the activity history are removed. Your bookings, statistics and the trash stay as they are.",
            confirmLabel = "Clear",
            onConfirm = {
                showClearDialog = false
                onClearHistory()
            },
            onDismiss = { showClearDialog = false }
        )
    }
}

@Composable
private fun ActivityList(
    state: ActivityUiState,
    onFilterChange: (ActivityFilter) -> Unit,
    onOpenWorkout: (Int) -> Unit,
    onRestore: (Int) -> Unit,
    onDeleteForever: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "week") { WeekSummaryRow(state.week) }

        if (state.trash.isNotEmpty()) {
            item(key = "trash-header") {
                Column {
                    SectionHeader("Recently deleted")
                    Text(
                        text = "Restore a class before it starts and its bookings come back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(state.trash, key = { "trash-${it.workout.id}" }) { row ->
                TrashCard(
                    row = row,
                    enabled = !state.isBusy,
                    onRestore = { onRestore(row.workout.id) },
                    onDeleteForever = { onDeleteForever(row.workout.id) }
                )
            }
        }

        item(key = "history-header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionHeader("History")
                ChoiceChipRow(
                    options = ActivityFilter.entries,
                    selected = state.filter,
                    onSelect = onFilterChange,
                    label = { it.label }
                )
            }
        }

        if (state.days.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Filled.History,
                    title = if (state.hasHistory) "Nothing in this filter" else "No activity yet",
                    message = if (state.hasHistory) {
                        "Choose another filter to see the rest of your history."
                    } else {
                        "Book, cancel or check in to a class, or change the schedule. Every action is saved here."
                    }
                )
            }
        }

        state.days.forEach { day ->
            item(key = "day-${day.date}") {
                Text(
                    text = day.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(day.rows, key = { "entry-${it.entry.id}" }) { row ->
                ActivityRowItem(
                    row = row,
                    onClick = row.entry.workoutId?.takeIf { row.canOpen }?.let { id -> { onOpenWorkout(id) } }
                )
            }
        }
    }
}

@Composable
private fun WeekSummaryRow(week: WeekSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("This week")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("Booked", week.booked.toString(), Modifier.weight(1f), Icons.Filled.EventAvailable)
            StatCard("Checked in", week.attended.toString(), Modifier.weight(1f), Icons.Filled.CheckCircle)
            StatCard("Cancelled", week.cancelled.toString(), Modifier.weight(1f), Icons.Filled.Cancel)
            StatCard("Strikes", week.strikes.toString(), Modifier.weight(1f), Icons.Filled.Block)
        }
    }
}

@Composable
private fun TrashCard(
    row: TrashRow,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WorkoutTypeIcon(type = row.workout.type, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.workout.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${row.whenText} · ${row.workout.room} · ${row.trainerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = buildString {
                    append(row.deletedText)
                    append(" · ")
                    append(if (row.bookedCount == 1) "1 booking" else "${row.bookedCount} bookings")
                    if (row.waitlistCount > 0) append(" · ${row.waitlistCount} on the waitlist")
                    if (!row.canRestore) append(" · already started, can't be restored")
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onDeleteForever,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete forever") }
                Button(onClick = onRestore, enabled = enabled && row.canRestore, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore")
                }
            }
        }
    }
}

@Composable
private fun ActivityRowItem(row: ActivityRow, onClick: (() -> Unit)?) {
    val entry = row.entry
    val (icon, tint) = entry.type.visual()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (entry.title.isNotEmpty()) "${entry.type.label}: ${entry.title}" else entry.type.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.details.isNotEmpty()) {
                Text(
                    text = entry.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(row.time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActivityType.visual(): Pair<ImageVector, Color> {
    val colors = MaterialTheme.colorScheme
    return when (this) {
        ActivityType.BOOKED -> Icons.Filled.EventAvailable to colors.primary
        ActivityType.WAITLISTED -> Icons.Filled.HourglassTop to colors.tertiary
        ActivityType.LEFT_WAITLIST -> Icons.AutoMirrored.Filled.ExitToApp to colors.onSurfaceVariant
        ActivityType.PROMOTED -> Icons.Filled.Upgrade to colors.primary
        ActivityType.SKIPPED -> Icons.Filled.SkipNext to colors.onSurfaceVariant
        ActivityType.CANCELLED -> Icons.Filled.Cancel to colors.onSurfaceVariant
        ActivityType.LATE_CANCELLED -> Icons.Filled.Block to colors.error
        ActivityType.CHECKED_IN -> Icons.Filled.CheckCircle to colors.primary
        ActivityType.NO_SHOW -> Icons.Filled.EventBusy to colors.error
        ActivityType.CLASS_CREATED -> Icons.Filled.AddCircle to colors.secondary
        ActivityType.CLASS_UPDATED -> Icons.Filled.Edit to colors.secondary
        ActivityType.CLASS_DELETED -> Icons.Filled.DeleteOutline to colors.error
        ActivityType.CLASS_RESTORED -> Icons.Filled.Restore to colors.secondary
        ActivityType.CLASS_PURGED -> Icons.Filled.DeleteForever to colors.error
        ActivityType.MEMBERSHIP_CHANGED -> Icons.Filled.WorkspacePremium to colors.tertiary
    }
}
