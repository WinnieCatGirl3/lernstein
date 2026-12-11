package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lernsteinDataStore by preferencesDataStore(name = "lernstein_prefs")

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SELECTED_DECK_ID = longPreferencesKey("selected_deck_id")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
    }

    val selectedDeckId: Flow<Long?> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_DECK_ID]
    }

    val layoutMode: Flow<BrickLayoutMode> = context.lernsteinDataStore.data.map { prefs ->
        val raw = prefs[Keys.LAYOUT_MODE] ?: BrickLayoutMode.WALL.name
        runCatching { BrickLayoutMode.valueOf(raw) }.getOrDefault(BrickLayoutMode.WALL)
    }

    suspend fun setSelectedDeckId(deckId: Long?) {
        context.lernsteinDataStore.edit { prefs ->
            if (deckId == null) {
                prefs.remove(Keys.SELECTED_DECK_ID)
            } else {
                prefs[Keys.SELECTED_DECK_ID] = deckId
            }
        }
    }

    suspend fun setLayoutMode(mode: BrickLayoutMode) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.LAYOUT_MODE] = mode.name
        }
    }
}
