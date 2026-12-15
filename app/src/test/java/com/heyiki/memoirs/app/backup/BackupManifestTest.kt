package com.heyiki.memoirs.app.backup

import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.PaperElement
import org.junit.Test

class BackupManifestTest {
    private fun empty() = BackupManifest(journals = listOf(Journal.create()), stickers = emptyList(), assets = emptyList())

    @Test
    fun `blank journal is valid`() {
        validateManifest(empty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `future version is rejected`() {
        validateManifest(empty().copy(formatVersion = 2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `path traversal is rejected`() {
        validateManifest(empty().copy(assets = listOf(
            BackupAsset("00000000-0000-0000-0000-000000000000", "../secret", "a".repeat(64)),
        )))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing reusable sticker is rejected`() {
        validateManifest(empty().copy(stickers = listOf("missing")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing page image is rejected`() {
        val journal = Journal.create()
        val page = journal.pages.single().copy(elements = listOf(
            PaperElement(kind = ElementKind.IMAGE, assetId = "missing"),
        ))
        validateManifest(empty().copy(journals = listOf(journal.copy(pages = listOf(page)))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing last page is rejected`() {
        validateManifest(empty().copy(journals = listOf(Journal.create().copy(lastPageId = "missing"))))
    }
}
