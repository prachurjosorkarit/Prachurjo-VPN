package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VpnServerEntity::class, VpnSessionEntity::class],
    version = 2,
    exportSchema = false
)
abstract class PrachurjoDatabase : RoomDatabase() {
    abstract fun serverDao(): VpnServerDao
    abstract fun sessionDao(): VpnSessionDao

    companion object {
        @Volatile
        private var INSTANCE: PrachurjoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vpn_servers ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE vpn_servers ADD COLUMN latitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE vpn_servers ADD COLUMN longitude REAL NOT NULL DEFAULT 0.0")
            }
        }

        fun getInstance(context: Context): PrachurjoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrachurjoDatabase::class.java,
                    "prachurjo_vpn.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
