package com.heyiki.memoirs.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.heyiki.memoirs.app.BuildConfig
import com.heyiki.memoirs.app.update.UpdateChecker
import com.heyiki.memoirs.app.update.UpdateResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun UpdateSettings(enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<UpdateResult.Available?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    SettingsRow(
        title = if (checking) "正在检查更新…" else "检查更新",
        description = "查看 GitHub 上的最新正式版本",
        icon = Icons.Outlined.SystemUpdate,
        iconBackground = Color(0xFFF8E3C5),
        enabled = enabled && !checking,
        loading = checking,
        onClick = {
            checking = true
            scope.launch {
                try {
                    when (val result = withContext(Dispatchers.IO) {
                        UpdateChecker().check(context.packageName, BuildConfig.VERSION_CODE)
                    }) {
                        UpdateResult.UpToDate -> message = "当前已是最新版本。"
                        UpdateResult.Unavailable -> message = "暂未找到可下载的正式版本，请稍后再试。"
                        is UpdateResult.Available -> available = result
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = "暂时无法检查更新，请确认能访问 GitHub 后重试。"
                } finally {
                    checking = false
                }
            }
        },
    )
    available?.let { update ->
        AlertDialog(
            onDismissRequest = { available = null },
            title = { Text("发现新版本 ${update.version}") },
            text = {
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    Text(update.notes.ifBlank { "更新详情请查看 GitHub 发布页。" })
                    if (BuildConfig.DEBUG) Text("\n当前是调试版，正式包可能无法覆盖安装。请先备份手记。")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    available = null
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl)))
                    } catch (_: ActivityNotFoundException) {
                        message = "找不到可以打开 GitHub 发布页的应用。"
                    }
                }) { Text("前往下载") }
            },
            dismissButton = { TextButton(onClick = { available = null }) { Text("稍后") } },
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("检查更新") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } },
        )
    }
}
