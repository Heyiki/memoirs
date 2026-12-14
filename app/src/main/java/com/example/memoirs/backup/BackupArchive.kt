package com.example.memoirs.backup

import android.content.Context
import com.example.memoirs.journal.JournalJson
import com.example.memoirs.journal.JournalRepository
import com.example.memoirs.journal.newId
import com.example.memoirs.media.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupArchive(
    private val context: Context,
    private val repository: JournalRepository,
    private val media: MediaStore,
) {
    suspend fun export(output: OutputStream) = withContext(Dispatchers.IO) {
        val journals = repository.all()
        val stickers = media.listPersonalStickers()
        val ids = (journals.flatMap { journal ->
            journal.pages.flatMap { page -> page.elements.map { it.assetId } }
        } + stickers).filter { it.isNotBlank() && it !in STICKER_IDS }.distinct()
        val files = ids.associateWith { id ->
            media.fileFor(id) ?: error("有图片缺失，请检查手账后重试")
        }
        val assets = ids.mapIndexed { index, id ->
            BackupAsset(id, "image_$index", digest(files.getValue(id)))
        }
        val manifest = BackupManifest(journals = journals, stickers = stickers, assets = assets)
        validateManifest(manifest)
        val manifestBytes = JournalJson.encodeToString(manifest).toByteArray()
        require(manifestBytes.size <= MAX_MANIFEST_BYTES) { "手账内容过多，无法生成备份" }
        require(files.values.all { it.length() <= MediaStore.MAX_IMAGE_BYTES }) { "备份图片过大" }
        require(manifestBytes.size + files.values.sumOf { it.length() } <= MAX_ARCHIVE_BYTES) {
            "备份内容超过 256 MB，请减少图片后重试"
        }
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestBytes)
            zip.closeEntry()
            assets.forEach { asset ->
                zip.putNextEntry(ZipEntry("assets/${asset.key}"))
                files.getValue(asset.id).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    suspend fun restore(input: InputStream): Int = withContext(Dispatchers.IO) {
        val stage = File(context.cacheDir, "restore-${newId()}").apply {
            check(mkdirs()) { "无法创建恢复临时目录" }
        }
        var importedIds = emptySet<String>()
        var committed = false
        try {
            val entries = readArchive(input, stage)
            val manifestFile = entries["manifest.json"] ?: error("不是手账备份文件")
            require(manifestFile.length() <= MAX_MANIFEST_BYTES) { "备份清单过大" }
            val manifest = JournalJson.decodeFromString<BackupManifest>(manifestFile.readText())
            validateManifest(manifest)
            val expected = manifest.assets.map { "assets/${it.key}" }.toSet() + "manifest.json"
            require(entries.keys == expected) { "备份文件不完整或包含多余文件" }
            manifest.assets.forEach { asset ->
                val file = entries.getValue("assets/${asset.key}")
                require(digest(file) == asset.sha256) { "备份图片校验失败" }
                MediaStore.checkImage(file)
            }
            val idMap = manifest.assets.associate { it.id to newId() }
            val restored = manifest.journals.map { journal ->
                val pageIds = journal.pages.associate { it.id to newId() }
                journal.copy(
                    id = newId(),
                    lastPageId = pageIds.getValue(journal.lastPageId),
                    pages = journal.pages.map { page ->
                        page.copy(
                            id = pageIds.getValue(page.id),
                            elements = page.elements.map { element ->
                                element.copy(
                                    id = newId(),
                                    assetId = idMap[element.assetId] ?: element.assetId,
                                )
                            },
                            strokes = page.strokes.map { it.copy(id = newId()) },
                        )
                    },
                )
            }
            importedIds = idMap.values.toSet()
            media.addRestoredFiles(
                manifest.assets.associate { idMap.getValue(it.id) to entries.getValue("assets/${it.key}") },
                manifest.stickers.map { idMap.getValue(it) },
            )
            repository.importAll(restored)
            committed = true
            restored.size
        } finally {
            if (!committed && importedIds.isNotEmpty()) {
                withContext(NonCancellable) { media.rollbackRestore(importedIds) }
            }
            stage.deleteRecursively()
        }
    }

    private fun readArchive(input: InputStream, stage: File): Map<String, File> {
        val entries = linkedMapOf<String, File>()
        var totalBytes = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && entries.size < 2049) { "备份条目过多或格式错误" }
                require(entry.name == "manifest.json" || entry.name.matches(Regex("assets/[a-zA-Z0-9_-]+"))) {
                    "备份包含无效路径"
                }
                require(entry.name !in entries) { "备份包含重复条目" }
                val limit = if (entry.name == "manifest.json") MAX_MANIFEST_BYTES else MediaStore.MAX_IMAGE_BYTES
                val file = File(stage, entries.size.toString())
                var entryBytes = 0L
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        entryBytes += read
                        totalBytes += read
                        require(entryBytes <= limit && totalBytes <= MAX_ARCHIVE_BYTES) {
                            "备份过大，请减少记录或图片后重试"
                        }
                        output.write(buffer, 0, read)
                    }
                }
                entries[entry.name] = file
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sha.update(buffer, 0, read)
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_MANIFEST_BYTES = 16L * 1024 * 1024
        private const val MAX_ARCHIVE_BYTES = 256L * 1024 * 1024
    }
}
