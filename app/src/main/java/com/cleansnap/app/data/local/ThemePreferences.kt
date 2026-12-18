package com.cleansnap.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cleansnap_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class SavedAiScope(
    val label: String? = null,
    val bucketId: Long? = null,
    val mediaIds: Set<Long> = emptySet()
)

class ThemePreferences(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val gridColsKey = intPreferencesKey("grid_columns")
    private val lastScopeLabelKey = stringPreferencesKey("last_ai_scope_label")
    private val lastScopeBucketKey = longPreferencesKey("last_ai_scope_bucket")
    private val lastScopeIdsKey = stringSetPreferencesKey("last_ai_scope_ids")

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[themeKey] ?: ThemeMode.SYSTEM.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    val gridColumns: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[gridColsKey] ?: 3).coerceIn(2, 6)
    }

    val savedAiScope: Flow<SavedAiScope> = context.dataStore.data.map { prefs ->
        val label = prefs[lastScopeLabelKey]
        val bucketRaw = prefs[lastScopeBucketKey]
        val bucketId = if (bucketRaw == null || bucketRaw == -1L) null else bucketRaw
        val ids = prefs[lastScopeIdsKey]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
        SavedAiScope(label = label, bucketId = bucketId, mediaIds = ids)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setGridColumns(columns: Int) {
        context.dataStore.edit { prefs ->
            prefs[gridColsKey] = columns.coerceIn(2, 6)
        }
    }

    suspend fun saveLastAiScope(label: String, bucketId: Long?, mediaIds: Set<Long>) {
        context.dataStore.edit { prefs ->
            prefs[lastScopeLabelKey] = label
            prefs[lastScopeBucketKey] = bucketId ?: -1L
            prefs[lastScopeIdsKey] = mediaIds.map { it.toString() }.toSet()
        }
    }

    suspend fun clearLastAiScope() {
        context.dataStore.edit { prefs ->
            prefs.remove(lastScopeLabelKey)
            prefs.remove(lastScopeBucketKey)
            prefs.remove(lastScopeIdsKey)
        }
    }
}
