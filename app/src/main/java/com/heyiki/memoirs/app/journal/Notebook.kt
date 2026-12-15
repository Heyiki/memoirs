package com.heyiki.memoirs.app.journal

import kotlinx.serialization.Serializable

@Serializable
data class Notebook(
    val id: String = newId(),
    val name: String,
    val cover: String = "honey",
    val coverColor: Long? = null,
    val coverImageId: String? = null,
    val coverStickerId: String? = null,
) {
    companion object {
        val Default = Notebook("daily", "生活日记", "honey")
        val covers = setOf("honey", "sky", "sage")
    }
}

internal val notebookColorRange = 0xFF000000L..0xFFFFFFFFL
