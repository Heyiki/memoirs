package com.example.memoirs.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.JournalJson
import com.example.memoirs.journal.JournalRepository
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

class RoomJournalRepository(private val database: JournalDatabase) : JournalRepository {
    constructor(context: Context) : this(
        Room.databaseBuilder(
            context.applicationContext, JournalDatabase::class.java, "journals.db",
        ).build(),
    )
    private val dao = database.journals()

    override fun observeEntries() = dao.observe().map { rows -> rows.map(::decode) }
    override suspend fun load(id: String) = dao.find(id)?.let(::decode)
    override suspend fun all() = dao.all().map(::decode)
    override suspend fun save(journal: Journal) = dao.save(encode(journal))
    override suspend fun delete(id: String) = dao.delete(id)
    override suspend fun importAll(journals: List<Journal>) {
        database.withTransaction { journals.forEach { dao.save(encode(it)) } }
    }

    private fun decode(row: JournalRow) = JournalJson.decodeFromString<Journal>(row.document)
    private fun encode(journal: Journal) = JournalRow(
        journal.id, journal.date, journal.createdAt, JournalJson.encodeToString(journal),
    )
}
