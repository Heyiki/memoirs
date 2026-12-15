package com.heyiki.memoirs.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import com.heyiki.memoirs.app.R
import com.heyiki.memoirs.app.editor.PaperSurface
import com.heyiki.memoirs.app.editor.renderPaperBitmap
import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.Notebook
import com.heyiki.memoirs.app.journal.PAPER_HEIGHT
import com.heyiki.memoirs.app.journal.PAPER_WIDTH
import com.heyiki.memoirs.app.journal.filterJournals
import com.heyiki.memoirs.app.media.MediaStore
import com.heyiki.memoirs.app.media.JournalPicturesFolder
import com.heyiki.memoirs.app.media.saveJournalImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val listDateFormat = DateTimeFormatter.ofPattern("M月d日 EEE", Locale.SIMPLIFIED_CHINESE)

private object FooterAtBottom : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        with(Arrangement.Top) { arrange(totalSize, sizes, outPositions) }
        if (sizes.isNotEmpty()) {
            val last = sizes.lastIndex
            outPositions[last] = maxOf(outPositions[last], totalSize - sizes[last])
        }
    }
}

@Composable
internal fun JournalListScreen(entries: List<Journal>, state: JournalAppState, media: MediaStore, settings: () -> Unit) {
    val booksFlow = remember(state.repository) { state.repository.observeNotebooks() }
    val books by booksFlow.collectAsState(initial = listOf(Notebook.Default))
    val currentBook = books.find { it.id == state.notebookId } ?: Notebook.Default
    val notebookEntries = entries.filter { it.notebookId == state.notebookId }
    val start = state.homeFilterStart?.let(LocalDateTime::parse)
    val end = state.homeFilterEnd?.let(LocalDateTime::parse)
    val history = state.notebookHistory
    val shown = if (history) filterJournals(notebookEntries, start, end) else filterJournals(notebookEntries).take(5)
    val today = LocalDate.now()
    val periods = listOf("全部" to null, "今年" to today.withDayOfYear(1), "本月" to today.withDayOfMonth(1),
        "本周" to today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    var calendar by remember { mutableStateOf<String?>(null) }
    var showNotebookDialog by remember { mutableStateOf(false) }
    var notebookToEdit by remember { mutableStateOf<Notebook?>(null) }
    var switchNotebook by remember { mutableStateOf(false) }
    var notebookToDelete by remember { mutableStateOf<Notebook?>(null) }
    var entryToDelete by remember { mutableStateOf<Journal?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val listState = key(history) { rememberLazyListState() }
    val pastFirstRecord by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    LaunchedEffect(history, state.notebookId, start, end) {
        if (history) listState.scrollToItem(0)
    }
    var savingImages by remember { mutableStateOf(false) }
    var pickingImageFolder by remember { mutableStateOf(false) }
    var previewEntry by remember { mutableStateOf<Journal?>(null) }
    var imageSaveError by remember { mutableStateOf(false) }
    fun saveImages(entry: Journal, folder: Uri? = null) {
        savingImages = true
        imageSaveError = false
        scope.launch {
            val message = try {
                val count = saveJournalImages(context, entry, media, folder).size
                previewEntry = null
                val location = if (folder == null) JournalPicturesFolder else "所选文件夹"
                "已保存 $count 张图片到 $location"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                imageSaveError = true
                null
            } finally {
                savingImages = false
            }
            if (message != null) snackbar.showSnackbar(message)
        }
    }
    val chooseImageFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        pickingImageFolder = false
        val entry = previewEntry
        if (entry != null && folder != null) saveImages(entry, folder)
    }
    fun export(entry: Journal) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveImages(entry)
        else {
            pickingImageFolder = true
            chooseImageFolder.launch(null)
        }
    }
    val deleted = state.deletedJournal
    LaunchedEffect(deleted) {
        if (deleted != null) {
            if (snackbar.showSnackbar("已删除手账", "撤销", withDismissAction = true) == SnackbarResult.ActionPerformed) {
                state.undoDeletion(deleted)
            } else state.clearDeletion(deleted.id)
        }
    }

    BackHandler(history) { state.notebookHistory = false }
    Box(Modifier.fillMaxSize().background(Surface)) {
        key(history) {
            Column(Modifier.fillMaxSize()) {
                if (history) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回书架") { state.notebookHistory = false }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box {
                            TextButton(onClick = { switchNotebook = true }, modifier = Modifier.widthIn(max = 212.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp)) {
                                Text(currentBook.name, style = MaterialTheme.typography.titleLarge, fontSize = 18.sp, color = Ink,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Spacer(Modifier.width(7.dp))
                                Icon(if (switchNotebook) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    "切换笔记本", Modifier.size(19.dp), tint = Teal)
                            }
                            PaperMenu(switchNotebook, { switchNotebook = false }, Modifier.width(212.dp)) {
                                books.forEach { book ->
                                    val selected = book.id == currentBook.id
                                    DropdownMenuItem(
                                        text = { Text(book.name, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { Icon(Icons.Outlined.AutoStories, null, tint = Teal) },
                                        trailingIcon = { if (selected) Icon(Icons.Outlined.Check, "当前笔记本", tint = Teal) },
                                        modifier = if (selected) Modifier.background(Color(0xFFFFEBCF)) else Modifier,
                                        onClick = {
                                            state.selectNotebook(book.id)
                                            switchNotebook = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (currentBook.id == Notebook.Default.id) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            ToolButton(Icons.Outlined.MoreHoriz, "笔记本选项") { menu = true }
                            PaperMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("设置") }, onClick = { menu = false; settings() })
                            }
                        }
                    }
                    else NotebookMenu(currentBook, { notebookToEdit = currentBook; showNotebookDialog = true }, { notebookToDelete = currentBook })
                }
                if (history) Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 1.dp, top = 2.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            periods.forEach { (label, from) ->
                                val active = if (from == null) start == null && end == null
                                    else start == from.atStartOfDay() && end == null
                                Box(Modifier.height(36.dp).clip(CircleShape).background(if (active) Color(0xFFFFEBCF) else Color(0xFFF5EBE1))
                                    .then(if (active) Modifier.border(1.dp, Color(0xFFE9B779), CircleShape) else Modifier)
                                    .clickable { state.homeFilterStart = from?.atStartOfDay()?.toString(); state.homeFilterEnd = null }
                                    .padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(label, color = if (active) Teal else Ink, fontSize = 13.sp, maxLines = 1)
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { calendar = "filter" }) {
                                Box(Modifier.size(34.dp).background(PaperWhite, RoundedCornerShape(11.dp))
                                    .border(1.dp, PaperEdge, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.CalendarMonth, "日期筛选", Modifier.size(19.dp), tint = Ink)
                                }
                            }
                            PaperMenu(calendar == "filter", { calendar = null }) {
                                JournalCalendarPanel(end?.toLocalDate() ?: today, notebookEntries.map { LocalDate.parse(it.date) }.toSet(),
                                    compact = true) { date ->
                                    calendar = null
                                    state.homeFilterStart = date.atStartOfDay().toString()
                                    state.homeFilterEnd = date.atTime(23, 59, 59).toString()
                                }
                            }
                        }
                    }
                    if (end != null) Row(Modifier.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(end.toLocalDate().toString(), color = Teal, modifier = Modifier.weight(1f))
                        TextButton(onClick = { state.homeFilterStart = null; state.homeFilterEnd = null }) { Text("清除筛选") }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = PaperEdge.copy(alpha = .65f))
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag(if (history) "notebookHistoryList" else "journalHomeList"),
                    state = listState,
                    verticalArrangement = if (history) Arrangement.Top else FooterAtBottom,
                    contentPadding = if (history) PaddingValues(bottom = 134.dp) else PaddingValues()) {
                    if (!history) item {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.92f)) {
                            Image(painterResource(R.drawable.reference_header), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 23.dp, end = 9.dp, top = 9.dp),
                                verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontSize = 28.sp)
                                        Icon(Icons.Outlined.Pets, null, Modifier.padding(start = 6.dp).size(22.dp), tint = Coral)
                                    }
                                    Text("记录生活 · 留住美好", color = Ink, style = MaterialTheme.typography.titleLarge, fontSize = 13.sp)
                                }
                                IconButton(onClick = settings) { Icon(Icons.Outlined.Settings, "设置", tint = Ink) }
                            }
                        }
                        NotebookShelf(books, media, state.notebookId, state::selectNotebook,
                            { notebookToEdit = null; showNotebookDialog = true },
                            { notebookToEdit = it; showNotebookDialog = true }, { notebookToDelete = it })
                    }
                    if (!history || shown.isEmpty() || state.homeError != null) item {
                        val topShape = RoundedCornerShape(topStart = 21.dp, topEnd = 21.dp)
                        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)
                            .clip(topShape).background(PaperWhite)) {
                            if (!history) Row(Modifier.fillMaxWidth().clickable(onClickLabel = "查看全部手记") {
                                state.notebookHistory = true
                            }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.AutoStories, null, tint = Teal, modifier = Modifier.size(23.dp))
                                Text(currentBook.name, Modifier.weight(1f).padding(start = 9.dp),
                                    style = MaterialTheme.typography.titleLarge, fontSize = 17.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Outlined.ChevronRight, "查看全部", Modifier.size(18.dp), tint = Ink)
                            }
                            if (!history) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = PaperEdge.copy(alpha = .65f))
                            state.homeError?.let { Text(it, Modifier.padding(horizontal = 14.dp), color = Coral) }
                            if (shown.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (!history || start == null) "把今天的小事，留在这里吧" else "这段时间还没有手账", color = Ink)
                                if (!history || start == null) FilledTonalButton(onClick = { calendar = "create" }, shape = CircleShape) { Text("写第一篇") }
                            }
                        }
                    }
                    items(shown, key = { it.id }) { entry ->
                        val preview: () -> Unit = { imageSaveError = false; previewEntry = entry }
                        if (history) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                                Canvas(Modifier.matchParentSize()) {
                                    val x = 10.dp.toPx()
                                    drawLine(PaperEdge, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                                    drawCircle(PaperWhite, 7.dp.toPx(), Offset(x, 19.dp.toPx()))
                                    drawCircle(Teal, 4.dp.toPx(), Offset(x, 19.dp.toPx()))
                                }
                                Column(Modifier.padding(start = 22.dp, bottom = 5.dp)) {
                                    Text(LocalDate.parse(entry.date).format(listDateFormat), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 5.dp),
                                        fontSize = 12.sp, color = Ink)
                                    RecordRow(entry, media, true, { state.open(entry, !entry.isDraft) }, preview) { entryToDelete = entry }
                                }
                            }
                        } else RecordRow(entry, media, false, { state.open(entry, !entry.isDraft) }, preview) { entryToDelete = entry }
                    }
                    if (!history) item {
                        Image(painterResource(R.drawable.reference_footer), null,
                            Modifier.fillMaxWidth().aspectRatio(309f / 131f), contentScale = ContentScale.Fit)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(17.dp),
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (history && pastFirstRecord) FloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier.size(44.dp),
                shape = CircleShape, containerColor = PaperWhite, contentColor = Teal,
            ) {
                Icon(Icons.Outlined.KeyboardArrowUp, "返回顶部")
            }
            FloatingActionButton(onClick = { calendar = "create" }, modifier = Modifier.border(2.dp, Color.White, CircleShape),
                shape = CircleShape, containerColor = Teal, contentColor = Color.White) {
                Icon(Icons.Outlined.Edit, "写一篇")
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (calendar == "create") {
        JournalCalendar(initial = today,
            dates = notebookEntries.map { LocalDate.parse(it.date) }.toSet(),
            action = "开始记录", dismiss = { calendar = null }) { date ->
            calendar = null
            state.create(date.toString())
        }
    }
    if (showNotebookDialog) NotebookDialog(notebookToEdit, media, { showNotebookDialog = false }) { book, photo ->
        state.saveNotebook(book, creating = notebookToEdit == null) {
            photo?.let { media.importImage(it, false) } ?: book.coverImageId
        }
        showNotebookDialog = false
    }
    notebookToDelete?.let { book ->
        val count = entries.count { it.notebookId == book.id }
        DeleteConfirmation("删除笔记本？", "「${book.name}」和其中的 $count 篇手账将被删除，无法撤销。",
            { notebookToDelete = null }) { state.deleteNotebook(book.id); notebookToDelete = null }
    }
    entryToDelete?.let { entry ->
        DeleteConfirmation("删除手账？", "确定删除 ${entry.date} 的这篇手账吗？",
            { entryToDelete = null }) { state.deleteJournal(entry); entryToDelete = null }
    }
    previewEntry?.let { entry ->
        JournalImagePreview(entry, media, savingImages, pickingImageFolder, imageSaveError,
            close = { previewEntry = null }, save = { export(entry) })
    }
}

