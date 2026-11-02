/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.akoshreyu.seiri.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.settings.R
import com.akoshreyu.seiri.ui.LocalSeiriGraph
import com.akoshreyu.seiri.ui.R as UiR
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: UserPreferences) : ViewModel() {
    val showUntaggedCounts: StateFlow<Boolean> = preferences.showUntaggedCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setShowUntaggedCounts(show: Boolean) {
        viewModelScope.launch { preferences.setShowUntaggedCounts(show) }
    }

    companion object {
        fun factory(preferences: UserPreferences): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(preferences) }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val graph = LocalSeiriGraph.current
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph.preferences))
    val showUntagged by viewModel.showUntaggedCounts.collectAsStateWithLifecycle()
    SettingsContent(
        showUntaggedCounts = showUntagged,
        onShowUntaggedCounts = viewModel::setShowUntaggedCounts,
        onBack = onBack,
    )
}

@Composable
fun SettingsContent(
    showUntaggedCounts: Boolean,
    onShowUntaggedCounts: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        ListItem(
            modifier = Modifier.padding(innerPadding),
            headlineContent = { Text(stringResource(R.string.settings_untagged)) },
            supportingContent = { Text(stringResource(R.string.settings_untagged_detail)) },
            trailingContent = {
                Switch(
                    checked = showUntaggedCounts,
                    onCheckedChange = onShowUntaggedCounts,
                )
            },
        )
    }
}
