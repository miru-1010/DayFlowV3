package com.dayflow.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.roundToInt

private data class DeadlineItem(val kind: String, val title: String, val dueEpochDay: Long)

private enum class QuickAddKind { SCHEDULE, TODO }

@Composable
fun HomeScreen(repo: DayflowRepository, onNavigate: (DayflowTab) -> Unit) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()

    val schedules by remember(repo) { repo.observeAllSchedules() }.collectAsState(initial = emptyList())
    val todos by remember(repo) { repo.observeAllTodos() }.collectAsState(initial = emptyList())
    val subjects by remember(repo) { repo.observeAllSubjects() }.collectAsState(initial = emptyList())
    val homeworks by remember(repo) { repo.observeAllHomeworks() }.collectAsState(initial = emptyList())
    val performanceTasks by remember(repo) { repo.observeAllPerformanceTasks() }.collectAsState(initial = emptyList())
    val exams by remember(repo) { repo.observeAllExams() }.collectAsState(initial = emptyList())
    val timetable by remember(repo) { repo.observeAllTimetableEntries() }.collectAsState(initial = emptyList())
    val mistakes by remember(repo) { repo.observeAllMistakeRecords() }.collectAsState(initial = emptyList())
    val schoolEvents by remember(repo) { repo.observeAllSchoolEvents() }.collectAsState(initial = emptyList())
    val importantDates by remember(repo) { repo.observeAllImportantDates() }.collectAsState(initial = emptyList())
    val submissions by remember(repo) { repo.observeAllSubmissions() }.collectAsState(initial = emptyList())
    val sessions by remember(repo) { repo.observeAllStudySessions() }.collectAsState(initial = emptyList())
    val outings by remember(repo) { repo.observeAllOutingLogs() }.collectAsState(initial = emptyList())
    val packingItems by remember(repo) { repo.observeAllPackingItems() }.collectAsState(initial = emptyList())
    val weatherSnapshots by remember(repo) { repo.observeAllWeatherSnapshots() }.collectAsState(initial = emptyList())

    val today = remember { DayflowUseCases.todayEpochDay() }
    val hour = remember { LocalTime.now().hour }
    val period = when {
        hour < 12 -> BriefingPeriod.MORNING
        hour < 18 -> BriefingPeriod.AFTERNOON
        else -> BriefingPeriod.EVENING
    }
    val greeting = when (period) {
        BriefingPeriod.MORNING -> "좋은 아침이에요"
        BriefingPeriod.AFTERNOON -> "좋은 오후예요"
        BriefingPeriod.EVENING -> "좋은 저녁이에요"
    }

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var quickAdd by remember { mutableStateOf<QuickAddKind?>(null) }

    val expanded = remember(schedules, today) {
        DayflowUseCases.expandRecurringSchedules(schedules, today, today + 7)
    }
    val todaySchedules = remember(expanded) { expanded.filter { it.epochDay == today } }
    val weather = remember(weatherSnapshots) { weatherSnapshots.maxByOrNull { it.id } }
    val alerts = remember(weather) { weather?.let { DayflowUseCases.evaluateWeatherAlerts(it) } ?: emptyList() }
    val studyToday = remember(sessions, today) { sessions.filter { it.epochDay == today }.sumOf { it.minutes } }
    val briefing = remember(period, weather, expanded, todos, homeworks, packingItems, studyToday, exams, today) {
        DayflowUseCases.buildBriefingSummary(
            period, weather, todaySchedules, todos, homeworks, packingItems, studyToday, exams, today
        )
    }
    val stats = remember(schedules, todos, sessions, outings, today) {
        DayflowUseCases.computeStats(expanded.filter { it.epochDay == today }, todos, sessions, outings, today)
    }
    val nextExam = remember(exams, today) { exams.filter { it.epochDay >= today }.minByOrNull { it.epochDay } }

    val results = remember(
        query, schedules, todos, subjects, homeworks, performanceTasks, exams,
        timetable, mistakes, schoolEvents, importantDates, submissions
    ) {
        DayflowUseCases.searchAll(
            query, schedules, todos, subjects, homeworks, performanceTasks, exams,
            timetable, mistakes, schoolEvents, importantDates, submissions
        )
    }

    val deadlines = remember(todos, homeworks, performanceTasks, today) {
        val list = ArrayList<DeadlineItem>()
        todos.filter { !it.isArchived && it.status != TodoStatus.DONE }.forEach {
            val d = it.dueEpochDay
            if (d != null && d <= today + 7) list.add(DeadlineItem("할 일", it.title, d))
        }
        homeworks.filter { !it.isCompleted && it.dueEpochDay <= today + 7 }.forEach {
            list.add(DeadlineItem("숙제", it.title, it.dueEpochDay))
        }
        performanceTasks.filter { !it.isCompleted && it.dueEpochDay <= today + 7 }.forEach {
            list.add(DeadlineItem("수행평가", it.title, it.dueEpochDay))
        }
        list.sortedBy { it.dueEpochDay }.take(6)
    }
    val upcoming = remember(expanded, today) { expanded.filter { it.epochDay >= today }.take(5) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = DayflowScreenPadding,
        verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)
    ) {
        // 헤더
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = DayflowUseCases.formatDate(today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) query = ""
                    },
                    modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                ) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "통합 검색",
                        tint = colors.textPrimary
                    )
                }
            }
        }

        // 통합 검색
        if (searchOpen) {
            item {
                DayflowCard {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("일정, 할 일, 과목, 시험 검색") }
                    )
                    if (query.isNotBlank() && results.isEmpty()) {
                        Text(
                            text = "검색 결과가 없어요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                    results.take(20).forEach { r ->
                        DayflowCard(onClick = {
                            searchOpen = false
                            query = ""
                            onNavigate(r.targetTab)
                        }) {
                            Text(
                                text = "${r.type} · ${r.title}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                            if (r.subtitle.isNotBlank()) {
                                Text(
                                    text = r.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 날씨 + 알림 칩
        item {
            DayflowCard {
                if (weather == null) {
                    Text(
                        text = "날씨 정보가 아직 없어요",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "설정에서 날씨를 새로고침하면 우산·겉옷 알림을 받을 수 있어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${weather.temperatureC.toDouble().roundToInt()}°C",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${weather.minTempC.toDouble().roundToInt()}° / ${weather.maxTempC.toDouble().roundToInt()}°",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "미세먼지 ${weather.pm10.toDouble().roundToInt()} · 초미세 ${weather.pm25.toDouble().roundToInt()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    if (alerts.isEmpty()) {
                        Text(
                            text = "특별한 날씨 주의사항이 없어요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.success
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
                        ) {
                            alerts.forEach { a ->
                                DayflowChip(
                                    label = DayflowUseCases.alertLabel(a),
                                    selected = true,
                                    onClick = { }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 브리핑
        item {
            DayflowSectionHeader(title = "오늘의 브리핑")
            DayflowCard {
                Text(
                    text = briefing,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }

        // 요약 지표
        item {
            DayflowSectionHeader(title = "오늘의 요약")
            Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                StatTile("일정", "${stats.todaySchedules}", Modifier.weight(1f)) { onNavigate(DayflowTab.PLANNER) }
                StatTile("할 일", "${stats.pendingTodos}", Modifier.weight(1f)) { onNavigate(DayflowTab.TODO) }
            }
            Row(
                modifier = Modifier.padding(top = DayflowTokens.sm),
                horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
            ) {
                StatTile("공부", DayflowUseCases.formatDuration(stats.studyMinutesToday), Modifier.weight(1f)) {
                    onNavigate(DayflowTab.STUDY)
                }
                StatTile(
                    nextExam?.title ?: "시험",
                    nextExam?.let { DayflowUseCases.formatDDay(it.epochDay, today) } ?: "-",
                    Modifier.weight(1f)
                ) { onNavigate(DayflowTab.SCHOOL) }
            }
        }

        // 다가오는 일정
        item {
            DayflowSectionHeader(
                title = "다가오는 일정",
                actionLabel = "플래너",
                onAction = { onNavigate(DayflowTab.PLANNER) }
            )
            if (upcoming.isEmpty()) {
                DayflowCard {
                    Text(
                        text = "앞으로 7일간 일정이 없어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }
        items(upcoming.size) { index ->
            val s = upcoming[index]
            DayflowCard(onClick = { onNavigate(DayflowTab.PLANNER) }) {
                Text(
                    text = s.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = "${DayflowUseCases.formatDate(s.epochDay)} ${DayflowUseCases.formatMinute(s.startMinute)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // 마감 임박
        item {
            DayflowSectionHeader(
                title = "마감 임박",
                actionLabel = "할 일",
                onAction = { onNavigate(DayflowTab.TODO) }
            )
            if (deadlines.isEmpty()) {
                DayflowCard {
                    Text(
                        text = "일주일 안에 마감인 항목이 없어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }
        items(deadlines.size) { index ->
            val item = deadlines[index]
            val overdue = item.dueEpochDay < today
            DayflowCard(onClick = {
                onNavigate(if (item.kind == "할 일") DayflowTab.TODO else DayflowTab.SCHOOL)
            }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = item.kind,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = DayflowUseCases.formatDDay(item.dueEpochDay, today),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (overdue) colors.error else colors.primary
                    )
                }
            }
        }

        // 빠른 추가
        item {
            DayflowSectionHeader(title = "빠른 추가")
            Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                DayflowPrimaryButton(
                    text = "+ 일정",
                    onClick = { quickAdd = QuickAddKind.SCHEDULE },
                    modifier = Modifier.weight(1f)
                )
                DayflowPrimaryButton(
                    text = "+ 할 일",
                    onClick = { quickAdd = QuickAddKind.TODO },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    quickAdd?.let { kind ->
        QuickAddDialog(
            kind = kind,
            onDismiss = { quickAdd = null },
            onSaveSchedule = { title, start, end ->
                scope.launch {
                    repo.upsertSchedule(Schedule(title = title, epochDay = today, startMinute = start, endMinute = end))
                }
                quickAdd = null
            },
            onSaveTodo = { title, priority ->
                scope.launch {
                    repo.upsertTodo(Todo(title = title, dueEpochDay = today, priority = priority))
                }
                quickAdd = null
            }
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalDayflowColors.current
    DayflowCard(modifier = modifier, onClick = onClick) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickAddDialog(
    kind: QuickAddKind,
    onDismiss: () -> Unit,
    onSaveSchedule: (String, Int, Int) -> Unit,
    onSaveTodo: (String, Priority) -> Unit
) {
    val colors = LocalDayflowColors.current
    var title by remember { mutableStateOf("") }
    var startText by remember { mutableStateOf("09:00") }
    var endText by remember { mutableStateOf("10:00") }
    var priority by remember { mutableStateOf(Priority.MEDIUM) }

    val start = DayflowUseCases.parseMinute(startText)
    val end = DayflowUseCases.parseMinute(endText)
    val valid = title.isNotBlank() &&
        (kind == QuickAddKind.TODO || (start != null && end != null && end > start))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceHigh,
        shape = DayflowTokens.panelShape,
        title = {
            Text(
                text = if (kind == QuickAddKind.SCHEDULE) "일정 빠른 추가" else "할 일 빠른 추가",
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("제목") }
                )
                if (kind == QuickAddKind.SCHEDULE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            isError = start == null,
                            label = { Text("시작 HH:mm") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            isError = end == null || (start != null && end <= start),
                            label = { Text("종료 HH:mm") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
                    ) {
                        Priority.values().forEach { p ->
                            DayflowChip(
                                label = priorityLabel(p),
                                selected = priority == p,
                                onClick = { priority = p }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                modifier = Modifier.heightIn(min = DayflowTokens.minTouch),
                onClick = {
                    if (kind == QuickAddKind.SCHEDULE) {
                        onSaveSchedule(title.trim(), start ?: 0, end ?: 0)
                    } else {
                        onSaveTodo(title.trim(), priority)
                    }
                }
            ) { Text("저장", color = if (valid) colors.primary else colors.textSecondary) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
            ) { Text("취소", color = colors.textSecondary) }
        }
    )
}
