package com.apkmodifier.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RecentApkEntity::class,
        CachedModificationEntity::class,
        ProcessingHistoryEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class ApkModifierDatabase : RoomDatabase() {
    abstract fun recentApkDao(): RecentApkDao
    abstract fun cachedModificationDao(): CachedModificationDao
    abstract fun processingHistoryDao(): ProcessingHistoryDao

    companion object {
        fun build(context: Context): ApkModifierDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ApkModifierDatabase::class.java,
                "apk_modifier.db"
            ).build()
        }
    }
}
