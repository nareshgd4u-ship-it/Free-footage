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

@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sceneNumber: Int,
    val bengaliText: String,
    val englishQuery: String = "",
    val isDone: Boolean = false,
    val lastDownloadedFile: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_cache")
data class SearchCacheEntity(
    @PrimaryKey val cacheKey: String,
    val responseJson: String,
    val cachedAtMillis: Long
)

@Dao
interface SceneDao {
    @Query("SELECT * FROM scenes ORDER BY sceneNumber ASC, id ASC")
    fun observeAllScenes(): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes ORDER BY sceneNumber ASC, id ASC")
    suspend fun getAllScenesOnce(): List<SceneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenes(scenes: List<SceneEntity>): List<Long>

    @Query("UPDATE scenes SET englishQuery = :query, updatedAtMillis = :now WHERE id = :sceneId")
    suspend fun updateEnglishQuery(sceneId: Long, query: String, now: Long = System.currentTimeMillis())

    @Query(
        "UPDATE scenes SET isDone = :isDone, lastDownloadedFile = :filename, updatedAtMillis = :now WHERE id = :sceneId"
    )
    suspend fun updateDoneStatus(
        sceneId: Long,
        isDone: Boolean,
        filename: String,
        now: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM scenes WHERE id = :sceneId")
    suspend fun deleteScene(sceneId: Long)

    @Query("DELETE FROM scenes")
    suspend fun clearAllScenes()
}

@Dao
interface SearchCacheDao {
    @Query("SELECT * FROM search_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getCacheEntry(key: String): SearchCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCacheEntry(entry: SearchCacheEntity)

    @Query("SELECT COUNT(*) FROM search_cache WHERE cachedAtMillis >= :minTimestamp")
    fun observeValidCacheCount(minTimestamp: Long): Flow<Int>

    @Query("DELETE FROM search_cache WHERE cachedAtMillis < :minTimestamp")
    suspend fun purgeExpired(minTimestamp: Long)

    @Query("DELETE FROM search_cache")
    suspend fun clearAll()
}

@Database(
    entities = [SceneEntity::class, SearchCacheEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sceneDao(): SceneDao
    abstract fun searchCacheDao(): SearchCacheDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "footage_finder.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
