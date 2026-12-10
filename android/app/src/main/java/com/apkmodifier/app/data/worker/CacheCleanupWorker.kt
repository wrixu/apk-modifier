package com.apkmodifier.app.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.apkmodifier.app.ApkModifierApplication
import java.util.concurrent.TimeUnit

class CacheCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ApkModifierApplication ?: return Result.success()
        val container = app.container
        // Clean stale processing directories and temporary report artifacts
        container.safeFileHandler.clearDirectoryContents(container.safeFileHandler.processingTempDir)
        container.safeFileHandler.clearDirectoryContents(container.safeFileHandler.sharedReportsDir)
        return Result.success()
    }

    companion object {
        private const val CLEANUP_WORK_NAME = "apk_modifier_workspace_cleanup"

        fun schedulePeriodicCleanup(context: Context) {
            val request = PeriodicWorkRequestBuilder<CacheCleanupWorker>(24, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                CLEANUP_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
