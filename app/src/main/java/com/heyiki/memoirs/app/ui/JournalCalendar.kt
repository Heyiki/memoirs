package com.heyiki.memoirs.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun JournalCalendar(initial: LocalDate, dates: Set<LocalDate> = emptySet(),
    action: String = "确定", dismiss: () -> Unit, choose: (LocalDate) -> Unit) {
    Dialog(onDismissRequest = dismiss) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            color = PaperWhite, shadowElevation = 12.dp) {
            JournalCalendarPanel(initial, dates, action, choose = choose)
        }
    }
}

@Composable
internal fun JournalCalendarPanel(initial: LocalDate, dates: Set<LocalDate>, action: String = "确定",
    compact: Boolean = false, choose: (LocalDate) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    var choosingYear by remember { mutableStateOf(false) }
    val width = if (compact) Modifier.width(275.dp) else Modifier.fillMaxWidth()
    Column(width.testTag("calendarDialog").padding(top = if (compact) 0.dp else 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.ChevronLeft, "上个月", !choosingYear) { month = month.minusMonths(1) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                TextButton(onClick = { choosingYear = !choosingYear }, modifier = Modifier.testTag("calendarYearToggle")) {
                    Text(if (choosingYear) "选择年份" else "${month.year}年${month.monthValue}月",
                        fontSize = if (compact) 14.sp else 18.sp, color = Ink)
                    Icon(Icons.Outlined.ArrowDropDown, null)
                }
            }
            ToolButton(Icons.Outlined.ChevronRight, "下个月", !choosingYear) { month = month.plusMonths(1) }
        }
        if (choosingYear) {
            val grid = rememberLazyGridState(((month.year.coerceIn(1, 9999) - 1) / 3 * 3 - 6).coerceAtLeast(0))
            LazyVerticalGrid(GridCells.Fixed(3), modifier = Modifier.height(if (compact) 196.dp else 244.dp).testTag("calendarYears"),
                state = grid, contentPadding = PaddingValues(8.dp)) {
                items(9999) { index ->
                    val year = index + 1
                    TextButton(onClick = {
                        month = month.withYear(year)
                        value = month.atDay(value.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
                        choosingYear = false
                    }) { Text("${year}年", color = if (year == month.year) Teal else Ink) }
                }
            }
        } else {
            Column(Modifier.padding(horizontal = 12.dp).testTag("monthCalendar")) {
                Row {
                    listOf("日", "一", "二", "三", "四", "五", "六").forEach {
                        Box(Modifier.weight(1f).height(if (compact) 24.dp else 32.dp), contentAlignment = Alignment.Center) {
                            Text(it, color = Color(0xFF99897E), fontSize = 12.sp)
                        }
                    }
                }
                val start = month.atDay(1).minusDays((month.atDay(1).dayOfWeek.value % 7).toLong())
                val rows = ((month.lengthOfMonth() + month.atDay(1).dayOfWeek.value % 7 + 6) / 7)
                repeat(rows) { week ->
                    Row {
                        repeat(7) { day ->
                            val date = start.plusDays((week * 7 + day).toLong())
                        Box(Modifier.weight(1f).height(if (compact) 32.dp else 39.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(if (compact) 30.dp else 34.dp).background(if (date == value) Teal else Color.Transparent, CircleShape)
                                    .semantics { contentDescription = date.toString(); selected = date == value }
                                    .clickable { value = date; month = YearMonth.from(date) }, contentAlignment = Alignment.Center) {
                                Text(date.dayOfMonth.toString(), fontSize = if (compact) 13.sp else 15.sp,
                                        color = if (date == value) Color.White else if (date.month == month.month) Ink else Color(0xFFC5BBB2))
                                }
                                if (date in dates && date != value) Box(Modifier.align(Alignment.BottomCenter)
                                    .padding(bottom = 1.dp).size(3.dp).background(Coral, CircleShape))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (compact) 4.dp else 12.dp))
            HorizontalDivider(color = PaperEdge)
            if (compact) TextButton(onClick = { choose(value) }, modifier = Modifier.fillMaxWidth()) { Text(action, color = Teal) }
            else Button(onClick = { choose(value) }, modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(vertical = 8.dp), shape = CircleShape, contentPadding = PaddingValues(horizontal = 30.dp)) { Text(action) }
        }
    }
}
