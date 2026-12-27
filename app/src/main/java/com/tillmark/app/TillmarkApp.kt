package com.tillmark.app

import android.app.Application
import com.tillmark.app.data.ApiKeyStore
import com.tillmark.app.data.AppDatabase
import com.tillmark.app.data.AttachmentStore
import com.tillmark.app.data.Backup
import com.tillmark.app.data.ClaudeReader
import com.tillmark.app.data.LedgerRepository
import com.tillmark.app.data.MlKitTextReader
import com.tillmark.app.data.SettingsStore
import com.tillmark.app.data.TextReader

class TillmarkApp : Application() {
    private val database by lazy { AppDatabase.open(this) }
    val files by lazy { AttachmentStore(this) }
    var textReader: TextReader = MlKitTextReader()
    var claude = ClaudeReader()
    lateinit var claudeKey: ApiKeyStore
    val settings by lazy { SettingsStore(this) }
    val repository by lazy { LedgerRepository(database.dao(), files) }
    val backup by lazy { Backup(this, database, files) }

    override fun onCreate() {
        super.onCreate()
        claudeKey = ApiKeyStore(this)
    }
}
