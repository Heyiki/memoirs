package com.heyiki.memoirs.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heyiki.memoirs.app.R
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.heyiki.memoirs.app.journal.Notebook
import com.heyiki.memoirs.app.media.MediaStore
import com.heyiki.memoirs.app.media.illustratedStickers

internal fun notebookColor(cover: String) = when (cover) {
    "sky" -> Color(0xFFD4E1E9)
    "sage" -> Color(0xFFDDE3CB)
    else -> Color(0xFFF5DAB4)
}

@Composable
internal fun NotebookShelf(notebooks: List<Notebook>, media: MediaStore, selectedId: String, select: (String) -> Unit,
    add: () -> Unit, edit: (Notebook) -> Unit, delete: (Notebook) -> Unit) {
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(
        0f to Color(0xFFBB8B62), .22f to Color(0xFFE5BD93), 1f to Color(0xFFF2D6B4)))) {
        Image(painterResource(R.drawable.reference_shelf_plank), null,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(19.dp), contentScale = ContentScale.FillBounds)
        LazyRow(contentPadding = PaddingValues(horizontal = 13.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth().height(151.dp).testTag("notebookShelf")) {
            items(notebooks, key = { it.id }) { book ->
                val selected = book.id == selectedId
                val shape = RoundedCornerShape(6.dp, 8.dp, 8.dp, 6.dp)
                val color = book.coverColor?.let { Color(it) } ?: notebookColor(book.cover)
                val photo = rememberJournalThumbnail(book.coverImageId, media)
                val tint = remember(color) { coverTint(color) }
                Box(Modifier.padding(top = 11.dp).size(77.dp, 138.dp)) {
                    Canvas(Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(10.dp, 17.dp)) {
                        val ribbon = Path().apply {
                            lineTo(size.width, 0f)
                            lineTo(size.width, size.height)
                            lineTo(size.width / 2, size.height * .72f)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(ribbon, Brush.horizontalGradient(listOf(Color(0xFFB68043), color, Color(0xFFBC854B))))
                    }
                    Box(Modifier.fillMaxWidth().height(125.dp).clip(shape).background(Color(0xFF634531))
                        .clickable { select(book.id) }.testTag("notebook-${book.id}")) {
                        Box(Modifier.fillMaxSize().padding(start = 3.dp, top = 3.dp, end = 2.dp, bottom = 3.dp)
                            .clip(shape).background(Color(0xFFF4D9AE)))
                        Image(painterResource(R.drawable.notebook_cover_texture), null,
                            Modifier.fillMaxSize().padding(end = 2.dp, bottom = 2.dp),
                            contentScale = ContentScale.FillBounds, colorFilter = tint)
                        Box(Modifier.fillMaxHeight().width(8.dp).background(Brush.horizontalGradient(
                            listOf(Color(0x80452112), Color(0x25FFEACD)))))
                        Box(Modifier.align(Alignment.TopCenter).padding(start = 5.dp, top = 24.dp)
                            .size(53.dp, 49.dp).clip(RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                            val artwork = Modifier.fillMaxSize()
                            when {
                                book.coverStickerId != null -> CoverSticker(book.coverStickerId, media, artwork)
                                photo != null -> Image(photo, "封面图片", artwork, contentScale = ContentScale.Crop)
                                else -> {
                                    val motif = when (book.cover) {
                                        "sky" -> R.drawable.notebook_mountain
                                        "sage" -> R.drawable.notebook_sprig
                                        else -> R.drawable.reference_cat
                                    }
                                    Image(painterResource(motif), null, artwork, contentScale = ContentScale.Fit)
                                }
                            }
                        }
                        Text(book.name, Modifier.align(Alignment.TopCenter).padding(start = 9.dp, end = 4.dp, top = 80.dp)
                            .background(if (book.cover == "honey" && book.coverColor == null) Color(0xFFF5D3A2)
                                else PaperWhite.copy(alpha = if (selected) .85f else .55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 3.dp), color = Ink,
                            fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontSize = 12.sp,
                            lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                    NotebookMenu(book, { edit(book) }, { delete(book) }, Modifier.align(Alignment.TopEnd))
                }
            }
            item {
                val shape = RoundedCornerShape(8.dp)
                Box(Modifier.padding(top = 11.dp).size(77.dp, 125.dp).clip(shape)
                    .background(Color(0xFFFAEBDC)).border(1.dp, Color(0xFFD9AA80), shape).clickable(onClick = add)) {
                    Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                        drawRoundRect(Color(0xFFCEAC91), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
                    }
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Add, null, tint = Teal)
                        Text("新建本子", Modifier.padding(top = 6.dp), fontSize = 12.sp, color = Teal)
                    }
                }
            }
        }
    }
}

private fun coverTint(color: Color): ColorFilter {
    // Neutral gray maps to the chosen color while the original highlights and shadows remain visible.
    val contrast = .82f
    fun offset(channel: Float) = channel * 255f - 128f * contrast
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        contrast, 0f, 0f, 0f, offset(color.red),
        0f, contrast, 0f, 0f, offset(color.green),
        0f, 0f, contrast, 0f, offset(color.blue),
        0f, 0f, 0f, 1f, 0f,
    )))
}

@Composable
internal fun NotebookMenu(book: Notebook, edit: () -> Unit, delete: () -> Unit, modifier: Modifier = Modifier) {
    if (book.id == Notebook.Default.id) return
    var menu by remember(book.id) { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Outlined.MoreHoriz, "管理笔记本 ${book.name}", Modifier.size(23.dp)
                .background(PaperWhite.copy(alpha = .92f), CircleShape).padding(2.dp), tint = Ink)
        }
        PaperMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("编辑笔记本", color = Ink) }, onClick = { menu = false; edit() })
            DropdownMenuItem(text = { Text("删除笔记本", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; delete() })
        }
    }
}

