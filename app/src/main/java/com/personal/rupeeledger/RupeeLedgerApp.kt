package com.personal.rupeeledger

import android.app.Application
import com.personal.rupeeledger.data.local.AppDatabase
import com.personal.rupeeledger.data.preferences.UserPreferences
import com.personal.rupeeledger.data.repository.FinanceRepository

class RupeeLedgerApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var preferences: UserPreferences
        private set
    lateinit var repository: FinanceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferences = UserPreferences(this)
        repository = FinanceRepository(database, preferences)
    }
}
