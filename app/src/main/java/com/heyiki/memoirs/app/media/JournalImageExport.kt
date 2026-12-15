package com.heyiki.memoirs.app.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore as AndroidMediaStore
import com.heyiki.memoirs.app.editor.renderPaperBitmap
import com.heyiki.memoirs.app.journal.Journal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

internal val JournalPicturesFolder = "${Environment.DIRECTORY_PICTURES}/拾光手记"

internal suspend fun saveJournalImages(context: Context, journal: Journal, media: MediaStore, folder: Uri?): List<Uri> =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val files = mutableListOf<Uri>()
        val prefix = "拾光手记-${journal.date}-${UUID.randomUUID().toString().take(8)}"
        try {
            journal.pages.forEachIndexed { index, page ->
                val name = "$prefix-${(index + 1).toString().padStart(2, '0')}.png"
                val uri = if (folder != null) {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
                    DocumentsContract.createDocument(resolver, parent, "image/png", name)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.insert(AndroidMediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(AndroidMediaStore.Images.Media.DISPLAY_NAME, name)
                        put(AndroidMediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(AndroidMediaStore.Images.Media.RELATIVE_PATH, JournalPicturesFolder)
                        put(AndroidMediaStore.Images.Media.IS_PENDING, 1)
                    })
                } else null
                if (uri == null) throw IOException("Could not create image")
                files.add(uri)
                val bitmap = renderPaperBitmap(page, media)
                try {
                    val written = resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    if (written != true) throw IOException("Could not write image")
                } finally {
                    bitmap.recycle()
                }
            }
            if (folder == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val published = ContentValues().apply { put(AndroidMediaStore.Images.Media.IS_PENDING, 0) }
                files.forEach { if (resolver.update(it, published, null, null) != 1) throw IOException("Could not publish image") }
            }
            files
        } catch (error: Exception) {
            files.forEach { uri ->
                runCatching {
                    if (folder != null) DocumentsContract.deleteDocument(resolver, uri)
                    else resolver.delete(uri, null, null)
                }
            }
            throw error
        }
    }
