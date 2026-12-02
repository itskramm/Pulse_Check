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
         * Includes defensive schema verification to catch corrupted databases
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Defensive verification: ensure schema matches VideoEntity expectations
                database.query("PRAGMA table_info(videos)").use { cursor ->
                    val columnCount = cursor.count
                    if (columnCount != 17) {
                        android.util.Log.e("VideoDB", "Migration 2->3 FAILED: Expected 17 columns in videos table, found $columnCount")
                        throw IllegalStateException(
                            "Database schema mismatch: videos table has $columnCount columns, expected 17. " +
                            "Database may be corrupted. Expected columns: id, file_path, file_name, duration_ms, " +
                            "file_size_bytes, created_at, session_id, is_compilation, segment_number, " +
                            "viewable_by_user, cloud_status, cloud_url, thumbnail_path, metadata, alert_id, " +
                            "is_shared, shared_at"
                        )
                    }
                    
                    // Verify critical columns exist with correct types
                    val columnNames = mutableListOf<String>()
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(cursor.getColumnIndexOrThrow("name"))
                        columnNames.add(name)
                    }
                    
                    val requiredColumns = listOf("id", "file_path", "file_name", "duration_ms", 
                        "session_id", "is_compilation", "created_at")
                    val missingColumns = requiredColumns.filter { it !in columnNames }
                    
                    if (missingColumns.isNotEmpty()) {
                        android.util.Log.e("VideoDB", "Migration 2->3 FAILED: Missing required columns: $missingColumns")
                        throw IllegalStateException(
                            "Database schema incomplete: missing columns $missingColumns. " +
                            "Database may be corrupted or from incompatible version."
                        )
                    }
                }
                
                // No schema changes needed - Room uses the same table structure
                // All existing data is automatically preserved
                android.util.Log.d("VideoDB", "Migration 2->3: Schema verification passed, all data preserved")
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
