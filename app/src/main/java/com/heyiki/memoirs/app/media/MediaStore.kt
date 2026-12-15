package com.heyiki.memoirs.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.util.AtomicFile
import android.util.LruCache
import com.heyiki.memoirs.app.R
import com.heyiki.memoirs.app.journal.JournalJson
import com.heyiki.memoirs.app.journal.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.InputStream

internal data class IllustratedSticker(val name: String, val art: Int)

internal val illustratedStickers = mapOf(
    "builtin:paper-cat@1" to IllustratedSticker("猫咪", R.drawable.sticker_paper_cat),
    "builtin:paper-paw@1" to IllustratedSticker("猫爪", R.drawable.sticker_paper_paw),
    "builtin:paper-heart@1" to IllustratedSticker("爱心", R.drawable.sticker_paper_heart),
    "builtin:paper-flower@1" to IllustratedSticker("小花", R.drawable.sticker_paper_flower),
    "builtin:paper-leaf@1" to IllustratedSticker("枝叶", R.drawable.sticker_paper_leaf),
    "builtin:paper-camera@1" to IllustratedSticker("相机", R.drawable.sticker_paper_camera),
    "builtin:paper-drink@1" to IllustratedSticker("奶茶", R.drawable.sticker_paper_drink),
    "builtin:paper-butterfly@1" to IllustratedSticker("蝴蝶", R.drawable.sticker_paper_butterfly),
    "builtin:cozy-tea@1" to IllustratedSticker("暖茶杯", R.drawable.sticker_tea),
    "builtin:cozy-cloud@1" to IllustratedSticker("微笑云朵", R.drawable.sticker_cloud),
    "builtin:cozy-moon@1" to IllustratedSticker("晚安月亮", R.drawable.sticker_moon),
    "builtin:cozy-toast@1" to IllustratedSticker("奶油吐司", R.drawable.sticker_toast),
    "builtin:cozy-letter@1" to IllustratedSticker("爱心信封", R.drawable.sticker_letter),
    "builtin:cozy-star@1" to IllustratedSticker("小星星", R.drawable.sticker_star),
    "builtin:cozy-berry@1" to IllustratedSticker("甜草莓", R.drawable.sticker_berry),
    "builtin:cozy-book@1" to IllustratedSticker("迷你手记", R.drawable.sticker_book),
    "builtin:journal-calico@1" to IllustratedSticker("翻肚猫", R.drawable.sticker_journal_calico),
    "builtin:journal-black_cat@1" to IllustratedSticker("纸箱猫", R.drawable.sticker_journal_black_cat),
    "builtin:journal-sleepy_cat@1" to IllustratedSticker("午睡猫", R.drawable.sticker_journal_sleepy_cat),
    "builtin:journal-shiba@1" to IllustratedSticker("柴犬", R.drawable.sticker_journal_shiba),
    "builtin:journal-corgi@1" to IllustratedSticker("柯基", R.drawable.sticker_journal_corgi),
    "builtin:journal-poodle@1" to IllustratedSticker("午睡小狗", R.drawable.sticker_journal_poodle),
    "builtin:journal-daisy@1" to IllustratedSticker("小雏菊", R.drawable.sticker_journal_daisy),
    "builtin:journal-tulip@1" to IllustratedSticker("郁金香", R.drawable.sticker_journal_tulip),
    "builtin:journal-fern@1" to IllustratedSticker("尤加利枝", R.drawable.sticker_journal_fern),
    "builtin:journal-lavender@1" to IllustratedSticker("薰衣草", R.drawable.sticker_journal_lavender),
    "builtin:journal-tape_pink@1" to IllustratedSticker("粉色碎花胶带", R.drawable.sticker_journal_tape_pink),
    "builtin:journal-tape_green@1" to IllustratedSticker("绿格和纸胶带", R.drawable.sticker_journal_tape_green),
    "builtin:journal-pin_coral@1" to IllustratedSticker("珊瑚粉图钉", R.drawable.sticker_journal_pin_coral),
    "builtin:journal-pin_blue@1" to IllustratedSticker("晴空蓝图钉", R.drawable.sticker_journal_pin_blue),
)

