package com.aslanbek.fitclub.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.model.ExerciseSummary
import com.aslanbek.fitclub.ui.components.ChoiceChipRow
import com.aslanbek.fitclub.ui.components.EmptyState
import com.aslanbek.fitclub.ui.components.ErrorState
import com.aslanbek.fitclub.ui.components.LoadingState
import com.aslanbek.fitclub.ui.components.NetworkImage
import com.aslanbek.fitclub.ui.components.SearchField
import com.aslanbek.fitclub.ui.util.ObserveAsEvents
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun ExercisesRoute(
    onOpenExercise: (Int) -> Unit,
    onMessage: (String) -> Unit,
    viewModel: ExercisesViewModel = viewModel(factory = ExercisesViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.messages, onMessage)
    ExercisesScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onCategorySelect = viewModel::onCategorySelected,
        onOpenExercise = onOpenExercise,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    state: ExercisesUiState,
    onQueryChange: (String) -> Unit,
    onCategorySelect: (Int) -> Unit,
    onOpenExercise: (Int) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exercise library") },
                actions = {
                    IconButton(onClick = onRefresh, enabled = state.list is ExerciseListState.Success) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SearchField(
                query = state.query,
                onQueryChange = onQueryChange,
                placeholder = "Search by name, muscle or equipment",
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            if (state.categories.isNotEmpty()) {
                CategoryFilterRow(
                    categories = state.categories,
                    selectedId = state.selectedCategoryId,
                    onSelect = onCategorySelect,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when (val list = state.list) {
                ExerciseListState.Loading -> LoadingState(text = "Loading exercises…")
                is ExerciseListState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorState(title = "Couldn't load exercises", message = list.message, onRetry = onRetry)
                }
                is ExerciseListState.Success -> PullToRefreshBox(
                    isRefreshing = list.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    ExerciseGrid(
                        list = list,
                        query = state.query,
                        selectedCategoryId = state.selectedCategoryId,
                        onOpenExercise = onOpenExercise,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    categories: List<ExerciseCategory>,
    selectedId: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val names = remember(categories) { categories.associate { it.id to it.name } }
    ChoiceChipRow(
        options = listOf(ExercisesViewModel.ALL_CATEGORIES) + categories.map { it.id },
        selected = selectedId,
        onSelect = onSelect,
        label = { id -> names[id] ?: "All" },
        modifier = modifier
    )
}

@Composable
private fun ExerciseGrid(
    list: ExerciseListState.Success,
    query: String,
    selectedCategoryId: Int,
    onOpenExercise: (Int) -> Unit,
    onLoadMore: () -> Unit
) {
    val gridState = rememberSaveable(selectedCategoryId, saver = LazyGridState.Saver) { LazyGridState() }

    val nearEnd by remember(gridState) {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            lastVisible >= layout.totalItemsCount - 4
        }
    }
    val autoLoad by rememberUpdatedState(list.autoLoadMore)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState) {
        snapshotFlow { nearEnd && autoLoad }
            .distinctUntilChanged()
            .filter { it }
            .collect { currentOnLoadMore() }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = gridState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (query.isNotBlank()) {
            fullWidthItem(key = "search-info") {
                Text(
                    text = "${list.exercises.size} of ${list.loadedCount} loaded exercises match \"${query.trim()}\"",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (list.exercises.isEmpty() && (query.isNotBlank() || !list.canLoadMore)) {
            fullWidthItem(key = "empty") {
                if (query.isBlank()) {
                    EmptyState(
                        icon = Icons.Filled.SearchOff,
                        title = "No exercises here",
                        message = "This category has no exercises in English yet. Try another one."
                    )
                } else {
                    EmptyState(
                        icon = Icons.Filled.SearchOff,
                        title = "No matches",
                        message = if (list.canLoadMore) {
                            "Load more exercises below to search further."
                        } else {
                            "Try another word or clear the search."
                        }
                    )
                }
            }
        }

        items(list.exercises, key = { it.id }) { exercise ->
            ExerciseCard(exercise = exercise, onClick = { onOpenExercise(exercise.id) })
        }

        fullWidthItem(key = "footer") {
            ListFooter(list = list, isSearching = query.isNotBlank(), onLoadMore = onLoadMore)
        }
    }
}

@Composable
private fun ListFooter(
    list: ExerciseListState.Success,
    isSearching: Boolean,
    onLoadMore: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            list.isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(32.dp))
            list.loadMoreError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = list.loadMoreError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = onLoadMore) { Text("Retry") }
            }
            list.canLoadMore && isSearching -> OutlinedButton(onClick = onLoadMore) { Text("Load more exercises") }
            !list.canLoadMore && list.loadedCount > 0 -> Text(
                text = "That's all: ${list.loadedCount} exercises",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExerciseCard(exercise: ExerciseSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        NetworkImage(
            url = exercise.imageUrl,
            contentDescription = exercise.name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
        )
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = exercise.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = exercise.primaryMuscles.joinToString().ifEmpty { "No muscles listed" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun LazyGridScope.fullWidthItem(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}
