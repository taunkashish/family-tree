package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemberEntity::class,
        RelationEdgeEntity::class,
        CustomRelationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VanshavaliDatabase : RoomDatabase() {
    abstract fun familyDao(): FamilyDao

    companion object {
        @Volatile
        private var instance: VanshavaliDatabase? = null

        fun getInstance(context: Context): VanshavaliDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VanshavaliDatabase::class.java,
                    "vanshavali_db"
                ).build().also { instance = it }
            }
        }
    }
}
