package com.heyiki.memoirs.app.backup

import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.Notebook
import com.heyiki.memoirs.app.journal.notebookColorRange
import com.heyiki.memoirs.app.media.journalFonts
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

@Serializable
data class BackupAsset(val id: String, val key: String, val sha256: String)

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val journals: List<Journal>,
    val stickers: List<String>,
    val assets: List<BackupAsset>,
    val fonts: List<String> = emptyList(),
    val notebooks: List<Notebook> = listOf(Notebook.Default),
)

fun validateManifest(manifest: BackupManifest) {
    require(manifest.formatVersion == 1) { "不支持此备份版本" }
    require(manifest.assets.map { it.id }.distinct().size == manifest.assets.size) {
        "备份包含重复图片"
    }
    require(manifest.assets.map { it.key }.distinct().size == manifest.assets.size) {
        "备份包含重复文件名"
    }
    manifest.assets.forEach {
        require(it.key.matches(Regex("[a-zA-Z0-9_-]+"))) { "备份文件名无效" }
        require(it.sha256.matches(Regex("[a-f0-9]{64}"))) { "备份校验信息无效" }
        require(it.id.matches(Regex("[a-f0-9-]{36}"))) { "备份图片标识无效" }
    }
    val assetIds = manifest.assets.map { it.id }.toSet()
    require(manifest.fonts.distinct().size == manifest.fonts.size && manifest.fonts.all { it in assetIds })
    require(manifest.stickers.none { it in manifest.fonts })
    require(manifest.stickers.all { it in assetIds }) { "备份缺少贴纸图片" }
    require(manifest.notebooks.map { it.id }.distinct().size == manifest.notebooks.size)
    require(manifest.notebooks.size <= 1000)
    val notebookIds = manifest.notebooks.map { it.id }.toSet()
    manifest.notebooks.forEach {
        require(it.id == "daily" || it.id.matches(Regex("[a-f0-9-]{36}")))
        require(it.name.isNotBlank() && it.name.length <= 24 && it.cover in Notebook.covers)
        require(it.coverColor == null || it.coverColor in notebookColorRange)
        require(it.coverImageId == null || (it.coverImageId in assetIds && it.coverImageId !in manifest.fonts)) {
            "备份缺少笔记本封面图片"
        }
        require(it.coverStickerId == null || it.coverStickerId in STICKER_IDS ||
            (it.coverStickerId in assetIds && it.coverStickerId !in manifest.fonts)) {
            "备份缺少笔记本封面贴纸"
        }
    }
    require(manifest.journals.map { it.id }.distinct().size == manifest.journals.size)
    manifest.journals.forEach { journal ->
        require(journal.notebookId in notebookIds) { "备份缺少笔记本" }
        LocalDate.parse(journal.date)
        LocalTime.parse(journal.time)
        require(journal.pages.isNotEmpty() && journal.pages.size <= 1000)
        require(journal.pages.map { it.id }.distinct().size == journal.pages.size)
        require(journal.pages.any { it.id == journal.lastPageId })
        journal.pages.forEach { page ->
            require(page.paperAssetId in PAPER_IDS) { "备份使用了不支持的纸样" }
            require(page.elements.size <= 10_000 && page.strokes.size <= 100_000)
            page.elements.forEach { element ->
                val pose = element.pose
                require(listOf(pose.x, pose.y, pose.width, pose.height, pose.rotation).all(Float::isFinite))
                require(pose.width > 0f && pose.height > 0f)
                require(element.fontSize.isFinite() && element.fontSize > 0f)
                require(element.fontAssetId in BUILTIN_FONT_IDS || element.fontAssetId in manifest.fonts) {
                    "备份缺少字体"
                }
                if (element.kind != ElementKind.TEXT) {
                    require(element.assetId in assetIds || element.assetId in STICKER_IDS) {
                        "备份缺少页面图片"
                    }
                    require(element.assetId !in manifest.fonts)
                }
            }
            page.strokes.forEach { stroke ->
                require(stroke.width.isFinite() && stroke.width > 0f)
                require(stroke.points.isNotEmpty() && stroke.points.size <= 1_000_000)
                require(stroke.points.all { it.x.isFinite() && it.y.isFinite() })
            }
        }
    }
}

val PAPER_IDS = setOf("grid@1", "line@1", "pink@1")
internal val BUILTIN_FONT_IDS = journalFonts.keys + "system"
val STICKER_IDS = setOf(
    "builtin:rabbit@1", "builtin:duck@1", "builtin:bear@1", "builtin:cat@1",
) + com.heyiki.memoirs.app.media.illustratedStickers.keys
