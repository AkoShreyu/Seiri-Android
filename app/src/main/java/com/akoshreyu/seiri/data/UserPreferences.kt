package com.akoshreyu.seiri.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

data class PreferenceSnapshot(
    val hiddenFolders: Set<String>,
    val pinnedPaths: List<String>,
)

private val Context.seiriDataStore: DataStore<Preferences> by preferencesDataStore(name = "seiri_gallery")

class UserPreferences(context: Context) {
    private val dataStore = context.applicationContext.seiriDataStore
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(String.serializer())

    val snapshots: Flow<PreferenceSnapshot> = dataStore.data
        .map { it.toSnapshot() }
        .distinctUntilChanged()

    suspend fun current(): PreferenceSnapshot = dataStore.data.first().toSnapshot()

    suspend fun hideFolder(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val hidden = prefs[HIDDEN_KEY].orEmpty().toMutableSet()
            hidden += folder
            prefs[HIDDEN_KEY] = hidden
            val pinned = decodePinned(prefs[PINNED_KEY]).filter { it != folder }
            writePinned(prefs, pinned)
        }
    }

    suspend fun unhideFolder(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val hidden = prefs[HIDDEN_KEY].orEmpty().toMutableSet()
            hidden.remove(folder)
            if (hidden.isEmpty()) prefs.remove(HIDDEN_KEY) else prefs[HIDDEN_KEY] = hidden
        }
    }

    suspend fun setPinned(path: String, pinned: Boolean) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodePinned(prefs[PINNED_KEY]).toMutableList()
            current.remove(folder)
            if (pinned) current.add(folder)
            writePinned(prefs, current)
        }
    }

    private fun Preferences.toSnapshot(): PreferenceSnapshot = PreferenceSnapshot(
        hiddenFolders = this[HIDDEN_KEY].orEmpty().map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.toSet(),
        pinnedPaths = decodePinned(this[PINNED_KEY]),
    )

    private fun decodePinned(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val decoded = runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
        return decoded.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.distinct()
    }

    private fun writePinned(prefs: androidx.datastore.preferences.core.MutablePreferences, paths: List<String>) {
        if (paths.isEmpty()) prefs.remove(PINNED_KEY) else prefs[PINNED_KEY] = json.encodeToString(listSerializer, paths)
    }

    private companion object {
        val HIDDEN_KEY = stringSetPreferencesKey("hidden_folders")
        val PINNED_KEY = stringPreferencesKey("pinned_albums")
    }
}
