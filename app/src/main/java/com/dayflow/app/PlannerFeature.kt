package com.dayflow.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import kotlinx.coroutines.launch
import java.time.LocalDate

// ───────────────────────── 공용 라벨 / 보조 컴포저블 ─────────────────────────

internal fun priorityLabel(p: Priority): String = when (p) {
    Priority.LOW -> "낮음"
    Priority.MEDIUM -> "보통"
    Priority.HIGH -> "높음"
}

internal fun statusLabel(s: TodoStatus): String = when (s) {
    TodoStatus.PENDING -> "대기"
    TodoStatus.IN_PROGRESS -> "진행중"
    TodoStatus.DONE -> "완료"
    TodoStatus.DELAYED -> "지연"
}

internal fun repeatLabel(r: RepeatRule): String = when (r) {
    RepeatRule.NONE -> "반복 없음"
    RepeatRule.DAILY -> "매일"
    RepeatRule.WEEKLY -> "매주"
    RepeatRule.MONTHLY -> "매월"
    RepeatRule.YEARLY -> "매년"
    RepeatRule.CUSTOM_DAYS -> "요일 선택"
}

/** 날짜를 ±1일/±7일 단위로 조정하는 간단한 선택기. */
@Composable
internal fun DayStepper(label: String, epochDay: Long, onChange: (Long) -> Unit) {
    val colors = LocalDayflowColors.current
    Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.xs)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Text(
            text = DayflowUseCases.formatDate(epochDay),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("−7" to -7L, "−1" to -1L, "+1" to 1L, "+7" to 7L).forEach { (text, delta) ->
                TextButton(
                    onClick = { onChange(epochDay + delta) },
                    modifier = Modifier.defaultMinSize(
                        minWidth = DayflowTokens.minTouch,
                        minHeight = DayflowTokens.minTouch
                    )
                ) { Text(text = text, color = colors.primary) }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(3)) },
        modifier = modifier,
        singleLine = true,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun DialogButtons(
    colors: DayflowColors,
    enabled: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs)) {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
        ) { Text("닫기", color = colors.textSecondary) }
        TextButton(
            onClick = onSave,
            enabled = enabled,
            modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
        ) { Text("저장", color = if (enabled) colors.primary else colors.textSecondary) }
    }
}

// ───────────────────────── 플래너 ─────────────────────────

private data class ScheduleDialogState(
    val occurrence: Schedule?,
    val stored: Schedule?,
    val defaultDay: Long
)

