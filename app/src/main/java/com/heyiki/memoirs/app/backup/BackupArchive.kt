package com.heyiki.memoirs.app.backup

import android.content.Context
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalJson
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.newId
import com.heyiki.memoirs.app.media.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.UUID

class BackupArchive(
    private val context: Context,
    private val repository: JournalRepository,
    private val media: MediaStore,
) {
    private suspend fun snapshot(): Pair<BackupManifest, Map<String, File>> {
        val journals = repository.all()
        val stickers = media.listPersonalStickers()
        val fonts = media.listPersonalFonts()
        val notebooks = repository.allNotebooks()
        val ids = (journals.flatMap { journal ->
            journal.pages.flatMap { page -> page.elements.flatMap { listOf(it.assetId, it.fontAssetId) } }
        } + stickers + fonts + notebooks.flatMap { listOfNotNull(it.coverImageId, it.coverStickerId) })
            .filter { it.isNotBlank() && it !in STICKER_IDS && it !in BUILTIN_FONT_IDS }.distinct()
        val files = ids.associateWith { id ->
            media.fileFor(id) ?: error("有图片缺失，请检查手账后重试")
        }
        val assets = ids.mapIndexed { index, id ->
            BackupAsset(id, "image_$index", files.getValue(id).inputStream().use(::backupDigest))
        }
        return BackupManifest(journals = journals, stickers = stickers, assets = assets, fonts = fonts, notebooks = notebooks) to files
    }

    internal suspend fun exportVolumes(directory: VolumeDirectory, progress: (Int, Int) -> Unit = { _, _ -> }): String =
        withContext(Dispatchers.IO) {
            val (manifest, files) = snapshot()
            validateManifest(manifest)
            val documents = buildList {
                fun document(name: String, encode: () -> String) {
                    val bytes = encode().toByteArray()
                    require(bytes.size <= VOLUME_DOCUMENT_LIMIT) { "单篇手记或素材清单过大，无法备份" }
                    add(VolumeSource(VolumeItem(name, bytes.size.toLong(), bytes.inputStream().use(::backupDigest))) {
                        encode().byteInputStream()
                    })
                }
                document("metadata.json") { JournalJson.encodeToString(manifest.copy(journals = emptyList())) }
                manifest.journals.forEachIndexed { i, journal ->
                    document("journals/$i.json") { JournalJson.encodeToString(journal) }
                }
                manifest.assets.forEach { asset ->
                    val file = files.getValue(asset.id)
                    add(VolumeSource(VolumeItem("assets/${asset.key}", file.length(), asset.sha256), file::inputStream))
                }
            }
            writeVolumes(directory, documents, progress)
        }

    internal suspend fun restoreVolumes(
        directory: VolumeDirectory,
        indexName: String,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        restoreLock.withLock {
            directory.names()
            val restore = VolumeRestore(directory, indexName)
            val stage = File(context.cacheDir, "volume-restore-${restore.id}")
            if (repository.hasRestoredBackup(restore.id)) {
                stage.deleteRecursively()
                return@withLock 0
            }
            val entries = restore.stage(stage, progress)
            val metadata = JournalJson.decodeFromString<BackupManifest>(entries.getValue("metadata.json").readText())
            require(metadata.journals.isEmpty()) { "分卷清单格式无效" }
            val journals = entries.filterKeys { it.startsWith("journals/") }.values.map { file ->
                JournalJson.decodeFromString<Journal>(file.readText())
            }
            val manifest = metadata.copy(journals = journals)
            val assets = entries.filterKeys { it.startsWith("assets/") }
            require(stage.usableSpace >= assets.values.sumOf { it.length() }) { "手机空间不足，无法写入恢复的素材" }
            val count = importManifest(manifest, assets, restore.id)
            stage.deleteRecursively()
            count
        }
    }

    private suspend fun importManifest(manifest: BackupManifest, entries: Map<String, File>, backupId: String): Int {
        var importedIds = emptySet<String>()
        var committed = false
        try {
            validateManifest(manifest)
            val expected = manifest.assets.map { "assets/${it.key}" }.toSet()
            require(entries.keys == expected) { "备份文件不完整或包含多余文件" }
            manifest.assets.forEach { asset ->
                val file = entries.getValue("assets/${asset.key}")
                require(file.inputStream().use(::backupDigest) == asset.sha256) { "备份图片校验失败" }
                if (asset.id in manifest.fonts) MediaStore.checkFont(file) else MediaStore.checkImage(file)
            }
            val idMap = manifest.assets.associate { asset ->
                asset.id to UUID.nameUUIDFromBytes("$backupId:${asset.id}".toByteArray()).toString()
            }
            val notebookIds = manifest.notebooks.associate { it.id to if (it.id == "daily") "daily" else newId() }
            val restoredNotebooks = manifest.notebooks.filterNot { it.id == "daily" }.map {
                it.copy(id = notebookIds.getValue(it.id), coverImageId = it.coverImageId?.let(idMap::getValue),
                    coverStickerId = it.coverStickerId?.let { id -> idMap[id] ?: id })
            }
            val restored = manifest.journals.map { journal ->
                val pageIds = journal.pages.associate { it.id to newId() }
                journal.copy(
                    id = newId(),
                    notebookId = notebookIds.getValue(journal.notebookId),
                    lastPageId = pageIds.getValue(journal.lastPageId),
                    pages = journal.pages.map { page ->
                        page.copy(
                            id = pageIds.getValue(page.id),
                            elements = page.elements.map { element ->
                                element.copy(
                                    id = newId(),
                                    assetId = idMap[element.assetId] ?: element.assetId,
                                    fontAssetId = idMap[element.fontAssetId] ?: element.fontAssetId,
                                )
                            },
                            strokes = page.strokes.map { it.copy(id = newId()) },
                        )
                    },
                )
            }
            withContext(NonCancellable) {
                importedIds = idMap.values.toSet()
                media.addRestoredFiles(
                    manifest.assets.associate { idMap.getValue(it.id) to entries.getValue("assets/${it.key}") },
                    manifest.stickers.map { idMap.getValue(it) },
                    manifest.fonts.map { idMap.getValue(it) },
                )
                repository.importAll(restored, restoredNotebooks, backupId)
                committed = true
            }
            return restored.size
        } finally {
            if (!committed && importedIds.isNotEmpty()) {
                withContext(NonCancellable) { media.rollbackRestore(importedIds) }
            }
        }
    }

    companion object {
        private val restoreLock = Mutex()
    }
}
