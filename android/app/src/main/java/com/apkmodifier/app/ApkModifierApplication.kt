package com.apkmodifier.app

import android.app.Application
import com.apkmodifier.app.core.di.AppContainer
import com.apkmodifier.app.data.worker.CacheCleanupWorker
import com.apkmodifier.app.data.worker.CatalogSyncWorker

class ApkModifierApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CatalogSyncWorker.schedulePeriodicSync(this)
        CacheCleanupWorker.schedulePeriodicCleanup(this)
    }
}
