@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.heyiki.memoirs.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.heyiki.memoirs.app.backup.BackupArchive
import com.heyiki.memoirs.app.backup.DocumentVolumeDirectory
import com.heyiki.memoirs.app.R
import com.heyiki.memoirs.app.editor.*
import com.heyiki.memoirs.app.journal.PaperPoint
import com.heyiki.memoirs.app.media.MediaStore
import com.heyiki.memoirs.app.media.illustratedStickers
import com.heyiki.memoirs.app.media.journalFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun JournalApp(state: JournalAppState, media: MediaStore) {
    val entries by state.repository.observeEntries().collectAsState(initial = emptyList())
    var settings by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) state.save()
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = settings || state.document != null) {
        if (settings) settings = false else state.home()
    }
    Surface(Modifier.fillMaxSize(), color = Surface) {
        when {
            settings -> SettingsScreen(state, media) { settings = false }
            state.document != null -> if (state.reading) ReaderScreen(state, media) else EditorScreen(state, media)
            else -> JournalListScreen(entries, state, media) { settings = true }
        }
    }
}

@Composable
fun ToolButton(icon: ImageVector, label: String, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(44.dp).clip(CircleShape).background(if (selected) Teal.copy(alpha = .12f) else Color.Transparent),
        ) {
            Icon(icon, label, tint = if (!enabled) Ink.copy(alpha = .25f) else if (selected) Teal else Ink)
        }
    }
}

