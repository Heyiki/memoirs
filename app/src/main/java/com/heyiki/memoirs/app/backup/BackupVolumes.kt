package com.heyiki.memoirs.app.backup

import com.heyiki.memoirs.app.journal.JournalJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal interface VolumeDirectory {
    fun names(): Set<String>
    fun read(name: String): InputStream
    fun write(name: String): OutputStream
}

internal const val VOLUME_DOCUMENT_LIMIT = 16 * 1024 * 1024
private const val VOLUME_LIMIT = 64L * 1024 * 1024
private const val MAX_ITEMS_PER_PART = 512
private val indexPattern = Regex("拾光手记-([a-f0-9]{64})\\.memoirs-backup")
private val entryPattern = Regex("metadata\\.json|journals/[0-9]{1,6}\\.json|assets/image_[0-9]{1,6}")
private val hashPattern = Regex("[a-f0-9]{64}")

internal fun isVolumeIndex(name: String) = indexPattern.matches(name)

@Serializable
internal data class VolumeItem(val name: String, val size: Long, val sha256: String)

@Serializable
private data class VolumeIndex(val version: Int = 1, val parts: List<List<VolumeItem>>)

internal class VolumeSource(val item: VolumeItem, val open: () -> InputStream)

internal suspend fun writeVolumes(
    directory: VolumeDirectory,
    sources: List<VolumeSource>,
    progress: (Int, Int) -> Unit,
): String {
    val job = currentCoroutineContext()[Job]
    val groups = mutableListOf<List<VolumeSource>>()
    var group = mutableListOf<VolumeSource>()
    var size = 0L
    for (source in sources) {
        if (size + source.item.size > VOLUME_LIMIT || group.size == MAX_ITEMS_PER_PART) {
            groups += group
            group = mutableListOf()
            size = 0
        }
        group += source
        size += source.item.size
    }
    if (group.isNotEmpty()) groups += group
    val index = VolumeIndex(parts = groups.map { part -> part.map { it.item } })
    validateIndex(index)
    val bytes = JournalJson.encodeToString(VolumeIndex.serializer(), index).toByteArray()
    require(bytes.size <= VOLUME_DOCUMENT_LIMIT) { "备份索引过大" }
    val id = bytes.inputStream().use { backupDigest(it) }
    val prefix = "拾光手记-$id"
    val indexName = "$prefix.memoirs-backup"
    val names = directory.names()
    progress(0, groups.size)
    groups.forEachIndexed { i, part ->
        job?.ensureActive()
        val name = partName(prefix, i)
        val matches = name in names && try {
            readPart(directory, name, index.parts[i], null, job)
            true
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            false
        }
        if (!matches) {
            ZipOutputStream(directory.write(name)).use { zip ->
                zip.setLevel(0)
                part.forEach { source ->
                    zip.putNextEntry(ZipEntry(source.item.name))
                    val digest = source.open().use { copyChecked(it, zip, source.item.size, job) }
                    check(digest == source.item.sha256) { "备份过程中素材发生变化，请重试" }
                    zip.closeEntry()
                }
            }
            readPart(directory, name, index.parts[i], null, job)
        }
        progress(i + 1, groups.size)
    }
    job?.ensureActive()
    val indexAlreadyComplete = indexName in names && try {
        directory.read(indexName).use { it.readNBytesCompat(VOLUME_DOCUMENT_LIMIT) }.contentEquals(bytes)
    } catch (_: java.io.IOException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
    if (!indexAlreadyComplete) directory.write(indexName).use { it.write(bytes) }
    check(directory.read(indexName).use { it.readNBytesCompat(VOLUME_DOCUMENT_LIMIT) }.contentEquals(bytes)) {
        "备份索引未能写入，请重试"
    }
    return indexName
}

internal class VolumeRestore(
    private val directory: VolumeDirectory,
    indexName: String,
) {
    val id = indexPattern.matchEntire(indexName)?.groupValues?.get(1) ?: error("请选择有效的分卷备份")
    private val prefix = indexName.removeSuffix(".memoirs-backup")
    private val index: VolumeIndex = directory.read(indexName).use { input ->
        val bytes = input.readNBytesCompat(VOLUME_DOCUMENT_LIMIT)
        require(bytes.inputStream().use { backupDigest(it) } == id) { "备份索引校验失败" }
        JournalJson.decodeFromString<VolumeIndex>(bytes.decodeToString()).also(::validateIndex)
    }

    suspend fun stage(root: File, progress: (Int, Int) -> Unit): Map<String, File> {
        val names = directory.names()
        require(index.parts.indices.all { partName(prefix, it) in names }) { "备份缺少分卷，请将整套文件放在同一目录" }
        check(root.mkdirs() || root.isDirectory) { "无法创建恢复临时目录" }
        val job = currentCoroutineContext()[Job]
        val files = linkedMapOf<String, File>()
        File(root, "partial").deleteRecursively()
        val needed = index.parts.flatten().sumOf { item -> if (item.name.startsWith("assets/")) item.size else 0L }
        check(root.usableSpace >= needed) { "手机需留出足够空间写入恢复的素材" }
        progress(0, index.parts.size)
        index.parts.forEachIndexed { i, items ->
            job?.ensureActive()
            val completed = File(root, "part-$i")
            val ready = items.withIndex().all { (j, item) ->
                val file = File(completed, j.toString())
                file.isFile && file.length() == item.size &&
                    file.inputStream().use { copyChecked(it, null, item.size, job) } == item.sha256
            }
            if (!ready) {
                completed.deleteRecursively()
                check(root.usableSpace - needed >= items.sumOf { it.size }) { "手机空间不足，无法暂存下一卷" }
                val temp = File(root, "partial")
                temp.deleteRecursively()
                check(temp.mkdir())
                try {
                    readPart(directory, partName(prefix, i), items, temp, job)
                    check(temp.renameTo(completed)) { "无法保存恢复进度" }
                } finally {
                    temp.deleteRecursively()
                }
            }
            items.forEachIndexed { j, item -> files[item.name] = File(completed, j.toString()) }
            progress(i + 1, index.parts.size)
        }
        return files
    }
}

private fun partName(prefix: String, i: Int) = "$prefix-part-${(i + 1).toString().padStart(4, '0')}.zip"

private fun validateIndex(index: VolumeIndex) {
    require(index.version == 1) { "不支持此分卷备份版本" }
    require(index.parts.isNotEmpty() && index.parts.size <= 2048) { "备份分卷数量无效" }
    val names = hashSetOf<String>()
    index.parts.forEach { part ->
        require(part.isNotEmpty() && part.size <= MAX_ITEMS_PER_PART)
        part.forEach { item ->
            val limit = if (item.name.startsWith("assets/")) 32L * 1024 * 1024 else VOLUME_DOCUMENT_LIMIT.toLong()
            require(item.name.matches(entryPattern) && names.add(item.name) &&
                item.size in 1..limit && item.sha256.matches(hashPattern)) { "备份条目信息无效" }
        }
        require(part.sumOf { it.size } <= VOLUME_LIMIT) { "备份分卷过大" }
    }
    require("metadata.json" in names) { "缺少备份内容清单" }
}

private fun readPart(directory: VolumeDirectory, name: String, items: List<VolumeItem>, root: File?, job: Job?) {
    ZipInputStream(directory.read(name)).use { zip ->
        items.forEachIndexed { i, item ->
            val entry = zip.nextEntry
            require(entry != null && !entry.isDirectory && entry.name == item.name) { "分卷缺少文件或已损坏" }
            val digest = if (root == null) copyChecked(zip, null, item.size, job)
            else File(root, i.toString()).outputStream().use { copyChecked(zip, it, item.size, job) }
            require(digest == item.sha256) { "分卷文件校验失败" }
            zip.closeEntry()
        }
        require(zip.nextEntry == null) { "分卷包含多余文件" }
    }
}

private fun InputStream.readNBytesCompat(limit: Int): ByteArray = java.io.ByteArrayOutputStream().use { bytes ->
    val buffer = ByteArray(32 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        require(bytes.size() + count <= limit) { "备份索引过大" }
        bytes.write(buffer, 0, count)
    }
    bytes.toByteArray()
}

internal fun backupDigest(input: InputStream): String = copyChecked(input, null, null, null)

private fun copyChecked(input: InputStream, output: OutputStream?, size: Long?, job: Job?): String {
    val sha = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32 * 1024)
    var copied = 0L
    while (true) {
        job?.ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        copied += count
        require(size == null || copied <= size) { "分卷文件大小不符" }
        sha.update(buffer, 0, count)
        output?.write(buffer, 0, count)
    }
    require(size == null || copied == size) { "分卷文件不完整" }
    return sha.digest().joinToString("") { "%02x".format(it) }
}
