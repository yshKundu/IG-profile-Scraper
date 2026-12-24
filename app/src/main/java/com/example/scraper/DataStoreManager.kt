package com.example.scraper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.map

val Context.dataStore : DataStore<Preferences> by
    preferencesDataStore(name = "Setting")

    private val Dark_Mode = booleanPreferencesKey("dark_mode")
private val Notifcation = booleanPreferencesKey("notifications")

class DataStoreManager(val context : Context) {
    suspend fun writeDark_Mode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Dark_Mode] = enabled
        }
    }

    suspend fun readDark_Mode(): Flow<Boolean> {
        return context.dataStore.data.map { preferences ->
            preferences[Dark_Mode] ?: false
        }
    }
}