package com.example.freeciv.data

import kotlinx.coroutines.flow.Flow

class FreecivRepository(
    private val bookmarkDao: ServerBookmarkDao,
    private val saveDao: LocalSaveDao
) {
    val bookmarks: Flow<List<ServerBookmarkEntity>> = bookmarkDao.getAllBookmarks()
    val localSaves: Flow<List<LocalSaveEntity>> = saveDao.getAllSaves()

    suspend fun saveBookmark(bookmark: ServerBookmarkEntity) {
        bookmarkDao.insertBookmark(bookmark)
    }

    suspend fun deleteBookmark(id: Long) {
        bookmarkDao.deleteBookmark(id)
    }

    suspend fun recordSave(save: LocalSaveEntity) {
        saveDao.insertSave(save)
    }

    suspend fun deleteSave(id: Long) {
        saveDao.deleteSave(id)
    }
}