@Composable
private fun EditorScreen(state: JournalAppState, media: MediaStore) {
    val journal = state.document ?: return
    val page = state.page ?: return
    var tool by remember { mutableStateOf(PaperTool.SELECT) }
    var penColor by remember { mutableLongStateOf(0xFF304B46) }
    var penWidth by remember { mutableFloatStateOf(5f) }
    var textId by remember { mutableStateOf<String?>(null) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var confirmDeletePage by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun finishText() {
        textId = null
        tool = PaperTool.SELECT
        focus.clearFocus()
        keyboard?.hide()
        state.save()
    }
    BackHandler(enabled = textId != null) { finishText() }
    LaunchedEffect(textId, page.elements) {
        if (textId != null) { delay(300); state.save() }
    }
    var paperSheet by remember { mutableStateOf(false) }
    var fontSheet by remember { mutableStateOf(false) }
    var defaultFont by remember { mutableStateOf("builtin:kuaile@1") }
    var fontRevision by remember { mutableIntStateOf(0) }
    var toolTab by remember { mutableStateOf("贴纸") }
    var importChoice by remember { mutableStateOf<Boolean?>(null) }
    var pendingSticker by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var stickerRevision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun chooseFont(id: String) {
        defaultFont = id
        page.elements.firstOrNull { it.id == state.selectedId && it.kind.name == "TEXT" }?.let {
            state.checkpoint()
            val height = paperTextLayout(it.text, it.pose.width, it.fontSize, media.typefaceFor(id)).height.toFloat().coerceAtLeast(30f)
            state.editText(it.id, it.text, height, fontAssetId = id)
        }
        fontSheet = false
        toolsExpanded = false
    }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val id = media.importFont(uri)
                fontRevision++
                chooseFont(id)
            } catch (error: Exception) { mediaError = error.localizedMessage ?: "字体导入失败" }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            try {
                val id = media.importImage(uri, pendingSticker)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(media.fileFor(id)?.path, options)
                state.addImage(id, pendingSticker, options.outWidth.toFloat() / options.outHeight.coerceAtLeast(1))
                stickerRevision++
                toolsExpanded = false
                tool = PaperTool.SELECT
            } catch (error: Exception) { mediaError = error.localizedMessage ?: "图片导入失败，请重新选择" }
        }
    }
    val selected = page.elements.firstOrNull { it.id == state.selectedId }
    Box(Modifier.fillMaxSize().background(Desk)) {
        Image(painterResource(R.drawable.reference_paper), null, Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds)
        PaperSurface(page, media, Modifier.fillMaxSize(), true, tool, state.selectedId, penColor, penWidth,
            onSelect = { state.selectedId = it }, onBegin = { state.checkpoint() },
            onChange = { state.updatePage(it, persist = false) }, onEnd = { state.save() },
            onText = { id, point ->
                textId = if (id == null) state.addText(point, defaultFont) else { state.checkpoint(); id }
                tool = PaperTool.SELECT
                toolsExpanded = false
            },
            editingTextId = textId,
            onTextChange = { id, value, height -> state.editText(id, value, height, persist = false) },
            onFinishText = { finishText() })
        if (toolsExpanded) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { toolsExpanded = false }
        })
        Surface(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = PaperWhite.copy(alpha = .96f), shadowElevation = 5.dp) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回") { finishText(); state.home() }
                Column(Modifier.weight(1f)) {
                    Text(journal.date, fontSize = 11.sp, color = Ink)
                    Text(if (state.saved) "已保存" else "保存中", fontSize = 10.sp, color = Teal)
                }
                if (textId != null) {
                    ToolButton(Icons.Outlined.Check, "结束输入") { finishText() }
                } else {
                    if (selected != null && tool == PaperTool.SELECT) {
                        ToolButton(Icons.Outlined.DeleteOutline, "删除选中内容") { state.removeSelected() }
                    }
                    ToolButton(Icons.AutoMirrored.Outlined.Undo, "撤销", state.undoCount > 0) { state.undo() }
                    Button(onClick = { state.finish() }, modifier = Modifier.padding(end = 5.dp), shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp)) { Text("保存") }
                }
            }
        }
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 84.dp, start = 20.dp, end = 20.dp)) {
            state.saveError?.let {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFE8E3)) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it, Modifier.weight(1f), color = Coral, fontSize = 12.sp)
                        TextButton(onClick = { state.save() }) { Text("重试") }
                    }
                }
            }
            if (selected?.kind?.name == "TEXT" && selected.pose.outsidePaper()) {
                Text("文字超出纸页，可移动或缩小文字块；原文已保留。", color = Coral, fontSize = 11.sp)
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).imePadding().navigationBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.End) {
            AnimatedVisibility(toolsExpanded && textId == null,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)) {
                Surface(Modifier.widthIn(max = 370.dp).fillMaxWidth().padding(bottom = 10.dp),
                    shape = RoundedCornerShape(23.dp), color = PaperWhite, shadowElevation = 8.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, PaperEdge)) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("贴纸", "图片", "文字", "更多").forEach { label ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                                    .background(if (toolTab == label) Surface else PaperWhite)
                                    .clickable { toolTab = label }.padding(top = 8.dp, bottom = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(label, color = if (toolTab == label) Ink else Teal, fontSize = 15.sp)
                                    Spacer(Modifier.height(5.dp))
                                    Box(Modifier.width(25.dp).height(2.dp)
                                        .background(if (toolTab == label) Teal else Color.Transparent, CircleShape))
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 5.dp), color = PaperEdge)
                        when (toolTab) {
                            "贴纸" -> EditorStickerGrid(media, stickerRevision, onBuiltIn = { id, ratio ->
                                state.addImage(id, true, ratio)
                                tool = PaperTool.SELECT
                                toolsExpanded = false
                            }, onPersonal = { id ->
                                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(media.fileFor(id)?.path, bounds)
                                state.addImage(id, true, bounds.outWidth.toFloat() / bounds.outHeight.coerceAtLeast(1))
                                tool = PaperTool.SELECT
                                toolsExpanded = false
                            }, onRemove = { id -> scope.launch { media.removeSticker(id); stickerRevision++ } },
                                onImport = { importChoice = true })
                            "图片" -> TextButton(onClick = { importChoice = false }) {
                                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp)); Text("插入照片")
                            }
                            "文字" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                EditorTool(Icons.Outlined.TextFields, "添加文字", tool == PaperTool.TEXT) {
                                    tool = PaperTool.TEXT; toolsExpanded = false
                                }
                                if (selected?.kind?.name == "TEXT") EditorTool(Icons.Outlined.Edit, "编辑文字") {
                                    textId = selected.id; toolsExpanded = false; state.checkpoint()
                                }
                                EditorTool(Icons.Outlined.TextFormat, "字体") { fontSheet = true }
                            }
                            else -> {
                                if (tool == PaperTool.PEN || tool == PaperTool.ERASER) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        listOf(0xFF304B46, 0xFFCB665C, 0xFF386FA4, 0xFF9272A3, 0xFFE2B84B).forEach { color ->
                                            Box(Modifier.padding(4.dp).size(24.dp).clip(CircleShape).background(Color(color))
                                                .border(if (penColor == color) 3.dp else 0.dp, Color.White, CircleShape)
                                                .clickable { penColor = color })
                                        }
                                        Slider(penWidth, { penWidth = it }, valueRange = 2f..20f, modifier = Modifier.weight(1f))
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    EditorTool(Icons.Outlined.NearMe, "选择", tool == PaperTool.SELECT) { tool = PaperTool.SELECT; toolsExpanded = false }
                                    EditorTool(Icons.Outlined.Edit, "画笔", tool == PaperTool.PEN) { tool = PaperTool.PEN; state.selectedId = null; toolsExpanded = false }
                                    EditorTool(ImageVector.vectorResource(R.drawable.ic_eraser), "橡皮", tool == PaperTool.ERASER) { tool = PaperTool.ERASER; state.selectedId = null; toolsExpanded = false }
                                    EditorTool(Icons.Outlined.Layers, "纸样") { paperSheet = true }
                                }
                                if (selected != null && tool == PaperTool.SELECT) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        EditorTool(Icons.Outlined.FlipToFront, "移到最前") { state.moveLayer(true) }
                                        EditorTool(Icons.Outlined.FlipToBack, "移到最后") { state.moveLayer(false) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (textId != null) {
                    Surface(shape = CircleShape, color = Teal, shadowElevation = 6.dp) {
                        IconButton(onClick = { finishText() }) { Icon(Icons.Outlined.Check, "收起键盘", tint = Color.White) }
                    }
                } else {
                    val angle by animateFloatAsState(if (toolsExpanded) 45f else 0f, label = "工具台开合")
                    Surface(shape = CircleShape, color = Teal, shadowElevation = 6.dp) {
                        IconButton(onClick = { toolsExpanded = !toolsExpanded }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Outlined.Add, if (toolsExpanded) "收起工具台" else "展开工具台",
                                Modifier.graphicsLayer { rotationZ = angle }, tint = Color.White)
                        }
                    }
                }
            }
        }
        if (textId == null) Surface(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(12.dp),
            shape = RoundedCornerShape(24.dp), color = PaperWhite.copy(alpha = .96f), shadowElevation = 4.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val index = journal.pages.indexOfFirst { it.id == page.id }
                ToolButton(Icons.Outlined.ChevronLeft, "上一页", index > 0) { state.pageIndex(index - 1) }
                Text("${index + 1} / ${journal.pages.size}", modifier = Modifier.padding(horizontal = 4.dp), fontSize = 11.sp)
                ToolButton(Icons.Outlined.ChevronRight, "下一页", index < journal.pages.lastIndex) { state.pageIndex(index + 1) }
                ToolButton(Icons.Outlined.NoteAdd, "添加纸页") { state.addPage() }
                ToolButton(Icons.Outlined.DeleteOutline, "删除当前纸页", journal.pages.size > 1) { confirmDeletePage = true }
            }
        }
    }
    if (confirmDeletePage) AlertDialog(onDismissRequest = { confirmDeletePage = false },
        title = { Text("删除当前纸页？") }, text = { Text("这页上的文字、图片、贴纸和笔迹会一并删除。") },
        confirmButton = { TextButton(onClick = { confirmDeletePage = false; state.deletePage() }) { Text("删除纸页") } },
        dismissButton = { TextButton(onClick = { confirmDeletePage = false }) { Text("取消") } })
    if (paperSheet) ModalBottomSheet(onDismissRequest = { paperSheet = false }) {
        PaperSamples(page.paperAssetId, media) { state.changePaper(it); paperSheet = false; toolsExpanded = false }
    }
    if (fontSheet) ModalBottomSheet(onDismissRequest = { fontSheet = false }) {
        val personalFonts = remember(fontRevision) { media.listPersonalFonts() }
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text("字里也有小心情", style = MaterialTheme.typography.titleLarge)
            Text("应用于选中的文字；未选中文字时用于下一段", Modifier.padding(vertical = 10.dp), color = Teal, fontSize = 12.sp)
            val options = journalFonts.map { (id, font) -> id to font.name } + ("system" to "清晰默认体") +
                personalFonts.mapIndexed { index, id -> id to "我的字体 ${index + 1}" }
            options.forEach { (id, name) ->
                ListItem(headlineContent = { Text(name) },
                    supportingContent = { Text("今天也是可爱的一天 Aa 123", fontFamily = FontFamily(media.typefaceFor(id)), fontSize = 18.sp) },
                    trailingContent = { if (id == (selected?.fontAssetId ?: defaultFont)) Icon(Icons.Outlined.Check, null, tint = Teal) },
                    modifier = Modifier.clickable { chooseFont(id) })
            }
            TextButton(onClick = { fontPicker.launch(arrayOf("*/*")) }) { Text("导入字体（TTF / OTF）") }
            Text("仅读取你选择的文件，保存在本机。内置字体采用 SIL OFL 1.1 开源许可。",
                fontSize = 11.sp, color = Teal)
        }
    }
    importChoice?.let { asSticker ->
        AlertDialog(onDismissRequest = { importChoice = null }, title = { Text(if (asSticker) "导入贴纸" else "插入图片") },
            text = { Text("仅访问你选中的图片，并保留一份本地副本。删除相册原图不会影响手账。") },
            confirmButton = { TextButton(onClick = {
                pendingSticker = asSticker
                importChoice = null
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("选择图片") } },
            dismissButton = { TextButton(onClick = { importChoice = null }) { Text("取消") } })
    }
    mediaError?.let { error ->
        AlertDialog(onDismissRequest = { mediaError = null }, title = { Text("素材未导入") }, text = { Text(error) },
            confirmButton = { TextButton(onClick = { mediaError = null }) { Text("知道了") } })
    }
}

