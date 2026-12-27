package com.tillmark.app

import android.app.Application
import com.tillmark.app.data.AppDatabase
import com.tillmark.app.data.Backup
import com.tillmark.app.data.LedgerRepository
import com.tillmark.app.data.Receipts
import com.tillmark.app.data.SettingsStore

class TillmarkApp : Application() {
    private val database by lazy { AppDatabase.open(this) }
    val receipts by lazy { Receipts(this) }
    val settings by lazy { SettingsStore(this) }
    val repository by lazy { LedgerRepository(database.dao(), receipts) }
    val backup by lazy { Backup(this, database, receipts) }
}
