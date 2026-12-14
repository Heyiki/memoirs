package com.example.memoirs.media

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import com.example.memoirs.journal.JournalJson
import com.example.memoirs.journal.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.InputStream

class MediaStore(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "media").apply { mkdirs() }
    private val catalog = AtomicFile(File(app.filesDir, "personal-stickers.json"))
    private val mutex = Mutex()

    @Synchronized
    fun listPersonalStickers(): List<String> =
        if (!catalog.baseFile.exists()) emptyList()
        else JournalJson.decodeFromString(catalog.openRead().bufferedReader().use { it.readText() })

    fun fileFor(assetId: String): File? =
        if (assetId.matches(Regex("[a-f0-9-]{36}"))) File(root, assetId).takeIf { it.isFile }
        else null

    suspend fun importImage(uri: Uri, asSticker: Boolean): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val id = newId()
            val target = File(root, id)
            try {
                val source = app.contentResolver.openInputStream(uri)
                    ?: error("无法读取图片，请重新选择")
                source.use { input -> writeBounded(input, target, MAX_IMAGE_BYTES) }
                checkImage(target)
                if (asSticker) writeCatalog(listPersonalStickers() + id)
                id
            } catch (error: Exception) {
                target.delete()
                throw error
            }
        }
    }

    suspend fun removeSticker(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock { writeCatalog(listPersonalStickers().filterNot { it == id }) }
    }

    suspend fun collectUnused(referencedIds: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val retained = referencedIds + listPersonalStickers()
            root.listFiles()?.filter { it.name !in retained }?.forEach { it.delete() }
        }
    }

    suspend fun addRestoredFiles(files: Map<String, File>, stickers: List<String>) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val added = mutableListOf<File>()
                try {
                    files.forEach { (id, source) ->
                        require(id.matches(Regex("[a-f0-9-]{36}")))
                        val target = File(root, id)
                        require(!target.exists())
                        added += target
                        source.inputStream().use { writeBounded(it, target, MAX_IMAGE_BYTES) }
                        checkImage(target)
                    }
                    writeCatalog(listPersonalStickers() + stickers)
                } catch (error: Exception) {
                    added.forEach(File::delete)
                    throw error
                }
            }
        }

    suspend fun rollbackRestore(ids: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeCatalog(listPersonalStickers().filterNot { it in ids })
            ids.forEach { fileFor(it)?.delete() }
        }
    }

    private fun writeCatalog(ids: List<String>) {
        val stream = catalog.startWrite()
        try {
            stream.write(JournalJson.encodeToString(ids.distinct()).toByteArray())
            catalog.finishWrite(stream)
        } catch (error: Exception) {
            catalog.failWrite(stream)
            throw error
        }
    }

    companion object {
        const val MAX_IMAGE_BYTES = 32L * 1024 * 1024

        fun checkImage(file: File) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            require(options.outWidth > 0 && options.outHeight > 0) { "所选文件不是可读取的图片" }
            require(options.outWidth.toLong() * options.outHeight <= 100_000_000L) {
                "图片尺寸过大，请选择较小图片"
            }
        }

        fun writeBounded(input: InputStream, target: File, maxBytes: Long) {
            target.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                var count = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    count += read
                    require(count <= maxBytes) { "文件太大，无法导入" }
                    output.write(buffer, 0, read)
                }
            }
        }
    }
}
