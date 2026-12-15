package com.mani.envelopex.di

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.mani.envelopex.data.auth.GoogleAuthManager
import com.mani.envelopex.data.backup.BackupManager
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.export.ReportExporter
import com.mani.envelopex.data.preferences.PreferencesRepository
import com.mani.envelopex.data.preferences.envelopeXDataStore
import com.mani.envelopex.data.repository.EnvelopeRepository
import com.mani.envelopex.data.sync.AccessTokenProvider
import com.mani.envelopex.data.sync.DriveClient
import com.mani.envelopex.data.sync.GoogleDriveClient
import com.mani.envelopex.data.sync.SyncRepository
import com.mani.envelopex.data.sync.SyncTrigger
import com.mani.envelopex.data.sync.WorkManagerSyncScheduler
import com.mani.envelopex.data.sync.WorkManagerSyncTrigger

/**
 * Manual dependency injection. One container per Application; no global mutable state.
 * Chosen over Hilt to keep the build simple and robust (see docs/DECISIONS.md).
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val database: EnvelopeXDatabase by lazy { EnvelopeXDatabase.build(appContext) }

    val preferences: PreferencesRepository by lazy {
        PreferencesRepository(appContext.envelopeXDataStore)
    }

    val syncScheduler: WorkManagerSyncScheduler by lazy { WorkManagerSyncScheduler(appContext) }

    val syncTrigger: SyncTrigger by lazy { WorkManagerSyncTrigger(syncScheduler) }

    val repository: EnvelopeRepository by lazy {
        EnvelopeRepository(database, syncTrigger)
    }

    val authManager: GoogleAuthManager by lazy {
        GoogleAuthManager(appContext, preferences)
    }

    val driveClient: DriveClient by lazy {
        GoogleDriveClient(AccessTokenProvider { authManager.getAccessToken() })
    }

    val syncRepository: SyncRepository by lazy {
        SyncRepository(database, preferences, driveClient)
    }

    val backupManager: BackupManager by lazy {
        BackupManager(appContext, database, syncTrigger)
    }

    val reportExporter: ReportExporter by lazy { ReportExporter(appContext) }

    /**
     * Re-enqueues sync whenever a network becomes available. WorkManager's network
     * constraint already retries pending work; this extra callback also kicks a fresh
     * sync when connectivity returns after a long offline period.
     */
    private val connectivityObserver: ConnectivityObserver by lazy {
        ConnectivityObserver(appContext) { syncTrigger.requestSync() }
    }

    fun startConnectivityObserver() {
        connectivityObserver.start()
    }
}

class ConnectivityObserver(
    context: Context,
    private val onAvailable: () -> Unit,
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private var registered = false
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onAvailable()
        }
    }

    fun start() {
        if (registered || connectivityManager == null) return
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
            registered = true
        }
    }
}
