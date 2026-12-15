package com.heyiki.memoirs.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.*
import androidx.compose.material3.CircularProgressIndicator
import com.heyiki.memoirs.app.data.RoomJournalRepository
import com.heyiki.memoirs.app.media.MediaStore
import com.heyiki.memoirs.app.ui.JournalApp
import com.heyiki.memoirs.app.ui.JournalAppState
import com.heyiki.memoirs.app.ui.JournalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val media = MediaStore(applicationContext)
        setContent {
            val state: JournalAppState = viewModel(factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    JournalAppState(RoomJournalRepository(applicationContext)) as T
            })
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                // Clean only at startup, before editing/undo or a restore can retain new files.
                runCatching {
                    if (state.document == null) {
                        val ids = state.repository.all().flatMap { journal ->
                            journal.pages.flatMap { page -> page.elements.flatMap { listOf(it.assetId, it.fontAssetId) } }
                        } + state.repository.allNotebooks().flatMap { listOfNotNull(it.coverImageId, it.coverStickerId) }
                        media.collectUnused(ids.toSet())
                    }
                }
                ready = true
            }
            JournalTheme {
                if (ready) JournalApp(state, media) else CircularProgressIndicator()
            }
        }
    }
}
