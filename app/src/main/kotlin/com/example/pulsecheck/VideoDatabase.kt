package com.example.pulsecheck

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room database for video records
 * Version 3: Migrated from raw SQLite to Room persistence library
 */
@Database(entities = [VideoEntity::class], version = 3, exportSchema = false)
abstract class VideoDatabase : RoomDatabase() {
    
    abstract fun videoDao(): VideoDao
    
    companion object {
        @Volatile
        private var INSTANCE: VideoDatabase? = null
        
        /**
         * Migration from version 2 (raw SQLite) to version 3 (Room)
         * This migration preserves all existing data
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // No schema changes needed - Room uses the same table structure
                // All existing data is automatically preserved
                android.util.Log.d("VideoDB", "Migration 2->3: Room migration completed, all data preserved")
            }
        }
        
        /**
         * Get singleton instance of VideoDatabase
         * @param context Application context
         * @return VideoDatabase instance
         */
        fun getInstance(context: Context): VideoDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VideoDatabase::class.java,
                    "videos.db"
                )
                .addMigrations(MIGRATION_2_3)
                .build()
                
                INSTANCE = instance
                instance
            }
        }
    }
}