class MediaStore(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "media").apply { mkdirs() }
    private val catalog = AtomicFile(File(app.filesDir, "personal-stickers.json"))
    private val fonts = AtomicFile(File(app.filesDir, "personal-fonts.json"))
    private val typefaces = java.util.concurrent.ConcurrentHashMap<String, Typeface>()
    private val stickerArt = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val mutex = Mutex()

    @Synchronized
    fun listPersonalStickers(): List<String> =
        if (!catalog.baseFile.exists()) emptyList()
        else JournalJson.decodeFromString(catalog.openRead().bufferedReader().use { it.readText() })

    fun listPersonalFonts(): List<String> =
        if (!fonts.baseFile.exists()) emptyList()
        else JournalJson.decodeFromString(fonts.openRead().bufferedReader().use { it.readText() })

    fun typefaceFor(id: String): Typeface = typefaces.getOrPut(id) {
        when (id) {
            "system" -> Typeface.create("sans-serif", Typeface.NORMAL)
            else -> journalFonts[id]?.let { Typeface.createFromAsset(app.assets, "fonts/${it.file}") }
                ?: fileFor(id)?.let { runCatching { checkFont(it) }.getOrNull() } ?: Typeface.DEFAULT
        }
    }

    suspend fun importFont(uri: Uri): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val id = newId()
            val target = File(root, id)
            try {
                val source = app.contentResolver.openInputStream(uri) ?: error("无法读取字体")
                source.use { writeBounded(it, target, MAX_FONT_BYTES) }
                val font = checkFont(target)
                writeIds(fonts, listPersonalFonts() + id)
                typefaces[id] = font
                id
            } catch (error: Exception) { target.delete(); throw error }
        }
    }

    fun fileFor(assetId: String): File? =
        if (assetId.matches(Regex("[a-f0-9-]{36}"))) File(root, assetId).takeIf { it.isFile }
        else null

    internal fun illustratedSticker(id: String): Bitmap? {
        if (id !in illustratedStickers) return null
        stickerArt.get(id)?.let { return it }
        val name = id.substringAfter(':').substringBefore('@')
        return app.assets.open("stickers/$name.png").use { BitmapFactory.decodeStream(it) }
            ?.also { stickerArt.put(id, it) }
    }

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
            val retained = referencedIds + listPersonalStickers() + listPersonalFonts()
            root.listFiles()?.filter { it.name !in retained }?.forEach { it.delete() }
        }
    }

    suspend fun addRestoredFiles(
        files: Map<String, File>, stickers: List<String>, fontIds: List<String> = emptyList(),
    ) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val added = mutableListOf<File>()
                try {
                    files.forEach { (id, source) ->
                        require(id.matches(Regex("[a-f0-9-]{36}")))
                        val target = File(root, id)
                        added += target
                        source.inputStream().use { writeBounded(it, target, MAX_IMAGE_BYTES) }
                        if (id in fontIds) checkFont(target) else checkImage(target)
                    }
                    writeCatalog(listPersonalStickers() + stickers)
                    writeIds(fonts, listPersonalFonts() + fontIds)
                } catch (error: Exception) {
                    added.forEach(File::delete)
                    throw error
                }
            }
        }

    suspend fun rollbackRestore(ids: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeCatalog(listPersonalStickers().filterNot { it in ids })
            writeIds(fonts, listPersonalFonts().filterNot { it in ids })
            ids.forEach { typefaces.remove(it) }
            ids.forEach { fileFor(it)?.delete() }
        }
    }

    private fun writeCatalog(ids: List<String>) = writeIds(catalog, ids)

    private fun writeIds(file: AtomicFile, ids: List<String>) {
        val stream = file.startWrite()
        try {
            stream.write(JournalJson.encodeToString(ids.distinct()).toByteArray())
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    companion object {
        const val MAX_IMAGE_BYTES = 32L * 1024 * 1024
        const val MAX_FONT_BYTES = 16L * 1024 * 1024

        fun checkFont(file: File): Typeface {
            require(file.length() in 12..MAX_FONT_BYTES) { "字体文件无效或超过 16 MB" }
            val header = file.inputStream().use { input -> ByteArray(4).also { require(input.read(it) == 4) } }
            require(header.contentEquals(byteArrayOf(0, 1, 0, 0)) ||
                header.contentEquals("OTTO".toByteArray(Charsets.US_ASCII))) { "请选择 TTF 或 OTF 字体文件" }
            return try { Typeface.createFromFile(file) }
            catch (_: RuntimeException) { error("无法读取这个字体，请选择有效的 TTF 或 OTF 文件") }
        }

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
