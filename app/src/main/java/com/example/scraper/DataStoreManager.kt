package com.example.scraper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

class DataStoreManager {
    val Context.dataStore : DataStore<prefrences> by
    DataStoreManager(name = "Setting")
}