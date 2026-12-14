package com.example.memoirs.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.PaperPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalPersistenceTest {
    @Test
    fun sameDayJournalsAndPageOrderSurviveDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
        val secondPage = PaperPage(paperAssetId = "lined@1")
        val first = Journal.create("2026-12-14").let {
            it.copy(pages = it.pages + secondPage, lastPageId = secondPage.id)
        }
        val second = Journal.create("2026-12-14")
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
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }
}
