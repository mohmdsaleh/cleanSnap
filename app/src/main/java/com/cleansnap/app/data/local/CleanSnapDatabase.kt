package com.cleansnap.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MediaCategoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CleanSnapDatabase : RoomDatabase() {
    abstract fun mediaCategoryDao(): MediaCategoryDao

    companion object {
        @Volatile
        private var INSTANCE: CleanSnapDatabase? = null

        fun getInstance(context: Context): CleanSnapDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CleanSnapDatabase::class.java,
                    "cleansnap.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
