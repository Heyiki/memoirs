package com.heyiki.memoirs.app.journal

import kotlinx.coroutines.flow.Flow

interface JournalRepository {
    fun observeEntries(): Flow<List<Journal>>
    fun observeNotebooks(): Flow<List<Notebook>>
    suspend fun allNotebooks(): List<Notebook>
    suspend fun saveNotebook(notebook: Notebook)
    suspend fun deleteNotebook(id: String)
    suspend fun load(id: String): Journal?
    suspend fun save(journal: Journal)
    suspend fun delete(id: String)
    suspend fun all(): List<Journal>
    suspend fun hasRestoredBackup(id: String): Boolean
    suspend fun importAll(journals: List<Journal>, notebooks: List<Notebook> = emptyList(), backupId: String? = null)
}
