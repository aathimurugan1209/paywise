package com.mani.envelopex.di

import android.content.Context
import com.mani.envelopex.data.backup.BackupManager
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.export.ReportExporter
import com.mani.envelopex.data.preferences.PreferencesRepository
import com.mani.envelopex.data.preferences.envelopeXDataStore
import com.mani.envelopex.data.repository.EnvelopeRepository

/**
 * Manual dependency injection. One container per Application; no global mutable state.
 * Chosen over Hilt to keep the build simple and robust (see docs/DECISIONS.md).
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val database: EnvelopeXDatabase by lazy { EnvelopeXDatabase.build(appContext) }

    val repository: EnvelopeRepository by lazy { EnvelopeRepository(database) }

    val preferences: PreferencesRepository by lazy {
        PreferencesRepository(appContext.envelopeXDataStore)
    }

    val backupManager: BackupManager by lazy { BackupManager(appContext, database) }

    val reportExporter: ReportExporter by lazy { ReportExporter(appContext) }
}
