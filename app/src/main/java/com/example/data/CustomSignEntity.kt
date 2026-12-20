package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_signs")
data class CustomSignEntity(
    @PrimaryKey val id: String,
    val english: String,
    val amharic: String,
    val handCount: Int,
    val samplesJson: String,
    val createdAt: Long
)

@Dao
interface CustomSignDao {
    @Query("SELECT * FROM custom_signs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomSignEntity>>

    @Query("SELECT * FROM custom_signs ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<CustomSignEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomSignEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CustomSignEntity>)

    @Query("DELETE FROM custom_signs WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [CustomSignEntity::class], version = 2, exportSchema = false)
abstract class LisanDatabase : RoomDatabase() {
    abstract fun customSignDao(): CustomSignDao

    companion object {
        @Volatile
        private var instance: LisanDatabase? = null

        fun getInstance(context: Context): LisanDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LisanDatabase::class.java,
                    "lisan_signs.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
