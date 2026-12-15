package com.heyiki.memoirs.app.ui

import android.app.DatePickerDialog
import android.view.ViewGroup
import android.widget.NumberPicker
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.heyiki.memoirs.app.journal.RECORD_TIME
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
internal fun RecordDateTimePicker(value: LocalDateTime, onChange: (LocalDateTime) -> Unit) {
    val context = LocalContext.current
    var showTime by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = {
            DatePickerDialog(context, { _, year, month, day ->
                onChange(LocalDate.of(year, month + 1, day).atTime(value.toLocalTime()))
            }, value.year, value.monthValue - 1, value.dayOfMonth).show()
        }, modifier = Modifier.fillMaxWidth()) {
            Text("日期  ${value.toLocalDate()}")
        }
        OutlinedButton(onClick = { showTime = true }, modifier = Modifier.fillMaxWidth()) {
            Text("时间  ${value.toLocalTime().format(RECORD_TIME)}")
        }
    }
    if (showTime) SecondTimePicker(value.toLocalTime(), onDismiss = { showTime = false }) {
        onChange(value.toLocalDate().atTime(it))
        showTime = false
    }
}

@Composable
private fun SecondTimePicker(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var second by remember { mutableIntStateOf(initial.second) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择时间") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TimeWheel("时", 23, hour) { hour = it }
                TimeWheel("分", 59, minute) { minute = it }
                TimeWheel("秒", 59, second) { second = it }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(hour, minute, second)) }) { Text("确定时间") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun TimeWheel(label: String, maximum: Int, value: Int, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label)
        AndroidView(
            factory = { context ->
                NumberPicker(context).apply {
                    minValue = 0
                    maxValue = maximum
                    setFormatter { it.toString().padStart(2, '0') }
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    contentDescription = label
                    setOnValueChangedListener { _, _, newValue -> onChange(newValue) }
                }
            },
            update = { it.value = value },
            modifier = Modifier.width(64.dp).height(144.dp),
        )
    }
}
