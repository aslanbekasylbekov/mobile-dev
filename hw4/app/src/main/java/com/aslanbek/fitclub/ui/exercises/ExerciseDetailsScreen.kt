package com.aslanbek.fitclub.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.ui.components.EmptyState
import com.aslanbek.fitclub.ui.components.ErrorState
import com.aslanbek.fitclub.ui.components.LoadingState
import com.aslanbek.fitclub.ui.components.NetworkImage
import com.aslanbek.fitclub.ui.components.SectionHeader

@Composable
fun ExerciseDetailsRoute(
    onBack: () -> Unit,
    viewModel: ExerciseDetailsViewModel = viewModel(factory = ExerciseDetailsViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ExerciseDetailsScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailsScreen(
    state: ExerciseDetailsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = (state as? ExerciseDetailsUiState.Success)?.exercise?.name ?: "Exercise"
                    Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = state is ExerciseDetailsUiState.Success) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload from server")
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
            when (state) {
                ExerciseDetailsUiState.Loading -> LoadingState(text = "Loading exercise…")
                is ExerciseDetailsUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.canRetry) {
                        ErrorState(title = "Couldn't load the exercise", message = state.message, onRetry = onRetry)
                    } else {
                        EmptyState(icon = Icons.Filled.SearchOff, title = "Exercise not found", message = state.message)
                    }
                }
                is ExerciseDetailsUiState.Success -> ExerciseDetailsContent(state.exercise)
            }
        }
    }
}

@Composable
private fun ExerciseDetailsContent(exercise: ExerciseDetails) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "images") {
            ImageStrip(exercise)
        }
        item(key = "title") {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (exercise.category.isNotBlank()) {
                    Text(
                        text = exercise.category.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(text = exercise.name, style = MaterialTheme.typography.headlineSmall)
                if (exercise.aliases.isNotEmpty()) {
                    Text(
                        text = "Also known as: ${exercise.aliases.joinToString()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item(key = "muscles") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SectionHeader("Muscles")
                TagGroup(label = "Primary", tags = exercise.primaryMuscles, emphasized = true)
                if (exercise.secondaryMuscles.isNotEmpty()) {
                    TagGroup(label = "Secondary", tags = exercise.secondaryMuscles, emphasized = false)
                }
            }
        }
        item(key = "equipment") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SectionHeader("Equipment")
                TagGroup(label = null, tags = exercise.equipment.ifEmpty { listOf("None (bodyweight)") }, emphasized = false)
            }
        }
        item(key = "description") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SectionHeader("How to do it")
                Text(
                    text = exercise.description.ifBlank { "No description for this exercise yet." },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        item(key = "source") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = buildString {
                        append("Source: wger.de, CC BY-SA 4.0")
                        exercise.author?.let { append(" · by ").append(it) }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ImageStrip(exercise: ExerciseDetails) {
    if (exercise.imageUrls.isEmpty()) {
        NetworkImage(
            url = null,
            contentDescription = null,
            placeholderSize = 64.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        )
        return
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(exercise.imageUrls, key = { index, _ -> index }) { index, url ->
            Card(shape = RoundedCornerShape(16.dp)) {
                NetworkImage(
                    url = url,
                    contentDescription = "${exercise.name}, picture ${index + 1}",
                    modifier = Modifier
                        .width(if (exercise.imageUrls.size == 1) 320.dp else 260.dp)
                        .height(220.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagGroup(label: String?, tags: List<String>, emphasized: Boolean) {
    Column(modifier = Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tags.isEmpty()) {
            Text(text = "Not specified", style = MaterialTheme.typography.bodyMedium)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { tag -> Tag(text = tag, emphasized = emphasized) }
            }
        }
    }
}

@Composable
private fun Tag(text: String, emphasized: Boolean) {
    val container: Color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content: Color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(shape = RoundedCornerShape(50), color = container, contentColor = content) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
