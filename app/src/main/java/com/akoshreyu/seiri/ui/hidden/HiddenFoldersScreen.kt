@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.hidden

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.R
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.ui.LocalAppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HiddenFolderUi(val path: String, val name: String)

data class HiddenFoldersUiState(val folders: List<HiddenFolderUi>)

class HiddenFoldersViewModel(private val preferences: UserPreferences) : ViewModel() {
    val uiState: StateFlow<HiddenFoldersUiState> = preferences.snapshots
        .map { snapshot ->
            HiddenFoldersUiState(
                folders = snapshot.hiddenFolders
                    .map { path ->
                        HiddenFolderUi(
                            path = path,
                            name = path.substringAfterLast('/').ifEmpty { path },
                        )
                    }
                    .sortedBy { it.path },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HiddenFoldersUiState(emptyList()))

    fun unhide(path: String) {
        viewModelScope.launch { preferences.unhideFolder(path) }
    }

    companion object {
        fun factory(preferences: UserPreferences): ViewModelProvider.Factory = viewModelFactory {
            initializer { HiddenFoldersViewModel(preferences) }
        }
    }
}

@Composable
fun HiddenFoldersScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: HiddenFoldersViewModel = viewModel(
        factory = HiddenFoldersViewModel.factory(container.preferences),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HiddenFoldersContent(state = state, onBack = onBack, onUnhide = viewModel::unhide)
}

@Composable
fun HiddenFoldersContent(
    state: HiddenFoldersUiState,
    onBack: () -> Unit,
    onUnhide: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hidden_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.folders.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.hidden_empty), style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                items(state.folders, key = { it.path }) { folder ->
                    ListItem(
                        headlineContent = {
                            Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(folder.path, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            TextButton(onClick = { onUnhide(folder.path) }) {
                                Text(stringResource(R.string.action_unhide))
                            }
                        },
                    )
                }
            }
        }
    }
}
