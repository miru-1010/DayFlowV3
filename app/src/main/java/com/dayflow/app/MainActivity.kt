package com.dayflow.app

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.*

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        setContent {
            MaterialTheme(darkColorScheme(
                primary = Color(0xFFA78BFA), background = Color(0xFF101014), surface = Color(0xFF101014),
                surfaceContainerHighest = Color(0xFF1C1C23), onSurface = Color(0xFFF5F5F7),
                onSurfaceVariant = Color(0xFFA1A1AA))) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }

    @Composable fun App() {
        val dao = remember { Db.dao(this) }
        val items by dao.all().collectAsState(emptyList())
        val scope = rememberCoroutineScope()
        var editing by remember { mutableStateOf<Item?>(null) }
        fun save(i: Item) = scope.launch {
            val id = dao.save(i); Alarms.schedule(applicationContext, i.copy(id = id)); editing = null
        }
        val e = editing
        if (e != null) {
            BackHandler { editing = null }
            Editor(e, { save(it) }) {
                scope.launch { Alarms.cancel(applicationContext, e.id); dao.delete(e); editing = null }
            }
            return
        }
        Column(Modifier.safeDrawingPadding().padding(16.dp)) {
            Text("DAYFLOW", style = MaterialTheme.typography.headlineLarge)
            Text("${LocalDate.now()}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ editing = Item() }) { Text("일정 추가") }
                Button({ editing = Item(isTask = true, prep = 0) }) { Text("할 일 추가") }
            }
            if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
                TextButton({ startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }) {
                    Text("알림이 늦을 수 있어. 정확한 알람 허용하기")
                }
            if (items.isEmpty()) Text("첫 일정이나 할 일을 추가해 줘.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { i ->
                    Card(Modifier.fillMaxWidth().clickable { editing = i }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i.done, { save(i.copy(done = it)) })
                            Column {
                                Text(i.title, style = MaterialTheme.typography.titleMedium)
                                Text("${if (i.isTask) "마감" else "일정"} ${i.date} ${i.start}")
                                i.leaveAt()?.let { Text("출발 ${it.toLocalTime()}", color = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable fun Editor(item: Item, onSave: (Item) -> Unit, onDelete: () -> Unit) {
        var i by remember { mutableStateOf(item) }
        fun timeOk(s: String) = s.isBlank() || runCatching { LocalTime.parse(s) }.isSuccess
        val valid = i.title.isNotBlank() && runCatching { LocalDate.parse(i.date) }.isSuccess && timeOk(i.start) && timeOk(i.leave)
        @Composable fun field(label: String, value: String, set: (String) -> Unit) =
            OutlinedTextField(value, set, Modifier.fillMaxWidth(), label = { Text(label) })
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            field("제목", i.title) { i = i.copy(title = it) }
            field("날짜 (2026-12-18)", i.date) { i = i.copy(date = it) }
            if (!i.isTask) {
                field("시작 시각 (15:00)", i.start) { i = i.copy(start = it) }
                field("이동 시간(분)", i.travel.toString()) { i = i.copy(travel = it.toIntOrNull() ?: 0) }
                field("출발 마감 (비우면 자동 계산)", i.leave) { i = i.copy(leave = it) }
                field("준비 시간(분)", i.prep.toString()) { i = i.copy(prep = it.toIntOrNull() ?: 0) }
            }
            field("메모", i.memo) { i = i.copy(memo = it) }
            Button({ onSave(i.copy(done = false)) }, enabled = valid) { Text("저장") }
            if (i.id != 0L) TextButton(onDelete) { Text("삭제") }
        }
    }
}
