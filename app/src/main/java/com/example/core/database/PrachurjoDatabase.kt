package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [VpnServerEntity::class, VpnSessionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PrachurjoDatabase : RoomDatabase() {
    abstract fun serverDao(): VpnServerDao
    abstract fun sessionDao(): VpnSessionDao

    companion object {
        @Volatile
        private var INSTANCE: PrachurjoDatabase? = null

        fun getInstance(context: Context): PrachurjoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrachurjoDatabase::class.java,
                    "prachurjo_vpn.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
