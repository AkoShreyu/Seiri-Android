@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.album

import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.R
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaRepository
import com.akoshreyu.seiri.ui.text
import com.akoshreyu.seiri.ui.LocalAppContainer
import com.akoshreyu.seiri.ui.MediaThumbnail
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AlbumUiState(
    val title: AlbumTitle,
    val loading: Boolean,
    val items: List<MediaItem>,
)

class AlbumViewModel(
    repository: MediaRepository,
    private val albumKey: String,
) : ViewModel() {
    val uiState: StateFlow<AlbumUiState> = repository.library
        .map { library ->
            AlbumUiState(
                title = AlbumSources.titleOf(albumKey, library.volumeRoots, library.internalStorageLabel),
                loading = library.loading,
                items = AlbumSources.items(albumKey, library.items),
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AlbumUiState(
                title = AlbumSources.titleOf(
                    albumKey,
                    repository.library.value.volumeRoots,
                    repository.library.value.internalStorageLabel,
                ),
                loading = true,
                items = emptyList(),
            ),
        )

    companion object {
        fun factory(repository: MediaRepository, albumKey: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { AlbumViewModel(repository, albumKey) }
        }
    }
}

internal fun formatDuration(durationMillis: Long): String {
    val totalSeconds = (durationMillis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
fun AlbumScreen(
    albumKey: String,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: AlbumViewModel = viewModel(
        key = albumKey,
        factory = AlbumViewModel.factory(container.repository, albumKey),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AlbumContent(state = state, onBack = onBack, onOpenItem = onOpenItem)
}

@Composable
fun AlbumContent(
    state: AlbumUiState,
    onBack: () -> Unit,
    onOpenItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit = { item, itemModifier ->
        MediaThumbnail(item, itemModifier)
    },
) {
    val loadingDescription = stringResource(R.string.loading)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(state.title.text()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            state.loading && state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loadingDescription })
                }
            }
            state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.album_empty), style = MaterialTheme.typography.bodyLarge)
                }
            }
            else -> {
                val layoutDirection = LocalLayoutDirection.current
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection) + 4.dp,
                        top = innerPadding.calculateTopPadding() + 4.dp,
                        end = innerPadding.calculateEndPadding(layoutDirection) + 4.dp,
                        bottom = innerPadding.calculateBottomPadding() + 4.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                        ThumbnailCell(
                            item = item,
                            onClick = { onOpenItem(index) },
                            thumbnail = thumbnail,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbnailCell(
    item: MediaItem,
    onClick: () -> Unit,
    thumbnail: @Composable (MediaItem, Modifier) -> Unit,
) {
    val description = if (item.isVideo) {
        stringResource(R.string.cd_video_item, item.displayName, formatDuration(item.durationMillis))
    } else {
        stringResource(R.string.cd_photo_item, item.displayName)
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
    ) {
        thumbnail(item, Modifier.fillMaxSize())
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = formatDuration(item.durationMillis),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}
