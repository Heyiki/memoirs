package com.heyiki.memoirs.app.media

internal data class JournalFont(val name: String, val file: String)

internal val journalFonts = mapOf(
    "builtin:kuaile@1" to JournalFont("站酷快乐体", "zcool_kuaile.ttf"),
    "builtin:xiaowei@1" to JournalFont("站酷小薇体", "ZCOOLXiaoWei-Regular.ttf"),
    "builtin:longcang@1" to JournalFont("龙藏体", "LongCang-Regular.ttf"),
    "builtin:mashan@1" to JournalFont("马善政楷体", "MaShanZheng-Regular.ttf"),
)
