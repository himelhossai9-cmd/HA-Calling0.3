package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SipAccountEntity::class, SipCallHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class HaCallingDatabase : RoomDatabase() {
    abstract fun haCallingDao(): HaCallingDao

    companion object {
        @Volatile
        private var INSTANCE: HaCallingDatabase? = null

        fun getInstance(context: Context): HaCallingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HaCallingDatabase::class.java,
                    "ha_calling_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
