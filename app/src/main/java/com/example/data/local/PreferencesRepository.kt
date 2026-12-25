package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.piusPrefs: DataStore<Preferences> by preferencesDataStore(name = "pius_prefs")

class PreferencesRepository(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("app_language")
    private val keyStrictOnly = booleanPreferencesKey("strict_api_only")

    val languageFlow: Flow<AppLanguage> = context.piusPrefs.data.map { prefs ->
        val code = prefs[keyLanguage] ?: AppLanguage.BILINGUAL.code
        AppLanguage.entries.firstOrNull { it.code == code } ?: AppLanguage.BILINGUAL
    }

    val strictApiOnlyFlow: Flow<Boolean> = context.piusPrefs.data.map { prefs ->
        prefs[keyStrictOnly] ?: true
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.piusPrefs.edit { prefs ->
            prefs[keyLanguage] = language.code
        }
    }

    suspend fun setStrictApiOnly(enabled: Boolean) {
        context.piusPrefs.edit { prefs ->
            prefs[keyStrictOnly] = enabled
        }
    }
}
