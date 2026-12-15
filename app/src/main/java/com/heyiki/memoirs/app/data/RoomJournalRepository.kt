package com.heyiki.memoirs.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalJson
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.filterJournals
import com.heyiki.memoirs.app.journal.Notebook
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

class RoomJournalRepository(private val database: JournalDatabase) : JournalRepository {
    constructor(context: Context) : this(
        Room.databaseBuilder(
            context.applicationContext, JournalDatabase::class.java, "journals.db",
        ).addMigrations(JournalDatabase.MIGRATION_1_2, JournalDatabase.MIGRATION_2_3).build(),
    )
    private val dao = database.journals()
    private val books = database.notebooks()

    private fun decodeBooks(rows: List<NotebookRow>): List<Notebook> =
        listOf(Notebook.Default) + rows.map { JournalJson.decodeFromString<Notebook>(it.document) }.filterNot { it.id == "daily" }
    override fun observeNotebooks() = books.observe().map(::decodeBooks)
    override suspend fun allNotebooks() = decodeBooks(books.all())
    override suspend fun saveNotebook(notebook: Notebook) = books.save(NotebookRow(notebook.id, JournalJson.encodeToString(notebook)))
    override suspend fun deleteNotebook(id: String) {
        require(id != "daily") { "默认笔记本需要保留" }
        database.withTransaction {
            dao.all().map(::decode).filter { it.notebookId == id }.forEach { dao.delete(it.id) }
            books.delete(id)
        }
    }

    override fun observeEntries() = dao.observe().map { rows -> filterJournals(rows.map(::decode)) }
    override suspend fun load(id: String) = dao.find(id)?.let(::decode)
    override suspend fun all() = filterJournals(dao.all().map(::decode))
    override suspend fun save(journal: Journal) = dao.save(encode(journal))
    override suspend fun delete(id: String) = dao.delete(id)
    override suspend fun hasRestoredBackup(id: String) = database.restoredBackups().contains(id)

    override suspend fun importAll(journals: List<Journal>, notebooks: List<Notebook>, backupId: String?) {
        database.withTransaction {
            if (backupId != null) database.restoredBackups().save(RestoredBackupRow(backupId))
            notebooks.forEach { saveNotebook(it) }
            journals.forEach { dao.save(encode(it)) }
        }
    }

    private fun decode(row: JournalRow) = JournalJson.decodeFromString<Journal>(row.document)
    private fun encode(journal: Journal) = JournalRow(
        journal.id, journal.date, journal.createdAt, JournalJson.encodeToString(journal),
    )
}
