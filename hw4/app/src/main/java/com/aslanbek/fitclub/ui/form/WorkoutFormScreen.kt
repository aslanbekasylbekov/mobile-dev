package com.aslanbek.fitclub.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aslanbek.fitclub.domain.WorkoutField
import com.aslanbek.fitclub.model.Intensity
import com.aslanbek.fitclub.model.WorkoutType
import com.aslanbek.fitclub.ui.components.ChoiceChipRow
import com.aslanbek.fitclub.ui.components.EmptyState
import com.aslanbek.fitclub.ui.components.InfoRow
import com.aslanbek.fitclub.ui.components.SectionHeader
import com.aslanbek.fitclub.ui.components.icon
import com.aslanbek.fitclub.ui.util.Formats
import com.aslanbek.fitclub.ui.util.ObserveAsEvents

@Composable
fun WorkoutFormRoute(
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: WorkoutFormViewModel = viewModel(factory = WorkoutFormViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.saved, onSaved)
    WorkoutFormScreen(state = state, onBack = onBack, onAction = viewModel::onAction)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutFormScreen(
    state: WorkoutFormUiState,
    onBack: () -> Unit,
    onAction: (FormAction) -> Unit
) {
    val canEdit = !state.isLoading && state.unavailable == null
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "Edit class" else "New class") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (canEdit) {
                        TextButton(onClick = { onAction(FormAction.Save) }, enabled = !state.isSaving) { Text("Save") }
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
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.unavailable != null -> EmptyState(
                    icon = Icons.Filled.EventBusy,
                    title = "Can't edit this class",
                    message = state.unavailable
                )
                else -> FormContent(state, onAction)
            }
        }
    }
}

@Composable
private fun FormContent(state: WorkoutFormUiState, onAction: (FormAction) -> Unit) {
    val fields = state.fields
    val sortedTrainers = state.trainers.sortedByDescending { it.specialty == fields.type }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.isEditing && state.bookedCount > 0) {
            InfoRow(
                icon = Icons.Filled.Groups,
                text = "${state.bookedCount} booked members keep their spots. More capacity books people from the waitlist."
            )
        }
        FormField(
            value = fields.title,
            onValueChange = { onAction(FormAction.Title(it)) },
            label = "Title",
            error = state.errorFor(WorkoutField.TITLE),
            capitalization = KeyboardCapitalization.Words
        )

        SectionHeader("Type")
        ChoiceChipRow(
            options = WorkoutType.entries,
            selected = fields.type,
            onSelect = { onAction(FormAction.Type(it)) },
            label = { it.label },
            icon = { it.icon }
        )

        SectionHeader("Intensity")
        ChoiceChipRow(
            options = Intensity.entries,
            selected = fields.intensity,
            onSelect = { onAction(FormAction.IntensityChanged(it)) },
            label = { "${it.label} · ${it.kcalPerMinute} kcal/min" }
        )

        SectionHeader("Trainer")
        ChoiceChipRow(
            options = sortedTrainers.map { it.id },
            selected = fields.trainerId ?: -1,
            onSelect = { onAction(FormAction.TrainerChanged(it)) },
            label = { id -> state.trainers.firstOrNull { it.id == id }?.name.orEmpty() }
        )
        state.errorFor(WorkoutField.TRAINER)?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        SectionHeader("Day")
        ChoiceChipRow(
            options = state.days.indices.toList(),
            selected = fields.dayIndex,
            onSelect = { onAction(FormAction.Day(it)) },
            label = { index -> Formats.relativeDay(state.days[index], state.today) }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                value = fields.time,
                onValueChange = { onAction(FormAction.Time(it)) },
                label = "Start (HH:mm)",
                error = state.errorFor(WorkoutField.TIME),
                modifier = Modifier.weight(1f)
            )
            FormField(
                value = fields.duration,
                onValueChange = { onAction(FormAction.Duration(it)) },
                label = "Minutes",
                error = state.errorFor(WorkoutField.DURATION),
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                value = fields.capacity,
                onValueChange = { onAction(FormAction.Capacity(it)) },
                label = "Capacity",
                error = state.errorFor(WorkoutField.CAPACITY),
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f)
            )
            FormField(
                value = fields.room,
                onValueChange = { onAction(FormAction.Room(it)) },
                label = "Room",
                error = state.errorFor(WorkoutField.ROOM),
                capitalization = KeyboardCapitalization.Words,
                modifier = Modifier.weight(1f)
            )
        }
        FormField(
            value = fields.description,
            onValueChange = { onAction(FormAction.Description(it)) },
            label = "Description (optional)",
            singleLine = false,
            capitalization = KeyboardCapitalization.Sentences
        )
        Button(
            onClick = { onAction(FormAction.Save) },
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.isEditing) "Save changes" else "Add to schedule")
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        isError = error != null,
        supportingText = if (error != null) {
            { Text(error) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = if (singleLine) ImeAction.Next else ImeAction.Default
        )
    )
}
