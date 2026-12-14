package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ourlyDataStore: DataStore<Preferences> by preferencesDataStore(name = "ourly_prefs")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")

    val themeModeFlow: Flow<AppThemeMode> = context.applicationContext.ourlyDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey]
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.applicationContext.ourlyDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }
}
