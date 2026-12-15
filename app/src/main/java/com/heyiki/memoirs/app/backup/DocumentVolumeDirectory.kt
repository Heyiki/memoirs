package com.heyiki.memoirs.app.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

internal class DocumentVolumeDirectory(
    private val resolver: ContentResolver,
    private val tree: Uri,
) : VolumeDirectory {
    private data class Entry(val uri: Uri, val modified: Long)
    private val entries = linkedMapOf<String, Entry>()
    private val id = DocumentsContract.getTreeDocumentId(tree)
    private val directory = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    override fun names(): Set<String> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        entries.clear()
        resolver.query(
            children,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED),
            null, null, null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)
                if (cursor.getString(2) != Document.MIME_TYPE_DIR &&
                    (isVolumeIndex(name) || name.matches(partPattern))) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                    check(entries.put(name, Entry(uri, cursor.getLong(3))) == null) { "目录里有重名的备份文件" }
                }
            }
        } ?: error("无法读取备份目录")
        return entries.keys.toSet()
    }

    fun backups(): List<Pair<String, Long>> = names().filter(::isVolumeIndex)
        .map { it to entries.getValue(it).modified }.sortedByDescending { it.second }

    override fun read(name: String) =
        resolver.openInputStream(entries[name]?.uri ?: error("备份文件不存在")) ?: error("无法读取备份文件")

    override fun write(name: String): java.io.OutputStream {
        val type = if (name.endsWith(".zip")) "application/zip" else "application/octet-stream"
        val uri = entries[name]?.uri ?: (
            DocumentsContract.createDocument(resolver, directory, type, name) ?: error("无法创建备份文件")
        ).also { created ->
            val actualName = resolver.query(created, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            check(actualName == name) { "此目录不支持保留备份文件名，请选择手机本地目录" }
            entries[name] = Entry(created, 0)
        }
        return resolver.openOutputStream(uri, "wt") ?: error("无法写入备份文件")
    }

    private companion object {
        val partPattern = Regex("拾光手记-[a-f0-9]{64}-part-[0-9]{4}\\.zip")
    }
}
