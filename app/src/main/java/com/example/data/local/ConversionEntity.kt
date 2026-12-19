package com.example.data.local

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

@Entity(tableName = "conversion_history")
data class ConversionRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val originalText: String,
    val spokenText: String,
    val sourceLangCode: String,
    val targetLangCode: String,
    val targetLangName: String,
    val voiceGenderId: String,
    val vibeId: String,
    val speed: Float,
    val pitch: Float,
    val bitrateKbps: Int,
    val charCount: Int,
    val wordCount: Int,
    val durationMs: Long,
    val audioFilePath: String,
    val fileSizeBytes: Long,
    val isOffline: Boolean,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ConversionDao {
    @Query("SELECT * FROM conversion_history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ConversionRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ConversionRecord): Long

    @Query("UPDATE conversion_history SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM conversion_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM conversion_history")
    suspend fun clearAll()
}

@Database(
    entities = [ConversionRecord::class],
    version = 1,
    exportSchema = false
)
abstract class SuaraNusaDatabase : RoomDatabase() {
    abstract fun conversionDao(): ConversionDao

    companion object {
        @Volatile
        private var instance: SuaraNusaDatabase? = null

        fun getInstance(context: Context): SuaraNusaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SuaraNusaDatabase::class.java,
                    "suaranusa.db"
                ).build().also { instance = it }
            }
    }
}

class HistoryRepository(private val dao: ConversionDao) {
    val allRecords: Flow<List<ConversionRecord>> = dao.observeAll()

    suspend fun save(record: ConversionRecord): Long = dao.insert(record)

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.updateFavorite(id, favorite)

    suspend fun delete(record: ConversionRecord) {
        dao.deleteById(record.id)
    }

    suspend fun clearAll() = dao.clearAll()
}
