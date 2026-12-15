package com.heyiki.memoirs.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.heyiki.memoirs.app.editor.PaperSurface
import com.heyiki.memoirs.app.journal.PaperPage
import com.heyiki.memoirs.app.media.MediaStore

@Composable
internal fun PaperSamples(selected: String, media: MediaStore, choose: (String) -> Unit) {
    val samples = listOf("grid@1" to "方格纸", "line@1" to "横线纸", "pink@1" to "粉色点点")
    val pager = rememberPagerState(samples.indexOfFirst { it.first == selected }.coerceAtLeast(0)) { samples.size }
    Column(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("挑一张喜欢的纸", style = MaterialTheme.typography.titleLarge)
        Text("左右滑动预览 · 不会改变纸上内容", Modifier.padding(top = 8.dp), color = Teal)
        HorizontalPager(pager, Modifier.fillMaxWidth().height(280.dp).testTag("paperSamples"),
            pageSpacing = 12.dp,
            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                state = pager, pagerSnapDistance = androidx.compose.foundation.pager.PagerSnapDistance.atMost(1))) { index ->
            PaperSurface(PaperPage(paperAssetId = samples[index].first), media, Modifier.fillMaxSize().padding(horizontal = 40.dp))
        }
        Text("${samples[pager.currentPage].second}  ·  ${pager.currentPage + 1} / ${samples.size}")
        Button(onClick = { choose(samples[pager.currentPage].first) }, Modifier.padding(20.dp)) { Text("使用这张纸") }
    }
}