@Composable
private fun JournalImagePreview(
    entry: Journal, media: MediaStore, saving: Boolean, pickingFolder: Boolean, saveError: Boolean,
    close: () -> Unit, save: () -> Unit,
) {
    var index by remember(entry.id) { mutableIntStateOf(0) }
    val page = entry.pages.getOrNull(index)
    val busy = saving || pickingFolder
    val (image, failed) = key(page) {
        var failed by remember { mutableStateOf(false) }
        val image by produceState<ImageBitmap?>(null, page, media) {
            if (page != null) {
                try {
                    value = withContext(Dispatchers.Default) { renderPaperBitmap(page, media).asImageBitmap() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                }
            }
        }
        image to failed
    }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        containerColor = PaperWhite,
        title = { Text("图片预览") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().heightIn(max = 320.dp).aspectRatio(PAPER_WIDTH / PAPER_HEIGHT)
                    .clip(RoundedCornerShape(8.dp)).background(Desk), contentAlignment = Alignment.Center) {
                    when {
                        image != null -> Image(image, "第 ${index + 1} 页图片预览", Modifier.fillMaxSize())
                        failed || page == null -> Text("无法生成图片预览")
                        else -> CircularProgressIndicator(color = Teal)
                    }
                }
                if (entry.pages.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolButton(Icons.Outlined.ChevronLeft, "上一张", index > 0 && !busy) { index-- }
                        Text("${index + 1} / ${entry.pages.size}")
                        ToolButton(Icons.Outlined.ChevronRight, "下一张", index < entry.pages.lastIndex && !busy) { index++ }
                    }
                    Text("每页保存为一张图片")
                }
                if (saveError) Text("保存图片失败，请重试", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = save, enabled = image != null && !busy, shape = CircleShape) {
                Text(if (saving) "正在保存…" else "保存图片")
            }
        },
        dismissButton = { TextButton(onClick = close, enabled = !busy) { Text("关闭") } },
    )
}

