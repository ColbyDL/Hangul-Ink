package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CardProgressEntity::class, ReviewLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class HangulDatabase : RoomDatabase() {
    abstract fun hangulDao(): HangulDao

    companion object {
        @Volatile
        private var INSTANCE: HangulDatabase? = null

        fun getInstance(context: Context): HangulDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HangulDatabase::class.java,
                    "hangul_ink_srs.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
