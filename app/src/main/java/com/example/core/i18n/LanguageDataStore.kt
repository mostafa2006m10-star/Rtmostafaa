package com.example.core.i18n

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.languageDataStore by preferencesDataStore(name = "rt_mustafaa_prefs")

class LanguagePreferenceStore(private val context: Context) {
    private val keyLang = stringPreferencesKey("app_language")

    val languageFlow: Flow<AppLanguage> = context.languageDataStore.data.map { prefs ->
        when (prefs[keyLang]) {
            AppLanguage.ENGLISH.code -> AppLanguage.ENGLISH
            else -> AppLanguage.ARABIC
        }
    }

    suspend fun setLanguage(lang: AppLanguage) {
        context.languageDataStore.edit { prefs ->
            prefs[keyLang] = lang.code
        }
    }
}