@Composable
private fun EditorTool(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.widthIn(min = 54.dp).clip(RoundedCornerShape(12.dp))
        .background(if (selected) Desk else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(22.dp), tint = Teal)
        Text(label, fontSize = 12.sp, color = Ink, maxLines = 1)
    }
}

@Composable
private fun EditorStickerGrid(media: MediaStore, revision: Int, onBuiltIn: (String, Float) -> Unit,
    onPersonal: (String) -> Unit, onRemove: (String) -> Unit, onImport: () -> Unit) {
    val personal = remember(revision) { media.listPersonalStickers() }
    Column(Modifier.heightIn(max = 206.dp).verticalScroll(rememberScrollState()).testTag("illustratedStickers"),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        illustratedStickers.entries.chunked(4).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { (id, sticker) ->
                    val thumbnail = painterResource(sticker.art)
                    Image(thumbnail, sticker.name, Modifier.weight(1f).height(56.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Desk).clickable {
                            val size = thumbnail.intrinsicSize
                            onBuiltIn(id, size.width / size.height)
                        }.padding(5.dp), contentScale = ContentScale.Fit)
                }
                repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (personal.isNotEmpty()) Text("我的贴纸", style = MaterialTheme.typography.titleSmall)
        personal.forEachIndexed { index, id ->
            ListItem(headlineContent = { Text("贴纸 ${index + 1}") }, leadingContent = { StickerThumbnail(id, media) },
                modifier = Modifier.clickable { onPersonal(id) },
                trailingContent = { ToolButton(Icons.Outlined.DeleteOutline, "移出贴纸盒") { onRemove(id) } })
        }
    }
    TextButton(onClick = onImport) {
        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("导入自己的贴纸")
    }
}