@Composable
internal fun PaperMenu(expanded: Boolean, dismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    DropdownMenu(expanded = expanded, onDismissRequest = dismiss, modifier = modifier, shape = shape, containerColor = PaperWhite,
        border = BorderStroke(1.dp, PaperEdge), content = content)
}

@Composable
private fun DeleteConfirmation(title: String, message: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { Button(onClick = confirm, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("确认删除") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
internal fun rememberJournalThumbnail(photo: String?, media: MediaStore): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, media, photo) {
        value = withContext(Dispatchers.IO) {
            val file = photo?.let(media::fileFor) ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    return image
}

@Composable
private fun RecordRow(entry: Journal, media: MediaStore, timeline: Boolean, open: () -> Unit, preview: () -> Unit, delete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val elements = entry.pages.flatMap { it.elements }
    val text = elements.firstOrNull { it.kind == ElementKind.TEXT && it.text.isNotBlank() }?.text.orEmpty()
    val photos = elements.filter { it.kind == ElementKind.IMAGE }.map { it.assetId }
    val image = rememberJournalThumbnail(photos.firstOrNull(), media)
    Row(Modifier.fillMaxWidth().padding(horizontal = if (timeline) 0.dp else 12.dp)
        .then(if (timeline) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier)
        .background(PaperWhite).clickable(onClick = open).testTag("journal-${entry.id}")
        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(86.dp, 80.dp).clip(RoundedCornerShape(10.dp)).background(Desk)) {
            val bitmap = image
            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else entry.pages.firstOrNull()?.let { PaperSurface(it, media, Modifier.fillMaxSize()) }
            if (entry.pages.size > 1) Text("▤ ${entry.pages.size}", Modifier.align(Alignment.BottomEnd).padding(4.dp)
                .background(Ink.copy(alpha = .75f), CircleShape).padding(horizontal = 5.dp), fontSize = 10.sp, color = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            if (!timeline) Text(LocalDate.parse(entry.date).format(listDateFormat), fontSize = 12.sp, color = Color(0xFF806B5E))
            Text(text.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: if (entry.isDraft) "手账草稿" else "我的手账",
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = Ink, fontSize = 15.sp)
            val rest = text.substringAfter('\n', "").replace('\n', ' ').trim()
            if (rest.isNotEmpty()) Text(rest, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFF806B5E), fontSize = 12.sp)
            if (timeline && photos.size > 1) Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                photos.drop(1).take(2).forEach { id ->
                    rememberJournalThumbnail(id, media)?.let {
                        Image(it, null, Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, "手账操作", tint = Teal) }
            PaperMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("生成图片", color = Ink) },
                    leadingIcon = { Icon(Icons.Outlined.Image, null, tint = Teal) },
                    onClick = { menu = false; preview() })
                DropdownMenuItem(text = { Text("删除手账", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; delete() })
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = PaperEdge.copy(alpha = .65f))
}
