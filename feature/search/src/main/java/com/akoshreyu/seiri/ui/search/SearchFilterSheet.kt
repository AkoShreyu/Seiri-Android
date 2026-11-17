/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.akoshreyu.seiri.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.search.R
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.FilterSheet
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import java.time.ZoneId

@Composable
internal fun SearchFilterSheet(
    chips: List<SearchChip>,
    lexicon: SearchLexicon,
    formats: List<String>,
    suggestions: List<SuggestionRow>,
    onChips: (List<SearchChip>) -> Unit,
    onDraft: (String) -> Unit,
    onDismiss: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        FilterSheetBody(
            chips = chips,
            lexicon = lexicon,
            formats = formats,
            suggestions = suggestions,
            onChips = onChips,
            onDraft = onDraft,
            zone = zone,
        )
    }
}

@Composable
private fun FilterSheetBody(
    chips: List<SearchChip>,
    lexicon: SearchLexicon,
    formats: List<String>,
    suggestions: List<SuggestionRow>,
    onChips: (List<SearchChip>) -> Unit,
    onDraft: (String) -> Unit,
    zone: ZoneId,
) {
    val controls = FilterSheet.read(chips)
    var polarity by remember { mutableStateOf(ChipPolarity.Include) }
    var draft by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
            .testTag("filter-sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.filter_tags), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PolarityChip(R.string.chip_include, polarity == ChipPolarity.Include) { polarity = ChipPolarity.Include }
            PolarityChip(R.string.chip_exclude, polarity == ChipPolarity.Exclude) { polarity = ChipPolarity.Exclude }
            PolarityChip(R.string.chip_any, polarity == ChipPolarity.AnyOf) { polarity = ChipPolarity.AnyOf }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                onDraft(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.filter_tag_hint)) },
        )
        if (draft.isNotBlank()) {
            suggestions.forEach { row ->
                TextButton(
                    onClick = {
                        onChips(FilterSheet.addTag(chips, row.name, row.category, polarity, lexicon))
                        draft = ""
                        onDraft("")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${row.name} · ${row.category} · ${row.count}", modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (controls.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                controls.tags.forEach { tag ->
                    val mark = when (tag.polarity) {
                        ChipPolarity.Include -> ""
                        ChipPolarity.Exclude -> "-"
                        ChipPolarity.AnyOf -> "~"
                    }
                    AssistChip(
                        onClick = { onChips(FilterSheet.removeTag(chips, tag)) },
                        label = { Text(mark + SearchGrammar.label(tag, lexicon, zone)) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.chip_remove))
                        },
                    )
                }
            }
        }

        Text(stringResource(R.string.filter_rating), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RatingToggle("general", R.string.rating_g, "filter-rating-g", controls, chips, onChips)
            RatingToggle("sensitive", R.string.rating_s, "filter-rating-s", controls, chips, onChips)
            RatingToggle("questionable", R.string.rating_q, "filter-rating-q", controls, chips, onChips)
            RatingToggle("explicit", R.string.rating_e, "filter-rating-e", controls, chips, onChips)
        }

        Text(stringResource(R.string.filter_type), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = "image" in controls.includeTypes,
                onClick = { onChips(FilterSheet.toggleType(chips, "image")) },
                label = { Text(stringResource(R.string.filter_image)) },
            )
            FilterChip(
                selected = "video" in controls.includeTypes,
                onClick = { onChips(FilterSheet.toggleType(chips, "video")) },
                label = { Text(stringResource(R.string.filter_video)) },
            )
        }

        Text(stringResource(R.string.filter_format), style = MaterialTheme.typography.titleSmall)
        val choices = FilterSheet.formatChoices(formats, chips)
        if (choices.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { extension ->
                    FilterChip(
                        selected = extension in controls.includeFormats,
                        onClick = { onChips(FilterSheet.toggleFormat(chips, extension)) },
                        label = { Text(extension) },
                    )
                }
            }
        }

        Text(stringResource(R.string.filter_size), style = MaterialTheme.typography.titleSmall)
        BoundsField(
            value = controls.size?.let { FilterSheet.fieldText(SearchChip.Size(it), zone) }.orEmpty(),
            hint = stringResource(R.string.filter_size_hint),
            onText = { text ->
                when (val edit = FilterSheet.sizeField(text)) {
                    FilterSheet.FieldEdit.Clear -> onChips(FilterSheet.setSize(chips, null))
                    is FilterSheet.FieldEdit.Value -> onChips(FilterSheet.setSize(chips, edit.bounds))
                    FilterSheet.FieldEdit.Typing -> Unit
                }
            },
        )

        Text(stringResource(R.string.filter_modified), style = MaterialTheme.typography.titleSmall)
        BoundsField(
            value = controls.modified?.let { FilterSheet.fieldText(SearchChip.Modified(it), zone) }.orEmpty(),
            hint = stringResource(R.string.filter_date_hint),
            onText = { text ->
                when (val edit = FilterSheet.modifiedField(text, zone)) {
                    FilterSheet.FieldEdit.Clear -> onChips(FilterSheet.setModified(chips, null))
                    is FilterSheet.FieldEdit.Value -> onChips(FilterSheet.setModified(chips, edit.bounds))
                    FilterSheet.FieldEdit.Typing -> Unit
                }
            },
        )

        Text(stringResource(R.string.filter_taken), style = MaterialTheme.typography.titleSmall)
        BoundsField(
            value = controls.taken?.let { FilterSheet.fieldText(SearchChip.Taken(it), zone) }.orEmpty(),
            hint = stringResource(R.string.filter_date_hint),
            onText = { text ->
                when (val edit = FilterSheet.takenField(text, zone)) {
                    FilterSheet.FieldEdit.Clear -> onChips(FilterSheet.setTaken(chips, null))
                    is FilterSheet.FieldEdit.Value -> onChips(FilterSheet.setTaken(chips, edit.bounds))
                    FilterSheet.FieldEdit.Typing -> Unit
                }
            },
        )

        Text(stringResource(R.string.filter_folders), style = MaterialTheme.typography.titleSmall)
        if (lexicon.folders().isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lexicon.folders().forEach { name ->
                    val selected = controls.includeFolders.any { it.equals(name, ignoreCase = true) }
                    FilterChip(
                        selected = selected,
                        onClick = { onChips(FilterSheet.toggleFolder(chips, name)) },
                        label = { Text(lexicon.folderLabel(name)) },
                    )
                }
            }
        }

        Text(stringResource(R.string.filter_status), style = MaterialTheme.typography.titleSmall)
        val tagged = controls.tagStatus?.takeIf { it.polarity == ChipPolarity.Include }?.tagged
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tagged == true,
                onClick = { onChips(FilterSheet.setStatus(chips, if (tagged == true) null else true)) },
                label = { Text(stringResource(R.string.filter_tagged)) },
            )
            FilterChip(
                selected = tagged == false,
                onClick = { onChips(FilterSheet.setStatus(chips, if (tagged == false) null else false)) },
                label = { Text(stringResource(R.string.filter_untagged)) },
            )
        }

        Text(stringResource(R.string.filter_count), style = MaterialTheme.typography.titleSmall)
        BoundsField(
            value = controls.tagCount?.let { FilterSheet.fieldText(SearchChip.TagCount(it), zone) }.orEmpty(),
            hint = stringResource(R.string.filter_count_hint),
            onText = { text ->
                when (val edit = FilterSheet.countField(text)) {
                    FilterSheet.FieldEdit.Clear -> onChips(FilterSheet.setCount(chips, null))
                    is FilterSheet.FieldEdit.Value -> onChips(FilterSheet.setCount(chips, edit.bounds))
                    FilterSheet.FieldEdit.Typing -> Unit
                }
            },
        )

        Text(stringResource(R.string.filter_filename), style = MaterialTheme.typography.titleSmall)
        BoundsField(
            value = controls.fileName.orEmpty(),
            hint = stringResource(R.string.filter_file_hint),
            onText = { onChips(FilterSheet.setFileName(chips, it)) },
        )
    }
}

@Composable
private fun RatingToggle(
    rating: String,
    label: Int,
    tag: String,
    controls: FilterSheet.Controls,
    chips: List<SearchChip>,
    onChips: (List<SearchChip>) -> Unit,
) {
    FilterChip(
        selected = rating in controls.includeRatings,
        onClick = { onChips(FilterSheet.toggleRating(chips, rating)) },
        label = { Text(stringResource(label)) },
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun PolarityChip(label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(stringResource(label)) })
}

@Composable
private fun BoundsField(
    value: String,
    hint: String,
    onText: (String) -> Unit,
) {
    var text by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onText(it)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                focused = state.isFocused
                if (!state.isFocused) text = value
            },
        singleLine = true,
        placeholder = { Text(hint) },
    )
}