@Composable
private fun StickerThumbnail(id: String, media: MediaStore) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val file = media.fileFor(id) ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply {
                var sample = 1
                while (bounds.outWidth / sample > 160 || bounds.outHeight / sample > 160) sample *= 2
                inSampleSize = sample
            }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }
    }
    bitmap?.let { Image(it, "个人贴纸", Modifier.size(48.dp), contentScale = ContentScale.Fit) }
}

@Composable
private fun ReaderScreen(state: JournalAppState, media: MediaStore) {
    val journal = state.document ?: return
    Scaffold(
        containerColor = Desk,
        topBar = { TopAppBar(title = { Text(journal.date, fontSize = 14.sp) },
            navigationIcon = { ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回") { state.home() } },
            actions = { ToolButton(Icons.Outlined.Edit, "继续编辑") { state.reading = false } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface)) },
    ) { padding ->
        val pager = rememberPagerState(journal.pages.indexOfFirst { it.id == journal.lastPageId }.coerceAtLeast(0)) { journal.pages.size }
        val scope = rememberCoroutineScope()
        LaunchedEffect(pager.settledPage) { state.pageIndex(pager.settledPage) }
        Column(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(pager, Modifier.weight(1f).testTag("readerPages"), key = { journal.pages[it].id }) { index ->
                PaperSurface(journal.pages[index], media, Modifier.fillMaxSize())
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Outlined.ChevronLeft, "上一页", pager.currentPage > 0) {
                    scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                }
                Text("${pager.currentPage + 1} / ${journal.pages.size}", Modifier.padding(horizontal = 20.dp), fontSize = 12.sp)
                ToolButton(Icons.Outlined.ChevronRight, "下一页", pager.currentPage < journal.pages.lastIndex) {
                    scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(state: JournalAppState, media: MediaStore, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appName = stringResource(R.string.app_name)
    val englishName = stringResource(R.string.app_name_en)
    var details by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    var choices by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var restoreDirectory by remember { mutableStateOf<DocumentVolumeDirectory?>(null) }
    val backup = remember { BackupArchive(context, state.repository, media) }
    fun runBackup(initialStatus: String, operation: suspend () -> Unit) {
        busy = true
        status = initialStatus
        task = scope.launch {
            try {
                operation()
            } catch (paused: CancellationException) {
                message = "操作已暂停。再次选择原来的目录和备份，即可继续。"
                throw paused
            } catch (error: Exception) {
                message = "操作未完成。${error.localizedMessage ?: "请检查备份目录后重试。"}"
            } finally {
                busy = false
                task = null
            }
        }
    }
    suspend fun restoreVolumes(directory: DocumentVolumeDirectory, index: String) {
        backup.restoreVolumes(directory, index) { done, total ->
            status = if (done == total) "分卷校验完成，正在导入手账" else "正在检查和恢复分卷 $done / $total"
        }
        message = "恢复完成。已恢复过的同一套分卷不会重复导入。"
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runBackup("正在整理手账和素材") {
            backup.exportVolumes(DocumentVolumeDirectory(context.contentResolver, uri)) { done, total ->
                status = "已核验备份分卷 $done / $total"
            }
            message = "分卷备份已完成。换机时请复制整个备份目录，保留索引和所有分卷。"
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runBackup("正在查找备份") {
            val directory = DocumentVolumeDirectory(context.contentResolver, uri)
            val found = withContext(Dispatchers.IO) { directory.backups() }
            when (found.size) {
                0 -> message = "这个目录没有完整备份的索引。请选中索引和分卷所在的目录。"
                1 -> restoreVolumes(directory, found.single().first)
                else -> {
                    restoreDirectory = directory
                    choices = found
                }
            }
        }
    }
    BackHandler(enabled = busy) {}
    Scaffold(
        containerColor = Surface,
        topBar = { TopAppBar(title = { Text("设置") }, navigationIcon = { ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回", enabled = !busy, onClick = back) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface)) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SettingsHeader(appName, englishName)
            SettingsGroup("备份与恢复") {
                SettingsRow("导出全部手账（分卷）", "备份手账、照片、贴纸与字体",
                    Icons.Outlined.SaveAlt, Color(0xFFF8E3C5), enabled = !busy) { confirm = "export" }
                SettingsRowDivider()
                SettingsRow("从分卷备份恢复", "导入备份，保留现有手账",
                    Icons.Outlined.FolderOpen, Color(0xFFE7EBD6), enabled = !busy) { confirm = "restore" }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(status, Modifier.weight(1f))
                        TextButton(onClick = { task?.cancel() }) { Text("暂停") }
                    }
                }
            }
            SettingsGroup("关于$appName") {
                UpdateSettings(enabled = !busy)
                SettingsRowDivider()
                SettingsRow("隐私与权限", "了解手账如何保存、应用访问了什么",
                    Icons.Outlined.Shield, Color(0xFFE7EBD6), enabled = !busy) { details = "隐私与权限" }
                SettingsRowDivider()
                SettingsRow("字体与许可", "查看内置字体和使用许可",
                    Icons.Outlined.TextFields, Color(0xFFF5DFD9), enabled = !busy) { details = "字体与许可" }
            }
        }
    }
    details?.let { title ->
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text(title) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (title == "隐私与权限") {
                        Text("${appName}无需账号，不主动上传手账。日记、笔迹和图片保存在这台设备上；清理缓存不会删除手账，清除应用数据或卸载会删除本地内容。请定期将备份保存到应用目录之外。")
                        Text("插图时仅访问你通过系统选择器选中的文件，导入后保留本地副本。移除纸面图片后，其他引用它的纸页仍可使用。不会申请全量相册、全盘存储、位置、相机、麦克风、通讯录或通知权限。")
                        Text("备份文件包含私人内容，请妥善保管。若在系统选择器中选择网盘，文件将交给该网盘提供方。应用不启用手账的系统自动云备份。")
                        Text("仅在你点击检查更新时访问 GitHub 的公开发布信息，不上传手记或附件。")
                    } else {
                        Text("内置${journalFonts.values.joinToString("、") { it.name }}，采用 SIL Open Font License 1.1。完整许可随应用提供。")
                        Text("导入字体仅使用系统文件选择器读取你选中的 TTF / OTF，并保存在本机。")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { details = null }) { Text("关闭") } },
        )
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(if (action == "export") "导出备份" else "恢复备份") },
            text = { Text(if (action == "export")
                "请选择一个目录保存备份。分卷未加密，请整套妥善保管；暂停后可以选择同一个目录重试。"
                else "选择索引和全部分卷所在的目录。恢复会加入新记录，保留现有手账。") },
            confirmButton = { TextButton(onClick = {
                confirm = null
                if (action == "export") export.launch(null) else restore.launch(null)
            }) { Text("继续") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("取消") } })
    }
    if (choices.isNotEmpty()) AlertDialog(
        onDismissRequest = { choices = emptyList(); restoreDirectory = null },
        title = { Text("选择要恢复的备份") },
        text = {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                choices.forEach { (index, modified) ->
                    val suffix = index.removeSuffix(".memoirs-backup").takeLast(8)
                    val date = if (modified > 0) java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
                    ).format(java.util.Date(modified)) else "备份"
                    TextButton(onClick = {
                        val directory = restoreDirectory ?: return@TextButton
                        choices = emptyList()
                        restoreDirectory = null
                        runBackup("正在检查备份") { restoreVolumes(directory, index) }
                    }) { Text("$date · $suffix") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choices = emptyList(); restoreDirectory = null }) { Text("取消") } },
    )
    message?.let { AlertDialog(onDismissRequest = { message = null }, text = { Text(it) },
        confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } }) }
}
