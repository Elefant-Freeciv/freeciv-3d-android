package com.example.freeciv.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerBookmarkDao {
    @Query("SELECT * FROM server_bookmarks ORDER BY lastConnectedAt DESC")
    fun getAllBookmarks(): Flow<List<ServerBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: ServerBookmarkEntity)

    @Query("DELETE FROM server_bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)
}

@Dao
interface LocalSaveDao {
    @Query("SELECT * FROM local_saves ORDER BY savedAt DESC")
    fun getAllSaves(): Flow<List<LocalSaveEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSave(save: LocalSaveEntity)

    @Query("DELETE FROM local_saves WHERE id = :id")
    suspend fun deleteSave(id: Long)
}

@Database(
    entities = [ServerBookmarkEntity::class, LocalSaveEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FreecivDatabase : RoomDatabase() {
    abstract fun serverBookmarkDao(): ServerBookmarkDao
    abstract fun localSaveDao(): LocalSaveDao

    companion object {
        @Volatile
        private var INSTANCE: FreecivDatabase? = null

        fun getInstance(context: Context): FreecivDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FreecivDatabase::class.java,
                    "freeciv3d.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
