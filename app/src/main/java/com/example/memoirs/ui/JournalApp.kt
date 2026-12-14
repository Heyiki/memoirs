@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.memoirs.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.memoirs.backup.BackupArchive
import com.example.memoirs.editor.*
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.PaperPoint
import com.example.memoirs.media.MediaStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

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
private fun JournalListScreen(entries: List<Journal>, state: JournalAppState, media: MediaStore, settings: () -> Unit) {
    var add by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var dateError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var hiddenIds by remember { mutableStateOf(emptySet<String>()) }
    Scaffold(
        containerColor = Surface,
        topBar = {
            TopAppBar(
                title = { Text("拾页", fontWeight = FontWeight.SemiBold, fontSize = 26.sp) },
                actions = { ToolButton(Icons.Outlined.Settings, "设置", onClick = settings) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface),
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { add = true }, containerColor = Teal) { Icon(Icons.Outlined.Add, "写一篇") } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (entries.filterNot { it.id in hiddenIds }.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Canvas(Modifier.size(150.dp)) {
                    withTransform({ scale(size.width / 200f, size.height / 200f, Offset.Zero) }) { drawAnimal("builtin:rabbit@1") }
                }
                Spacer(Modifier.height(24.dp))
                Text("今天，也值得留一页", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(onClick = { add = true }) { Icon(Icons.Outlined.Edit, null); Spacer(Modifier.width(8.dp)); Text("写第一篇") }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 100.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                items(entries.filterNot { it.id in hiddenIds }, key = { it.id }) { journal ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(54.dp)) {
                            Text(journal.date.takeLast(2), fontSize = 27.sp, fontWeight = FontWeight.Light)
                            Text(journal.date.take(7), fontSize = 10.sp, color = Teal)
                        }
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color.White)
                            .clickable { state.open(journal, true) }.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(journal.pages.flatMap { it.elements }.firstOrNull { it.text.isNotBlank() }?.text?.lineSequence()?.first()?.take(24)
                                    ?: "我的手账", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                ToolButton(Icons.Outlined.DeleteOutline, "删除手账") {
                                    hiddenIds = hiddenIds + journal.id
                                    scope.launch {
                                        val result = snackbar.showSnackbar("手账已删除", actionLabel = "撤销", duration = SnackbarDuration.Short)
                                        if (result != SnackbarResult.ActionPerformed) state.repository.delete(journal.id)
                                        hiddenIds = hiddenIds - journal.id
                                    }
                                }
                            }
                            Text("${journal.pages.size} 页${if (journal.isDraft) " · 草稿" else ""}", fontSize = 12.sp, color = Teal)
                            Box(Modifier.fillMaxWidth().height(160.dp)) { PaperSurface(journal.pages.first(), media, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
    }
    if (add) AlertDialog(
        onDismissRequest = { add = false },
        title = { Text("新的一页") },
        text = {
            OutlinedTextField(date, { date = it; dateError = false }, label = { Text("日期") },
                singleLine = true, isError = dateError, supportingText = { if (dateError) Text("请输入 YYYY-MM-DD 格式的日期") })
        },
        confirmButton = { TextButton(onClick = {
            try { LocalDate.parse(date); state.create(date); add = false } catch (_: Exception) { dateError = true }
        }) { Text("开始记录") } },
        dismissButton = { TextButton(onClick = { add = false }) { Text("取消") } },
    )
}

@Composable
private fun EditorScreen(state: JournalAppState, media: MediaStore) {
    val journal = state.document ?: return
    val page = state.page ?: return
    var tool by remember { mutableStateOf(PaperTool.SELECT) }
    var penColor by remember { mutableLongStateOf(0xFF304B46) }
    var penWidth by remember { mutableFloatStateOf(5f) }
    var textId by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var paperSheet by remember { mutableStateOf(false) }
    var stickerSheet by remember { mutableStateOf(false) }
    var importChoice by remember { mutableStateOf<Boolean?>(null) }
    var pendingSticker by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var stickerRevision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            try {
                val id = media.importImage(uri, pendingSticker)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(media.fileFor(id)?.path, options)
                state.addImage(id, pendingSticker, options.outWidth.toFloat() / options.outHeight.coerceAtLeast(1))
                stickerRevision++
                tool = PaperTool.SELECT
            } catch (error: Exception) { mediaError = error.localizedMessage ?: "图片导入失败，请重新选择" }
        }
    }
    val selected = page.elements.firstOrNull { it.id == state.selectedId }
    Scaffold(
        containerColor = Color(0xFFE8EEEA),
        topBar = {
            TopAppBar(
                title = { Column { Text(journal.date, fontSize = 16.sp); Text(if (state.saved) "已保存" else "保存中", fontSize = 10.sp, color = Teal) } },
                navigationIcon = { ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回") { state.home() } },
                actions = {
                    ToolButton(Icons.AutoMirrored.Outlined.Undo, "撤销", state.undoCount > 0) { state.undo() }
                    TextButton(onClick = { state.finish() }) { Text("完成") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface),
            )
        },
        bottomBar = {
            Column(Modifier.background(Color.White).navigationBarsPadding()) {
                if (tool == PaperTool.PEN || tool == PaperTool.ERASER) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(0xFF304B46, 0xFFCB665C, 0xFF386FA4, 0xFF9272A3, 0xFFE2B84B).forEach { color ->
                            Box(Modifier.padding(4.dp).size(26.dp).clip(CircleShape).background(Color(color))
                                .border(if (penColor == color) 3.dp else 0.dp, Color.White, CircleShape)
                                .clickable { penColor = color })
                        }
                        Slider(penWidth, { penWidth = it }, valueRange = 2f..20f, modifier = Modifier.weight(1f))
                    }
                }
                if (selected != null && tool == PaperTool.SELECT) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        if (selected.kind.name == "TEXT") ToolButton(Icons.Outlined.Edit, "编辑文字") {
                            textId = selected.id; text = selected.text; state.checkpoint()
                        }
                        ToolButton(Icons.Outlined.FlipToFront, "移到最前") { state.moveLayer(true) }
                        ToolButton(Icons.Outlined.FlipToBack, "移到最后") { state.moveLayer(false) }
                        ToolButton(Icons.Outlined.DeleteOutline, "删除选中内容") { state.removeSelected() }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    ToolButton(Icons.Outlined.NearMe, "选择", selected = tool == PaperTool.SELECT) { tool = PaperTool.SELECT }
                    ToolButton(Icons.Outlined.TextFields, "文字", selected = tool == PaperTool.TEXT) { tool = PaperTool.TEXT }
                    ToolButton(Icons.Outlined.Edit, "画笔", selected = tool == PaperTool.PEN) { tool = PaperTool.PEN; state.selectedId = null }
                    ToolButton(Icons.Outlined.AutoFixNormal, "橡皮", selected = tool == PaperTool.ERASER) { tool = PaperTool.ERASER; state.selectedId = null }
                    ToolButton(Icons.Outlined.SentimentSatisfiedAlt, "贴纸") { stickerSheet = true }
                    ToolButton(Icons.Outlined.AddPhotoAlternate, "插入照片") { importChoice = false }
                    ToolButton(Icons.Outlined.Layers, "纸样") { paperSheet = true }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            state.saveError?.let { error ->
                Row(Modifier.fillMaxWidth().background(Color(0xFFFFE8E3)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(error, Modifier.weight(1f), color = Coral, fontSize = 12.sp)
                    TextButton(onClick = { state.save() }) { Text("重试") }
                }
            }
            if (selected?.kind == com.example.memoirs.journal.ElementKind.TEXT && selected.pose.outsidePaper()) {
                Text(
                    "文字超出纸页，请移动或缩小文字块；原文已保留。",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = Coral,
                    fontSize = 12.sp,
                )
            }
            PaperSurface(page, media, Modifier.weight(1f).fillMaxWidth(), true, tool, state.selectedId, penColor, penWidth,
                onSelect = { state.selectedId = it }, onBegin = { state.checkpoint() },
                onChange = { state.updatePage(it, persist = false) }, onEnd = { state.save() },
                onText = { id, point ->
                    if (id == null) { textId = state.addText(point); text = "" }
                    else { state.checkpoint(); textId = id; text = page.elements.firstOrNull { it.id == id }?.text.orEmpty() }
                })
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                val index = journal.pages.indexOfFirst { it.id == page.id }
                ToolButton(Icons.Outlined.ChevronLeft, "上一页", index > 0) { state.pageIndex(index - 1) }
                Text("${index + 1} / ${journal.pages.size}", modifier = Modifier.padding(horizontal = 20.dp), fontSize = 12.sp)
                ToolButton(Icons.Outlined.ChevronRight, "下一页", index < journal.pages.lastIndex) { state.pageIndex(index + 1) }
                ToolButton(Icons.Outlined.NoteAdd, "添加纸页") { state.addPage() }
            }
        }
    }
    textId?.let { id ->
        val element = page.elements.firstOrNull { it.id == id }
        val height = remember(text, element?.pose?.width) {
            paperTextLayout(text, element?.pose?.width ?: 540f).height.toFloat().coerceAtLeast(30f)
        }
        fun saveText() { state.editText(id, text, height) }
        LaunchedEffect(text, id) {
            delay(300)
            saveText()
        }
        AlertDialog(onDismissRequest = { saveText(); textId = null },
            title = { Text("写下来") },
            text = { Column {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp), placeholder = { Text("今天发生了什么……") })
                if (element?.pose?.copy(height = height)?.outsidePaper() == true) {
                    Text("文字超出纸页，可移动文字块、缩小字号或另加一页。原文会完整保存。", color = Coral, fontSize = 12.sp)
                }
            } },
            confirmButton = { TextButton(onClick = { saveText(); textId = null; tool = PaperTool.SELECT }) { Text("放到纸上") } })
    }
    if (paperSheet) ModalBottomSheet(onDismissRequest = { paperSheet = false }) {
        Text("选择纸样", Modifier.padding(24.dp, 4.dp), style = MaterialTheme.typography.titleLarge)
        listOf("grid@1" to "方格纸", "line@1" to "横线纸", "pink@1" to "粉色点点").forEach { (id, label) ->
            ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(Icons.Outlined.Description, null) },
                trailingContent = { if (id == page.paperAssetId) Icon(Icons.Outlined.Check, null, tint = Teal) },
                modifier = Modifier.clickable { state.changePaper(id); paperSheet = false })
        }
        Spacer(Modifier.height(24.dp))
    }
    if (stickerSheet) ModalBottomSheet(onDismissRequest = { stickerSheet = false }) {
        Text("贴纸盒", Modifier.padding(24.dp, 4.dp), style = MaterialTheme.typography.titleLarge)
        Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("builtin:rabbit@1", "builtin:duck@1", "builtin:bear@1").forEach { id ->
                Canvas(Modifier.size(80.dp).clickable { state.addImage(id, true); stickerSheet = false; tool = PaperTool.SELECT }) {
                    withTransform({ scale(size.width / 200, size.height / 200, Offset.Zero) }) { drawAnimal(id) }
                }
            }
        }
        val personal = remember(stickerRevision) { media.listPersonalStickers() }
        if (personal.isNotEmpty()) {
            Text("我的贴纸", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleSmall)
            LazyColumn(Modifier.heightIn(max = 180.dp)) {
                items(personal) { id ->
                    ListItem(headlineContent = { Text("贴纸 ${personal.indexOf(id) + 1}") },
                        leadingContent = { StickerThumbnail(id, media) },
                        modifier = Modifier.clickable {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(media.fileFor(id)?.path, bounds)
                            state.addImage(id, true, bounds.outWidth.toFloat() / bounds.outHeight.coerceAtLeast(1))
                            stickerSheet = false
                            tool = PaperTool.SELECT
                        },
                        trailingContent = { ToolButton(Icons.Outlined.DeleteOutline, "移出贴纸盒") {
                            scope.launch { media.removeSticker(id); stickerRevision++ }
                        } })
                }
            }
        }
        TextButton(onClick = { stickerSheet = false; importChoice = true }, modifier = Modifier.padding(16.dp)) {
            Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("导入自己的贴纸")
        }
        Spacer(Modifier.height(24.dp))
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
        AlertDialog(onDismissRequest = { mediaError = null }, title = { Text("图片未导入") }, text = { Text(error) },
            confirmButton = { TextButton(onClick = { mediaError = null }) { Text("知道了") } })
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
    val pager = rememberPagerState(initialPage = journal.pages.indexOfFirst { it.id == journal.lastPageId }.coerceAtLeast(0)) { journal.pages.size }
    LaunchedEffect(pager.currentPage) { state.pageIndex(pager.currentPage) }
    Scaffold(
        containerColor = Color(0xFFE8EEEA),
        topBar = { TopAppBar(title = { Text(journal.date, fontSize = 17.sp) },
            navigationIcon = { ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回") { state.home() } },
            actions = { ToolButton(Icons.Outlined.Edit, "继续编辑") { state.reading = false } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface)) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(pager, Modifier.weight(1f)) { index -> PaperSurface(journal.pages[index], media, Modifier.fillMaxSize()) }
            Text("${pager.currentPage + 1} / ${journal.pages.size}", Modifier.align(Alignment.CenterHorizontally).padding(20.dp), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SettingsScreen(state: JournalAppState, media: MediaStore, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val backup = remember { BackupArchive(context, state.repository, media) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val output = context.contentResolver.openOutputStream(uri) ?: error("无法打开保存位置")
                output.use { backup.export(it) }
                message = "备份已保存"
            } catch (error: Exception) { message = error.localizedMessage ?: "备份失败" }
            finally { busy = false }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val input = context.contentResolver.openInputStream(uri) ?: error("无法读取备份")
                input.use { backup.restore(it) }
                message = "恢复完成，手账已加入首页"
            } catch (error: Exception) { message = error.localizedMessage ?: "恢复失败，已有手账未改变" }
            finally { busy = false }
        }
    }
    Scaffold(
        containerColor = Surface,
        topBar = { TopAppBar(title = { Text("设置") }, navigationIcon = { ToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回", onClick = back) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Surface)) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text("备份与恢复", Modifier.padding(24.dp), color = Teal, fontWeight = FontWeight.SemiBold)
            ListItem(headlineContent = { Text("导出全部手账") }, supportingContent = { Text("包含纸页、笔迹、照片与个人贴纸") },
                leadingContent = { Icon(Icons.Outlined.SaveAlt, null) }, modifier = Modifier.clickable(enabled = !busy) { confirm = "export" })
            ListItem(headlineContent = { Text("从备份恢复") }, supportingContent = { Text("加入新记录，保留现有手账") },
                leadingContent = { Icon(Icons.Outlined.FolderOpen, null) }, modifier = Modifier.clickable(enabled = !busy) { confirm = "restore" })
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(24.dp))
            HorizontalDivider(Modifier.padding(24.dp))
            Text("隐私与权限", Modifier.padding(horizontal = 24.dp), color = Teal, fontWeight = FontWeight.SemiBold)
            Text("拾页无需账号，不主动上传手账。日记、笔迹和图片保存在这台设备上；清理缓存不会删除手账，清除应用数据或卸载会删除本地内容。请定期将备份保存到应用目录之外。", Modifier.padding(24.dp), lineHeight = 23.sp)
            Text("插图时仅访问你通过系统选择器选中的文件，导入后保留本地副本。移除纸面图片后，其他引用它的纸页仍可使用。不会申请全量相册、全盘存储、位置、相机、麦克风、通讯录或通知权限。", Modifier.padding(horizontal = 24.dp), lineHeight = 23.sp)
            Text("备份文件包含私人内容，请妥善保管。若在系统选择器中选择网盘，文件将交给该网盘提供方。应用不启用手账的系统自动云备份。", Modifier.padding(24.dp), lineHeight = 23.sp)
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(if (action == "export") "导出备份" else "恢复备份") },
            text = { Text(if (action == "export") "备份包含全部私人内容。请选择妥善保管的位置；选择网盘时，文件将交给该提供方处理。"
                else "恢复会加入新记录，不覆盖现有手账。重复导入同一备份会产生副本。") },
            confirmButton = { TextButton(onClick = {
                confirm = null
                if (action == "export") export.launch("拾页-${LocalDate.now()}.zip")
                else restore.launch(arrayOf("application/zip", "application/octet-stream"))
            }) { Text("继续") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("取消") } })
    }
    message?.let { AlertDialog(onDismissRequest = { message = null }, text = { Text(it) },
        confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } }) }
}
