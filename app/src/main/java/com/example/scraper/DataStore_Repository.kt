package com.example.scraper

import android.content.Context

class DataStore_Repository(context : Context) {

    val dataStore : DataStoreManager = DataStoreManager(context)

    val dark_mode = dataStore.readDark_Mode()

    suspend fun writeDark_Mode(enabled: Boolean){
        dataStore.writeDark_Mode(enabled)
    }
}