@Composable
fun PlannerScreen(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val schedules by remember(repo) { repo.observeAllSchedules() }.collectAsState(initial = emptyList())

    val today = remember { DayflowUseCases.todayEpochDay() }
    var selectedDay by rememberSaveable { mutableStateOf(today) }
    var weekMode by rememberSaveable { mutableStateOf(true) }
    var dialog by remember { mutableStateOf<ScheduleDialogState?>(null) }

    val weekStart = selectedDay - (LocalDate.ofEpochDay(selectedDay).dayOfWeek.value - 1)
    val rangeStart = if (weekMode) weekStart else selectedDay
    val rangeEnd = if (weekMode) weekStart + 6 else selectedDay

    val weekExpanded = remember(schedules, weekStart) {
        DayflowUseCases.expandRecurringSchedules(schedules, weekStart, weekStart + 6)
    }
    val visible = remember(weekExpanded, rangeStart, rangeEnd) {
        weekExpanded.filter { it.epochDay in rangeStart..rangeEnd }
    }
    val conflicts = remember(visible) { DayflowUseCases.detectScheduleConflicts(visible) }
    val conflictKeys = remember(conflicts) {
        conflicts.flatMap { listOf(it.first.id to it.first.epochDay, it.second.id to it.second.epochDay) }.toSet()
    }
    val cancelled = remember(schedules, rangeStart, rangeEnd) {
        schedules.filter { it.isCancelled && it.epochDay in rangeStart..rangeEnd }
            .sortedWith(compareBy({ it.epochDay }, { it.startMinute }))
    }
    val daysWithItems = remember(weekExpanded) { weekExpanded.map { it.epochDay }.toSet() }
    val byDay = remember(visible) { visible.groupBy { it.epochDay } }

    /** 반복 일정의 한 회차를 바꿀 때는 예외 일정을 만들고, 그 외에는 원본을 갱신한다. */
    fun changeOccurrence(occ: Schedule, change: (Schedule) -> Schedule) {
        scope.launch {
            val stored = schedules.firstOrNull { it.id == occ.id }
            if (occ.isException || occ.repeatRule == RepeatRule.NONE) {
                repo.upsertSchedule(change(stored ?: occ))
            } else {
                repo.upsertSchedule(
                    change(
                        occ.copy(
                            id = 0L,
                            isException = true,
                            parentId = occ.id,
                            repeatRule = RepeatRule.NONE,
                            repeatDaysMask = 0,
                            repeatEndEpochDay = null
                        )
                    )
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = DayflowScreenPadding,
        verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "플래너",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )
                DayflowPrimaryButton(
                    text = "+ 일정",
                    onClick = { dialog = ScheduleDialogState(null, null, selectedDay) }
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DayflowChip(label = "주간", selected = weekMode, onClick = { weekMode = true })
                    DayflowChip(label = "일간", selected = !weekMode, onClick = { weekMode = false })
                    DayflowChip(label = "오늘", selected = false, onClick = { selectedDay = today })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { selectedDay -= 7 },
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) { Text("◀ 이전 주", color = colors.primary) }
                    val ws = LocalDate.ofEpochDay(weekStart)
                    Text(
                        text = "${ws.monthValue}월 ${ws.dayOfMonth}일 주",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    TextButton(
                        onClick = { selectedDay += 7 },
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) { Text("다음 주 ▶", color = colors.primary) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs)
                ) {
                    for (i in 0 until 7) {
                        val day = weekStart + i
                        val d = LocalDate.ofEpochDay(day)
                        val dot = if (day in daysWithItems) "•" else " "
                        DayflowChip(
                            label = "${DayflowUseCases.weekdayShort(i + 1)}\n${d.dayOfMonth}\n$dot",
                            selected = day == selectedDay,
                            onClick = { selectedDay = day },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            item {
                DayflowCard {
                    Text(
                        text = "⚠ 일정 충돌 ${conflicts.size}건",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.error
                    )
                    conflicts.take(5).forEach { (a, b) ->
                        Text(
                            text = "${DayflowUseCases.formatDate(a.epochDay)} · ${a.title} ↔ ${b.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        if (visible.isEmpty() && cancelled.isEmpty()) {
            item {
                DayflowEmptyState(
                    title = "등록된 일정이 없어요",
                    description = if (weekMode) "이번 주 일정을 추가해 보세요." else "이 날의 일정을 추가해 보세요.",
                    actionLabel = "일정 추가",
                    onAction = { dialog = ScheduleDialogState(null, null, selectedDay) }
                )
            }
        }

        byDay.keys.sorted().forEach { day ->
            item(key = "header-$day") {
                DayflowSectionHeader(title = DayflowUseCases.formatDate(day))
            }
            val list = byDay[day].orEmpty()
            items(list.size, key = { "s-${list[it].id}-$day-${list[it].isException}" }) { index ->
                val s = list[index]
                ScheduleRow(
                    schedule = s,
                    conflict = (s.id to s.epochDay) in conflictKeys,
                    onToggleComplete = { changeOccurrence(s) { it.copy(isCompleted = !s.isCompleted) } },
                    onClick = {
                        val stored = schedules.firstOrNull { it.id == s.id }
                        dialog = ScheduleDialogState(s, stored ?: s, s.epochDay)
                    }
                )
            }
        }

        if (cancelled.isNotEmpty()) {
            item { DayflowSectionHeader(title = "취소된 일정") }
            items(cancelled.size, key = { "c-${cancelled[it].id}" }) { index ->
                val s = cancelled[index]
                DayflowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "${DayflowUseCases.formatDate(s.epochDay)} ${DayflowUseCases.formatMinute(s.startMinute)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        TextButton(
                            onClick = { scope.launch { repo.upsertSchedule(s.copy(isCancelled = false)) } },
                            modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                        ) { Text("복원", color = colors.primary) }
                    }
                }
            }
        }
    }

    dialog?.let { state ->
        ScheduleEditDialog(
            initial = state.stored,
            defaultDay = state.defaultDay,
            isOccurrence = state.occurrence != null,
            occurrenceCancelled = state.occurrence?.isCancelled ?: false,
            onDismiss = { dialog = null },
            onSave = { item ->
                scope.launch { repo.upsertSchedule(item) }
                dialog = null
            },
            onDelete = state.stored?.let { stored ->
                {
                    scope.launch { repo.deleteSchedule(stored) }
                    dialog = null
                }
            },
            onToggleCancel = state.occurrence?.let { occ ->
                {
                    changeOccurrence(occ) { it.copy(isCancelled = !it.isCancelled) }
                    dialog = null
                }
            }
        )
    }
}

@Composable
private fun ScheduleRow(
    schedule: Schedule,
    conflict: Boolean,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit
) {
    val colors = LocalDayflowColors.current
    DayflowCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = schedule.isCompleted,
                onCheckedChange = { onToggleComplete() },
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary,
                    uncheckedColor = colors.textSecondary
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = schedule.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (schedule.isCompleted) colors.textSecondary else colors.textPrimary
                )
                Text(
                    text = "${DayflowUseCases.formatMinute(schedule.startMinute)} – ${DayflowUseCases.formatMinute(schedule.endMinute)}" +
                        if (schedule.location.isNotBlank()) " · ${schedule.location}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                val badges = ArrayList<String>()
                if (schedule.travelMinutes + schedule.prepMinutes > 0) {
                    val dep = DayflowUseCases.calculateDepartureMinute(
                        schedule.startMinute, schedule.travelMinutes, schedule.prepMinutes
                    )
                    badges.add("출발 ${DayflowUseCases.formatMinute(dep)}")
                }
                if (schedule.repeatRule != RepeatRule.NONE || schedule.isException) badges.add("🔁 반복")
                if (badges.isNotEmpty()) {
                    Text(
                        text = badges.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondary
                    )
                }
            }
            if (conflict) {
                Text(
                    text = "충돌",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error
                )
            }
        }
    }
}

@Composable
private fun ScheduleEditDialog(
    initial: Schedule?,
    defaultDay: Long,
    isOccurrence: Boolean,
    occurrenceCancelled: Boolean,
    onDismiss: () -> Unit,
    onSave: (Schedule) -> Unit,
    onDelete: (() -> Unit)?,
    onToggleCancel: (() -> Unit)?
) {
    val colors = LocalDayflowColors.current

    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var day by remember(initial) { mutableStateOf(initial?.epochDay ?: defaultDay) }
    var startText by remember(initial) {
        mutableStateOf(DayflowUseCases.formatMinute(initial?.startMinute ?: 540))
    }
    var endText by remember(initial) {
        mutableStateOf(DayflowUseCases.formatMinute(initial?.endMinute ?: 600))
    }
    var travelText by remember(initial) { mutableStateOf((initial?.travelMinutes ?: 0).toString()) }
    var prepText by remember(initial) { mutableStateOf((initial?.prepMinutes ?: 0).toString()) }
    var location by remember(initial) { mutableStateOf(initial?.location ?: "") }
    var packing by remember(initial) { mutableStateOf(initial?.packingList ?: "") }
    var memo by remember(initial) { mutableStateOf(initial?.memo ?: "") }
    var rule by remember(initial) { mutableStateOf(initial?.repeatRule ?: RepeatRule.NONE) }
    var mask by remember(initial) { mutableStateOf(initial?.repeatDaysMask ?: 0) }
    var hasEnd by remember(initial) { mutableStateOf(initial?.repeatEndEpochDay != null) }
    var endDay by remember(initial) {
        mutableStateOf(initial?.repeatEndEpochDay ?: ((initial?.epochDay ?: defaultDay) + 30))
    }

    val start = DayflowUseCases.parseMinute(startText)
    val end = DayflowUseCases.parseMinute(endText)
    val travel = travelText.toIntOrNull() ?: 0
    val prep = prepText.toIntOrNull() ?: 0
    val valid = title.isNotBlank() && start != null && end != null && end > start

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceHigh,
        shape = DayflowTokens.panelShape,
        title = {
            Text(
                text = if (initial == null) "일정 추가" else "일정 수정",
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
            ) {
                if (isOccurrence && initial != null && initial.repeatRule != RepeatRule.NONE && !initial.isException) {
                    Text(
                        text = "반복 일정 전체가 수정됩니다. 완료·취소는 선택한 날짜에만 적용돼요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.tertiary
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("제목") }
                )
                DayStepper(label = "날짜", epochDay = day, onChange = { day = it })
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
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("장소") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                    NumberField("이동(분)", travelText, { travelText = it }, Modifier.weight(1f))
                    NumberField("준비(분)", prepText, { prepText = it }, Modifier.weight(1f))
                }
                if (start != null) {
                    val dep = DayflowUseCases.calculateDepartureMinute(start, travel, prep)
                    Text(
                        text = "출발 시각 ${DayflowUseCases.formatMinute(dep)} (이동 ${travel}분 + 준비 ${prep}분)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary
                    )
                }

                Text("반복", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
                ) {
                    RepeatRule.values().forEach { r ->
                        DayflowChip(label = repeatLabel(r), selected = rule == r, onClick = { rule = r })
                    }
                }
                if (rule == RepeatRule.CUSTOM_DAYS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs)
                    ) {
                        for (i in 0 until 7) {
                            DayflowChip(
                                label = DayflowUseCases.weekdayShort(i + 1),
                                selected = (mask shr i) and 1 == 1,
                                onClick = { mask = mask xor (1 shl i) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (rule != RepeatRule.NONE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                        DayflowChip(label = "종료 없음", selected = !hasEnd, onClick = { hasEnd = false })
                        DayflowChip(label = "종료일 지정", selected = hasEnd, onClick = { hasEnd = true })
                    }
                    if (hasEnd) {
                        DayStepper(label = "반복 종료일", epochDay = endDay, onChange = { endDay = it })
                    }
                }

                OutlinedTextField(
                    value = packing,
                    onValueChange = { packing = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("준비물") }
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("메모") }
                )

                if (onToggleCancel != null) {
                    TextButton(
                        onClick = onToggleCancel,
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) {
                        Text(
                            text = if (occurrenceCancelled) "취소 해제" else "이 일정 취소",
                            color = colors.tertiary
                        )
                    }
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) {
                        val repeating = initial != null && initial.repeatRule != RepeatRule.NONE
                        Text(
                            text = if (repeating) "삭제 (반복 전체)" else "삭제",
                            color = colors.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            DialogButtons(
                colors = colors,
                enabled = valid,
                onDismiss = onDismiss,
                onSave = {
                    val base = initial ?: Schedule(
                        title = "",
                        epochDay = day,
                        startMinute = 0,
                        endMinute = 0
                    )
                    onSave(
                        base.copy(
                            title = title.trim(),
                            epochDay = day,
                            startMinute = start ?: 0,
                            endMinute = end ?: 0,
                            location = location.trim(),
                            memo = memo.trim(),
                            packingList = packing.trim(),
                            travelMinutes = travel,
                            prepMinutes = prep,
                            repeatRule = rule,
                            repeatDaysMask = if (rule == RepeatRule.CUSTOM_DAYS) mask else 0,
                            repeatEndEpochDay = if (rule != RepeatRule.NONE && hasEnd) endDay else null
                        )
                    )
                }
            )
        }
    )
}

// ───────────────────────── 할 일 ─────────────────────────

private enum class TodoFilter(val label: String, val status: TodoStatus?) {
    ALL("전체", null),
    PENDING("대기", TodoStatus.PENDING),
    IN_PROGRESS("진행중", TodoStatus.IN_PROGRESS),
    DONE("완료", TodoStatus.DONE),
    DELAYED("지연", TodoStatus.DELAYED)
}

private data class TodoDialogState(val todo: Todo?)

@Composable
fun TodoScreen(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val todos by remember(repo) { repo.observeAllTodos() }.collectAsState(initial = emptyList())
    val today = remember { DayflowUseCases.todayEpochDay() }

    var filter by rememberSaveable { mutableStateOf(TodoFilter.ALL) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<TodoDialogState?>(null) }

    val list = remember(todos, filter, showArchive) {
        todos
            .filter { it.isArchived == showArchive }
            .filter { filter.status == null || it.status == filter.status }
            .sortedWith(
                compareBy<Todo>({ -it.priority.ordinal }, { it.dueEpochDay ?: Long.MAX_VALUE }, { it.id })
            )
    }

    fun setStatus(todo: Todo, status: TodoStatus) {
        scope.launch {
            repo.upsertTodo(
                todo.copy(
                    status = status,
                    completedAtMillis = if (status == TodoStatus.DONE) System.currentTimeMillis() else null
                )
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = DayflowScreenPadding,
        verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showArchive) "보관함" else "할 일",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )
                DayflowPrimaryButton(text = "+ 할 일", onClick = { dialog = TodoDialogState(null) })
            }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
            ) {
                TodoFilter.values().forEach { f ->
                    DayflowChip(label = f.label, selected = filter == f, onClick = { filter = f })
                }
                DayflowChip(
                    label = "보관함",
                    selected = showArchive,
                    onClick = { showArchive = !showArchive }
                )
            }
        }

        if (list.isEmpty()) {
            item {
                DayflowEmptyState(
                    title = if (showArchive) "보관된 할 일이 없어요" else "표시할 할 일이 없어요",
                    description = if (showArchive) "완료한 할 일을 보관함으로 옮길 수 있어요."
                    else "새 할 일을 추가해 하루를 정리해 보세요.",
                    actionLabel = if (showArchive) null else "할 일 추가",
                    onAction = if (showArchive) null else ({ dialog = TodoDialogState(null) })
                )
            }
        }

        items(list.size, key = { list[it].id }) { index ->
            val todo = list[index]
            val done = todo.status == TodoStatus.DONE
            val due = todo.dueEpochDay
            DayflowCard(onClick = { dialog = TodoDialogState(todo) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = done,
                        onCheckedChange = { checked ->
                            setStatus(todo, if (checked) TodoStatus.DONE else TodoStatus.PENDING)
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.primary,
                            checkmarkColor = colors.onPrimary,
                            uncheckedColor = colors.textSecondary
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todo.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (done) colors.textSecondary else colors.textPrimary
                        )
                        Text(
                            text = "${priorityLabel(todo.priority)} · ${statusLabel(todo.status)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (due != null) {
                        Text(
                            text = DayflowUseCases.formatDDay(due, today),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (!done && due < today) colors.error else colors.primary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs)) {
                    if (todo.status != TodoStatus.IN_PROGRESS && !done) {
                        TextButton(
                            onClick = { setStatus(todo, TodoStatus.IN_PROGRESS) },
                            modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                        ) { Text("시작", color = colors.secondary) }
                    }
                    TextButton(
                        onClick = {
                            scope.launch { repo.upsertTodo(todo.copy(isArchived = !todo.isArchived)) }
                        },
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) {
                        Text(
                            text = if (todo.isArchived) "보관 해제" else "보관",
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    dialog?.let { state ->
        TodoEditDialog(
            initial = state.todo,
            defaultDay = today,
            onDismiss = { dialog = null },
            onSave = { item ->
                scope.launch { repo.upsertTodo(item) }
                dialog = null
            },
            onDelete = state.todo?.let { t ->
                {
                    scope.launch { repo.deleteTodo(t) }
                    dialog = null
                }
            }
        )
    }
}

@Composable
private fun TodoEditDialog(
    initial: Todo?,
    defaultDay: Long,
    onDismiss: () -> Unit,
    onSave: (Todo) -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = LocalDayflowColors.current
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var memo by remember(initial) { mutableStateOf(initial?.memo ?: "") }
    var priority by remember(initial) { mutableStateOf(initial?.priority ?: Priority.MEDIUM) }
    var status by remember(initial) { mutableStateOf(initial?.status ?: TodoStatus.PENDING) }
    var hasDue by remember(initial) { mutableStateOf(initial == null || initial.dueEpochDay != null) }
    var due by remember(initial) { mutableStateOf(initial?.dueEpochDay ?: defaultDay) }
    var archived by remember(initial) { mutableStateOf(initial?.isArchived ?: false) }

    val valid = title.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceHigh,
        shape = DayflowTokens.panelShape,
        title = {
            Text(
                text = if (initial == null) "할 일 추가" else "할 일 수정",
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("제목") }
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("메모") }
                )
                Text("우선순위", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
                ) {
                    Priority.values().forEach { p ->
                        DayflowChip(label = priorityLabel(p), selected = priority == p, onClick = { priority = p })
                    }
                }
                Text("상태", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
                ) {
                    TodoStatus.values().forEach { s ->
                        DayflowChip(label = statusLabel(s), selected = status == s, onClick = { status = s })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                    DayflowChip(label = "기한 없음", selected = !hasDue, onClick = { hasDue = false })
                    DayflowChip(label = "기한 지정", selected = hasDue, onClick = { hasDue = true })
                }
                if (hasDue) {
                    DayStepper(label = "기한", epochDay = due, onChange = { due = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                    DayflowChip(label = "보관함에 넣기", selected = archived, onClick = { archived = !archived })
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) { Text("삭제", color = colors.error) }
                }
            }
        },
        confirmButton = {
            DialogButtons(
                colors = colors,
                enabled = valid,
                onDismiss = onDismiss,
                onSave = {
                    val base = initial ?: Todo(title = "", dueEpochDay = null, priority = priority)
                    val wasDone = base.status == TodoStatus.DONE
                    val completedAt = when {
                        status != TodoStatus.DONE -> null
                        wasDone && base.completedAtMillis != null -> base.completedAtMillis
                        else -> System.currentTimeMillis()
                    }
                    onSave(
                        base.copy(
                            title = title.trim(),
                            memo = memo.trim(),
                            priority = priority,
                            status = status,
                            dueEpochDay = if (hasDue) due else null,
                            isArchived = archived,
                            completedAtMillis = completedAt
                        )
                    )
                }
            )
        }
    )
}
