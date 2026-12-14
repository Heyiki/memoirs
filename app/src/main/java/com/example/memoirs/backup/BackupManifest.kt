package com.example.memoirs.backup

import com.example.memoirs.journal.ElementKind
import com.example.memoirs.journal.Journal
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class BackupAsset(val id: String, val key: String, val sha256: String)

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val journals: List<Journal>,
    val stickers: List<String>,
    val assets: List<BackupAsset>,
)

fun validateManifest(manifest: BackupManifest) {
    require(manifest.formatVersion == 1) { "不支持此备份版本" }
    require(manifest.journals.size <= 10_000) { "备份中的记录过多" }
    require(manifest.assets.size <= 2048) { "备份中的图片过多" }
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
    require(manifest.stickers.all { it in assetIds }) { "备份缺少贴纸图片" }
    require(manifest.journals.map { it.id }.distinct().size == manifest.journals.size)
    manifest.journals.forEach { journal ->
        LocalDate.parse(journal.date)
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
                if (element.kind != ElementKind.TEXT) {
                    require(element.assetId in assetIds || element.assetId in STICKER_IDS) {
                        "备份缺少页面图片"
                    }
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
val STICKER_IDS = setOf(
    "builtin:rabbit@1", "builtin:duck@1", "builtin:bear@1",
)
