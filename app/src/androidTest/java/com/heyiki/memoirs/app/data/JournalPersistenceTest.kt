package com.heyiki.memoirs.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.Notebook
import com.heyiki.memoirs.app.journal.PaperPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalPersistenceTest {
    @Test fun deletingNotebookRemovesOnlyItsOwnRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        try {
            val repository = RoomJournalRepository(db)
            val book = Notebook(name = "旅行手记")
            val personal = Journal.create()
            repository.saveNotebook(book)
            repository.save(personal)
            repository.save(Journal.create().copy(notebookId = book.id))

            repository.deleteNotebook(book.id)
            val defaultDeletion = runCatching { repository.deleteNotebook(Notebook.Default.id) }

            assertTrue(defaultDeletion.exceptionOrNull() is IllegalArgumentException)
            assertEquals(listOf(Notebook.Default), repository.allNotebooks())
            assertEquals(listOf(personal), repository.all())
        } finally { db.close() }
    }

    @Test fun oldDatabaseMigratesWithoutLosingJournalsAndEmptyNotebooksPersist() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-${UUID.randomUUID()}.db"
        val original = Journal.create("2025-02-03", "04:05:06")
        val old = context.openOrCreateDatabase(name, 0, null)
        old.execSQL("CREATE TABLE journals (id TEXT NOT NULL PRIMARY KEY, date TEXT NOT NULL, createdAt INTEGER NOT NULL, document TEXT NOT NULL)")
        val json = com.heyiki.memoirs.app.journal.JournalJson.encodeToString(Journal.serializer(), original)
        old.execSQL("INSERT INTO journals VALUES (?, ?, ?, ?)", arrayOf<Any>(original.id, original.date, original.createdAt, json))
        old.version = 1
        old.close()
        fun open() = Room.databaseBuilder(context, JournalDatabase::class.java, name)
            .addMigrations(JournalDatabase.MIGRATION_1_2, JournalDatabase.MIGRATION_2_3).build()
        val notebook = com.heyiki.memoirs.app.journal.Notebook(name = "空白的旅行本", cover = "sky")
        val db = open()
        try {
            val repository = RoomJournalRepository(db)
            assertEquals(original, repository.all().single())
            assertEquals("daily", repository.all().single().notebookId)
            repository.saveNotebook(notebook)
            repository.importAll(emptyList(), backupId = "completed-backup")
        } finally { db.close() }
        val reopened = open()
        try {
            val repository = RoomJournalRepository(reopened)
            assertTrue(repository.allNotebooks().contains(notebook))
            assertEquals(original, repository.all().single())
            assertTrue(repository.hasRestoredBackup("completed-backup"))
        } finally { reopened.close(); context.deleteDatabase(name) }
    }

    @Test
    fun sameDayJournalsAndPageOrderSurviveDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
        val secondPage = PaperPage(paperAssetId = "lined@1")
        val first = Journal.create("2026-12-14", "23:15:09").let {
            it.copy(pages = it.pages + secondPage, lastPageId = secondPage.id)
        }
        val second = Journal.create("2026-12-14", "09:10:11")
        val db = open()
        try {
            val repository = RoomJournalRepository(db)
            repository.save(first)
            repository.save(second)
        } finally {
            db.close()
        }
        val reopened = open()
        try {
            val repository = RoomJournalRepository(reopened)
            assertEquals(2, repository.all().size)
            assertEquals(first, repository.load(first.id))
            assertEquals(second, repository.load(second.id))
            assertEquals(listOf(first.id, second.id), repository.all().map { it.id })
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }
}
