package com.example.memoirs.journal

import kotlinx.coroutines.flow.Flow

interface JournalRepository {
    fun observeEntries(): Flow<List<Journal>>
    suspend fun load(id: String): Journal?
    suspend fun save(journal: Journal)
    suspend fun delete(id: String)
    suspend fun all(): List<Journal>
    suspend fun importAll(journals: List<Journal>)
}