@Composable
private fun CoverSticker(id: String, media: MediaStore, modifier: Modifier = Modifier, description: String? = null) {
    val builtIn = illustratedStickers[id]
    val personal = rememberJournalThumbnail(id.takeIf { builtIn == null }, media)
    if (builtIn != null) Image(painterResource(builtIn.art), description, modifier, contentScale = ContentScale.Fit)
    else if (personal != null) Image(personal, description, modifier, contentScale = ContentScale.Fit)
}

@Composable
internal fun NotebookDialog(original: Notebook?, media: MediaStore, dismiss: () -> Unit, save: (Notebook, Uri?) -> Unit) {
    val book = remember(original) { original ?: Notebook(name = "") }
    var name by remember(book.id) { mutableStateOf(book.name) }
    var cover by remember(book.id) { mutableStateOf(book.cover) }
    var custom by remember(book.id) { mutableStateOf(book.coverColor != null) }
    var hex by remember(book.id) { mutableStateOf(book.coverColor?.and(0xFFFFFFL)?.toString(16)?.padStart(6, '0')?.uppercase() ?: "F5DAB4") }
    val color = hex.takeIf { it.length == 6 }?.toLongOrNull(16)?.plus(0xFF000000L)
    var photo by remember { mutableStateOf<Uri?>(null) }
    var photoId by remember(book.id) { mutableStateOf(book.coverImageId) }
    var stickerId by remember(book.id) { mutableStateOf(book.coverStickerId) }
    var stickerPicker by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photo = uri
            photoId = null
            stickerId = null
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (original == null) "给日子一个小窝" else "编辑笔记本") }, containerColor = PaperWhite,
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { if (it.length <= 24) name = it }, label = { Text("笔记本名称") },
                singleLine = true, modifier = Modifier.testTag("notebookName"))
            Text("选一个封面颜色", Modifier.padding(top = 20.dp, bottom = 12.dp), color = Teal)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("honey" to "奶油杏", "sky" to "晴空蓝", "sage" to "鼠尾草绿").forEach { (id, label) ->
                    FilterChip(!custom && cover == id, { cover = id; custom = false }, label = { Text(label, fontSize = 11.sp) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(containerColor = notebookColor(id), selectedContainerColor = notebookColor(id)))
                }
            }
            FilterChip(custom, { custom = true }, label = { Text("自定义颜色") }, shape = CircleShape)
            if (custom) {
                val rgb = hex.toIntOrNull(16) ?: 0
                listOf("红" to 16, "绿" to 8, "蓝" to 0).forEach { (label, shift) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.width(32.dp))
                        Slider(value = ((rgb shr shift) and 255).toFloat(), onValueChange = { value ->
                            val updated = (rgb and (255 shl shift).inv()) or (value.toInt() shl shift)
                            hex = updated.toString(16).padStart(6, '0').uppercase()
                        }, modifier = Modifier.weight(1f).height(35.dp).testTag("cover-channel-$shift"), valueRange = 0f..255f)
                    }
                }
                OutlinedTextField(hex, { value -> hex = value.filter { it in "0123456789ABCDEFabcdef" }.take(6).uppercase() },
                    label = { Text("十六进制颜色") }, prefix = { Text("#") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    supportingText = { Text("输入 6 位色值，例如 F5DAB4") },
                    trailingIcon = {
                        color?.let { Box(Modifier.size(20.dp).background(Color(it), CircleShape)) }
                    }, modifier = Modifier.testTag("notebookColor"))
            }
            Column(Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, shape = CircleShape) {
                    Icon(Icons.Outlined.Photo, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photo == null && photoId == null) "选择封面图片" else "更换封面图片")
                }
                OutlinedButton(onClick = { stickerPicker = true }, shape = CircleShape) {
                    Icon(Icons.Outlined.SentimentSatisfiedAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (stickerId == null) "选择封面贴纸" else "更换封面贴纸")
                }
                val savedPhoto = rememberJournalThumbnail(photoId, media)
                if (stickerId != null || photo != null || photoId != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    stickerId?.let { CoverSticker(it, media, Modifier.size(44.dp), "已选封面贴纸") }
                    savedPhoto?.let { Image(it, "当前封面图片", Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
                    if (photo != null) Text("已选图片")
                    TextButton(onClick = { photo = null; photoId = null; stickerId = null }) { Text("恢复默认图案") }
                }
            }
        } },
        confirmButton = {
            Button(enabled = name.isNotBlank() && (!custom || color != null), shape = CircleShape,
                onClick = { save(book.copy(name = name, cover = cover, coverColor = color.takeIf { custom },
                    coverImageId = photoId, coverStickerId = stickerId), photo) }) { Text(if (original == null) "创建笔记本" else "保存修改") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
    if (stickerPicker) {
        val stickers = remember { illustratedStickers.keys.toList() + media.listPersonalStickers() }
        AlertDialog(onDismissRequest = { stickerPicker = false }, title = { Text("选择封面贴纸") }, containerColor = PaperWhite,
            text = {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    stickers.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { id ->
                                val label = illustratedStickers[id]?.name ?: "我的贴纸 ${stickers.indexOf(id) - illustratedStickers.size + 1}"
                                CoverSticker(id, media, Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (id == stickerId) PaperEdge else Desk).clickable {
                                        stickerId = id
                                        photo = null
                                        photoId = null
                                        stickerPicker = false
                                    }.padding(4.dp), label)
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { stickerPicker = false }) { Text("取消") } })
    }
}

