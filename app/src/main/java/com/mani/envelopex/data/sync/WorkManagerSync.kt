package com.mani.envelopex.data.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mani.envelopex.EnvelopeXApp
import com.mani.envelopex.R
import java.util.concurrent.TimeUnit

/**
 * Durable sync scheduler. Every request uses one unique work chain with a network
 * constraint, exponential backoff and APPEND_OR_REPLACE so a payment update enqueued
 * right before the app is killed still runs later. Payment jobs are expedited.
 */
class WorkManagerSyncScheduler(context: Context) {
    private val appContext = context.applicationContext

    fun enqueueSync(expedited: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val builder = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                MIN_BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
        if (expedited) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            builder.build(),
        )
    }

    companion object {
        const val WORK_NAME = "envelopex_drive_sync"
        const val MIN_BACKOFF_SECONDS = 10L
    }
}

class WorkManagerSyncTrigger(
    private val scheduler: WorkManagerSyncScheduler,
) : SyncTrigger {
    override fun requestSync() = scheduler.enqueueSync(expedited = false)
    override fun requestExpeditedSync() = scheduler.enqueueSync(expedited = true)
}

class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    /**
     * Expedited work on Android 11 and below (minSdk is 24) runs as a foreground
     * service. WorkManager calls this before starting it; without it the process would
     * crash on those versions. On Android 12+ expedited work uses JobScheduler instead.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val context = applicationContext
        ensureNotificationChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync_notification)
            .setContentTitle(context.getString(R.string.sync_notification_title))
            .setContentText(context.getString(R.string.sync_notification_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? EnvelopeXApp ?: return Result.failure()
        val container = app.container
        if (!container.syncRepository.isSignedIn()) return Result.success()
        val result = container.syncRepository.sync()
        return when {
            result.success -> Result.success()
            result.notSignedIn -> Result.success()
            else -> Result.retry()
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.sync_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.sync_notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "envelopex_sync"
        private const val NOTIFICATION_ID = 4201
    }
}
