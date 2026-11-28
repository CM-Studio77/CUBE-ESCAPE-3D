package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.arrowCubeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "arrowcube_prefs"
)

data class PlayerProgress(
    val currentLevel: Int = 1,
    val highestUnlockedLevel: Int = 1,
    val levelStars: Map<Int, Int> = emptyMap(),
    val darkTheme: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true
)

class GamePreferencesRepository(private val context: Context) {

    private object Keys {
        val CURRENT_LEVEL = intPreferencesKey("current_level")
        val HIGHEST_UNLOCKED = intPreferencesKey("highest_unlocked_level")
        val LEVEL_STARS = stringPreferencesKey("level_stars_csv")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
    }

    val progressFlow: Flow<PlayerProgress> = context.arrowCubeDataStore.data.map { prefs ->
        PlayerProgress(
            currentLevel = prefs[Keys.CURRENT_LEVEL] ?: 1,
            highestUnlockedLevel = prefs[Keys.HIGHEST_UNLOCKED] ?: 1,
            levelStars = parseStarsMap(prefs[Keys.LEVEL_STARS].orEmpty()),
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true
        )
    }

    suspend fun recordLevelComplete(completedLevel: Int, stars: Int) {
        context.arrowCubeDataStore.edit { prefs ->
            val currentMap = parseStarsMap(prefs[Keys.LEVEL_STARS].orEmpty()).toMutableMap()
            val prev = currentMap[completedLevel] ?: 0
            if (stars > prev) {
                currentMap[completedLevel] = stars.coerceIn(1, 3)
            }
            prefs[Keys.LEVEL_STARS] = serializeStarsMap(currentMap)
            val prevHighest = prefs[Keys.HIGHEST_UNLOCKED] ?: 1
            if (completedLevel + 1 > prevHighest) {
                prefs[Keys.HIGHEST_UNLOCKED] = completedLevel + 1
            }
        }
    }

    suspend fun setCurrentLevel(level: Int) {
        context.arrowCubeDataStore.edit { prefs ->
            prefs[Keys.CURRENT_LEVEL] = level.coerceAtLeast(1)
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.arrowCubeDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.arrowCubeDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.arrowCubeDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    private fun parseStarsMap(raw: String): Map<Int, Int> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<Int, Int>()
        raw.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val stars = parts[1].toIntOrNull()
                if (lvl != null && stars != null) {
                    result[lvl] = stars
                }
            }
        }
        return result
    }

    private fun serializeStarsMap(map: Map<Int, Int>): String =
        map.entries.joinToString(",") { "${it.key}:${it.value}" }
}
