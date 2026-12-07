package com.warpik.astrozamykator.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CarEvent::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun carEventDao(): CarEventDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "astrozamykator_database"
                )
                    // No destructive fallback: the database holds real history. A schema change
                    // must come with a Migration; without one the app fails loudly instead of
                    // silently wiping all events.
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
