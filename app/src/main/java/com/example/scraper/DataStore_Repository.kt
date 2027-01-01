package com.example.scraper

import android.content.Context
import kotlinx.coroutines.flow.Flow

class DataStore_Repository(context : Context) {

    val dataStore : DataStoreManager = DataStoreManager(context)

    fun getDark_mode(): Flow<Boolean>{
        return dataStore.readDark_Mode()
    }

    suspend fun writeDark_Mode(enabled: Boolean){
        dataStore.writeDark_Mode(enabled)
    }
}