package com.dayflow.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate

// ═════════════════════════════════════════════════════════════
// 공통 폼 헬퍼 (internal) — StudyFeature / LifestyleFeature / SettingsFeature 에서도 재사용
// 색·모서리·간격은 모두 AppShell 의 DayflowTokens / LocalDayflowColors 만 사용한다.
// ═════════════════════════════════════════════════════════════

internal fun dfParseDate(text: String): Long? =
    runCatching { LocalDate.parse(text.trim()).toEpochDay() }.getOrNull()

internal fun dfDateText(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

internal fun dfSubjectName(subjects: List<Subject>, id: Long?): String =
    subjects.firstOrNull { it.id == id }?.name?.ifBlank { "(이름 없음)" } ?: "과목 없음"

internal fun Color.toHexString(): String = "#%06X".format(toArgb() and 0xFFFFFF)

internal fun dfParseColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
internal fun <T> dfList(repo: DayflowRepository, source: (DayflowRepository) -> Flow<List<T>>): State<List<T>> {
    val flow = remember(repo) { source(repo) }
    return flow.collectAsState(initial = emptyList())
}

@Composable
internal fun DfChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
internal fun DfTextAction(label: String, onClick: () -> Unit, color: Color? = null) {
    val colors = LocalDayflowColors.current
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = DayflowTokens.minTouch)) {
        Text(text = label, color = color ?: colors.primary)
    }
}

@Composable
internal fun DfLabel(text: String) {
    val colors = LocalDayflowColors.current
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
}

@Composable
internal fun DfProgressBar(percent: Int) {
    val colors = LocalDayflowColors.current
    LinearProgressIndicator(
        progress = (percent.coerceIn(0, 100)) / 100f,
        modifier = Modifier.fillMaxWidth(),
        color = colors.primary,
        trackColor = colors.surfaceVariant
    )
}

@Composable
internal fun dfCheckboxColors() = LocalDayflowColors.current.let {
    CheckboxDefaults.colors(
        checkedColor = it.primary,
        uncheckedColor = it.textSecondary,
        checkmarkColor = it.onPrimary
    )
}

@Composable
internal fun DfField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    numeric: Boolean = false,
    isError: Boolean = false,
    supporting: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 4,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        supportingText = if (supporting != null) {
            { Text(supporting) }
        } else null,
        shape = DayflowTokens.buttonShape
    )
}

/** yyyy-MM-dd 입력 필드. required=false 면 비워 둘 수 있다. */
@Composable
internal fun DfDateField(label: String, value: String, onValueChange: (String) -> Unit, required: Boolean = true) {
    val invalid = value.isNotBlank() && dfParseDate(value) == null || (required && value.isBlank())
    DfField(
        label = "$label (yyyy-MM-dd)",
        value = value,
        onValueChange = onValueChange,
        isError = invalid,
        supporting = if (invalid) "예: 2026-12-19" else null
    )
}

@Composable
internal fun DfTimeField(label: String, value: String, onValueChange: (String) -> Unit) {
    val invalid = DayflowUseCases.parseMinute(value) == null
    DfField(
        label = "$label (HH:mm)",
        value = value,
        onValueChange = onValueChange,
        isError = invalid,
        supporting = if (invalid) "예: 09:30" else null
    )
}

@Composable
internal fun DfFormDialog(
    title: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    confirmLabel: String = "저장",
    content: @Composable () -> Unit
) {
    val colors = LocalDayflowColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceHigh,
        shape = DayflowTokens.panelShape,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
            ) {
                content()
                if (onDelete != null) {
                    DfTextAction(label = "삭제", onClick = onDelete, color = colors.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = DayflowTokens.minTouch)) {
                Text("취소", color = colors.textSecondary)
            }
        }
    )
}

@Composable
internal fun DfSubjectPicker(
    subjects: List<Subject>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    allowNone: Boolean = false
) {
    val colors = LocalDayflowColors.current
    DfLabel("과목")
    if (subjects.isEmpty() && !allowNone) {
        Text(
            text = "먼저 학교 > 과목 탭에서 과목을 추가해 주세요.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.warning
        )
    }
    DfChipRow {
        if (allowNone) {
            DayflowChip(label = "과목 없음", selected = selectedId == null, onClick = { onSelect(null) })
        }
        subjects.forEach { s ->
            DayflowChip(
                label = s.name.ifBlank { "(이름 없음)" },
                selected = selectedId == s.id,
                onClick = { onSelect(s.id) }
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════
// SchoolScreen
// ═════════════════════════════════════════════════════════════

private val SchoolTabs = listOf("시간표", "과목", "과제", "수행평가", "시험", "학사일정·제출물")
private val WeekdayLabels = listOf("월", "화", "수", "목", "금", "토", "일")

@Composable
fun SchoolScreen(repo: DayflowRepository) {
    val subjects by dfList(repo) { it.observeAllSubjects() }
    val timetable by dfList(repo) { it.observeAllTimetable() }
    val homeworks by dfList(repo) { it.observeAllHomeworks() }
    val performances by dfList(repo) { it.observeAllPerformanceTasks() }
    val exams by dfList(repo) { it.observeAllExams() }
    val events by dfList(repo) { it.observeAllSchoolEvents() }
    val submissions by dfList(repo) { it.observeAllSubmissions() }
    val settings by remember(repo) { repo.settings }.collectAsState(initial = AppSettings())
    var tab by rememberSaveable { mutableStateOf(0) }
    val today = remember { DayflowUseCases.todayEpochDay() }

    Column(modifier = Modifier.fillMaxSize()) {
        DfChipRow(
            modifier = Modifier.padding(horizontal = DayflowTokens.cardPad, vertical = DayflowTokens.sm)
        ) {
            SchoolTabs.forEachIndexed { index, label ->
                DayflowChip(label = label, selected = tab == index, onClick = { tab = index })
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(DayflowScreenPadding),
            verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)
        ) {
            when (tab) {
                0 -> TimetableTab(repo, subjects, timetable)
                1 -> SubjectsTab(repo, subjects)
                2 -> HomeworkTab(repo, subjects, homeworks, today)
                3 -> PerformanceTab(repo, subjects, performances, today)
                4 -> ExamTab(repo, subjects, exams, settings.dailyStudyGoalMinutes, today)
                else -> CalendarTab(repo, subjects, events, submissions, today)
            }
        }
    }
}

// ───────────────────────── 시간표 ─────────────────────────

@Composable
private fun TimetableTab(repo: DayflowRepository, subjects: List<Subject>, entries: List<TimetableEntry>) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<TimetableEntry?>(null) }
    val periods = (1..maxOf(7, entries.maxOfOrNull { it.period } ?: 0)).toList()

    DayflowSectionHeader(title = "주간 시간표")
    if (subjects.isEmpty()) {
        DayflowEmptyState(
            title = "과목이 아직 없어요",
            description = "과목 탭에서 과목을 먼저 추가하면 시간표 칸을 채울 수 있어요."
        )
        return
    }

    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs), verticalAlignment = Alignment.CenterVertically) {
        Spacer(modifier = Modifier.width(DayflowTokens.lg))
        for (d in 0..4) {
            Text(
                text = WeekdayLabels[d],
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
        }
    }
    periods.forEach { p ->
        Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$p",
                modifier = Modifier.width(DayflowTokens.lg),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            for (day in 1..5) {
                val entry = entries.firstOrNull { it.dayOfWeek == day && it.period == p }
                val subject = entry?.let { e -> subjects.firstOrNull { it.id == e.subjectId } }
                val base = subject?.let { dfParseColor(it.colorHex, colors.primary) }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = DayflowTokens.chipShape,
                    color = base?.copy(alpha = 0.25f) ?: colors.surfaceVariant,
                    border = BorderStroke(DayflowTokens.borderWidth, base ?: colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .clickable {
                                dialog = entry ?: TimetableEntry(
                                    dayOfWeek = day,
                                    period = p,
                                    startMinute = 540 + (p - 1) * 60,
                                    endMinute = 540 + (p - 1) * 60 + 50
                                )
                            }
                            .heightIn(min = DayflowTokens.minTouch)
                            .padding(DayflowTokens.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (entry == null) {
                            Text("+", color = colors.textSecondary, style = MaterialTheme.typography.titleMedium)
                        } else {
                            Text(
                                text = subject?.name ?: "(삭제됨)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val room = entry.room.ifBlank { subject?.room.orEmpty() }
                            if (room.isNotBlank()) {
                                Text(
                                    text = room,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    Text(
        text = "칸을 누르면 추가·수정·삭제할 수 있어요.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary
    )

    dialog?.let { initial ->
        TimetableDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertTimetableEntry(saved) }; dialog = null },
            onDelete = if (initial.id != 0L) {
                { scope.launch { repo.deleteTimetableEntry(initial) }; dialog = null }
            } else null
        )
    }
}

@Composable
private fun TimetableDialog(
    initial: TimetableEntry,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onSave: (TimetableEntry) -> Unit,
    onDelete: (() -> Unit)?
) {
    var day by remember(initial) { mutableStateOf(initial.dayOfWeek) }
    var period by remember(initial) { mutableStateOf(initial.period.toString()) }
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var room by remember(initial) { mutableStateOf(initial.room) }
    var start by remember(initial) { mutableStateOf(DayflowUseCases.formatMinute(initial.startMinute)) }
    var end by remember(initial) { mutableStateOf(DayflowUseCases.formatMinute(initial.endMinute)) }

    val periodValue = period.toIntOrNull()
    val startMinute = DayflowUseCases.parseMinute(start)
    val endMinute = DayflowUseCases.parseMinute(end)
    val valid = periodValue != null && periodValue in 1..15 && subjectId != 0L &&
        startMinute != null && endMinute != null && endMinute > startMinute

    DfFormDialog(
        title = if (initial.id == 0L) "시간표 추가" else "시간표 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    dayOfWeek = day,
                    period = periodValue ?: initial.period,
                    subjectId = subjectId,
                    room = room.trim(),
                    startMinute = startMinute ?: initial.startMinute,
                    endMinute = endMinute ?: initial.endMinute
                )
            )
        },
        onDismiss = onDismiss,
        onDelete = onDelete
    ) {
        DfLabel("요일")
        DfChipRow {
            WeekdayLabels.forEachIndexed { i, label ->
                DayflowChip(label = label, selected = day == i + 1, onClick = { day = i + 1 })
            }
        }
        DfField("교시 (1~15)", period, { period = it.filter { c -> c.isDigit() }.take(2) }, numeric = true, isError = periodValue == null || periodValue !in 1..15)
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L })
        DfField("교실 (비우면 과목 교실 사용)", room, { room = it })
        DfTimeField("시작", start, { start = it })
        DfTimeField("종료", end, { end = it })
    }
}

// ───────────────────────── 과목 ─────────────────────────

@Composable
private fun SubjectsTab(repo: DayflowRepository, subjects: List<Subject>) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Subject?>(null) }

    DayflowSectionHeader(
        title = "과목",
        actionLabel = "추가",
        onAction = { dialog = Subject(sortOrder = subjects.size) }
    )
    if (subjects.isEmpty()) {
        DayflowEmptyState(
            title = "등록된 과목이 없어요",
            description = "과목을 추가하면 시간표·과제·시험에서 바로 선택할 수 있어요.",
            actionLabel = "과목 추가",
            onAction = { dialog = Subject() }
        )
    }
    subjects.sortedWith(compareBy({ it.sortOrder }, { it.id })).forEach { s ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
                Box(
                    modifier = Modifier
                        .size(DayflowTokens.md)
                        .background(dfParseColor(s.colorHex, colors.primary), DayflowTokens.chipShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.name.ifBlank { "(이름 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    val sub = listOf(s.teacher, s.room).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(text = sub, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
                DfTextAction("수정", { dialog = s })
                DfTextAction("삭제", { scope.launch { repo.deleteSubject(s) } }, colors.error)
            }
        }
    }

    dialog?.let { initial ->
        SubjectDialog(
            initial = initial,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertSubject(saved) }; dialog = null }
        )
    }
}

@Composable
private fun SubjectDialog(initial: Subject, onDismiss: () -> Unit, onSave: (Subject) -> Unit) {
    val colors = LocalDayflowColors.current
    val palette = listOf(colors.primary, colors.secondary, colors.tertiary, colors.success, colors.error, colors.warning)
    var name by remember(initial) { mutableStateOf(initial.name) }
    var teacher by remember(initial) { mutableStateOf(initial.teacher) }
    var room by remember(initial) { mutableStateOf(initial.room) }
    var colorHex by remember(initial) { mutableStateOf(initial.colorHex) }

    DfFormDialog(
        title = if (initial.id == 0L) "과목 추가" else "과목 수정",
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onSave(initial.copy(name = name.trim(), teacher = teacher.trim(), room = room.trim(), colorHex = colorHex)) },
        onDismiss = onDismiss
    ) {
        DfField("과목명", name, { name = it })
        DfField("교사", teacher, { teacher = it })
        DfField("교실", room, { room = it })
        DfLabel("색상")
        DfChipRow {
            palette.forEach { c ->
                val hex = c.toHexString()
                val selected = hex.equals(colorHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(DayflowTokens.minTouch)
                        .background(c, DayflowTokens.chipShape)
                        .border(
                            width = if (selected) DayflowTokens.xs else DayflowTokens.borderWidth,
                            color = if (selected) colors.textPrimary else colors.border,
                            shape = DayflowTokens.chipShape
                        )
                        .clickable { colorHex = hex }
                )
            }
        }
    }
}

// ───────────────────────── 과제 ─────────────────────────

@Composable
private fun HomeworkTab(repo: DayflowRepository, subjects: List<Subject>, homeworks: List<Homework>, today: Long) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Homework?>(null) }

    DayflowSectionHeader(
        title = "과제",
        actionLabel = "추가",
        onAction = { dialog = Homework(dueEpochDay = today) }
    )
    if (homeworks.isEmpty()) {
        DayflowEmptyState(
            title = "등록된 과제가 없어요",
            description = "과제를 추가하면 마감일까지 D-Day로 확인할 수 있어요.",
            actionLabel = "과제 추가",
            onAction = { dialog = Homework(dueEpochDay = today) }
        )
    }
    homeworks.sortedWith(compareBy<Homework>({ it.isCompleted }, { it.dueEpochDay }, { it.dueMinute })).forEach { h ->
        val overdue = !h.isCompleted && h.dueEpochDay < today
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = h.isCompleted,
                    onCheckedChange = { checked ->
                        scope.launch {
                            repo.upsertHomework(
                                h.copy(isCompleted = checked, progressPercent = if (checked) 100 else h.progressPercent)
                            )
                        }
                    },
                    colors = dfCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = h.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (h.isCompleted) colors.textSecondary else colors.textPrimary,
                        textDecoration = if (h.isCompleted) TextDecoration.LineThrough else null
                    )
                    Text(
                        text = "${dfSubjectName(subjects, h.subjectId)} · ${DayflowUseCases.formatDate(h.dueEpochDay)} ${DayflowUseCases.formatMinute(h.dueMinute)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = if (h.isCompleted) "완료" else DayflowUseCases.formatDDay(h.dueEpochDay, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (overdue) colors.error else colors.primary
                )
            }
            if (!h.isCompleted && h.progressPercent > 0) DfProgressBar(h.progressPercent)
            if (h.content.isNotBlank()) {
                Text(text = h.content, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("수정", { dialog = h })
                DfTextAction("삭제", { scope.launch { repo.deleteHomework(h) } }, colors.error)
            }
        }
    }

    dialog?.let { initial ->
        HomeworkDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertHomework(saved) }; dialog = null }
        )
    }
}

@Composable
private fun HomeworkDialog(initial: Homework, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (Homework) -> Unit) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var title by remember(initial) { mutableStateOf(initial.title) }
    var content by remember(initial) { mutableStateOf(initial.content) }
    var due by remember(initial) { mutableStateOf(dfDateText(initial.dueEpochDay)) }
    var dueTime by remember(initial) { mutableStateOf(DayflowUseCases.formatMinute(initial.dueMinute)) }
    var progress by remember(initial) { mutableStateOf(initial.progressPercent.toString()) }

    val dueDay = dfParseDate(due)
    val dueMinute = DayflowUseCases.parseMinute(dueTime)
    val progressValue = progress.toIntOrNull()
    val valid = title.isNotBlank() && dueDay != null && dueMinute != null && progressValue != null && progressValue in 0..100

    DfFormDialog(
        title = if (initial.id == 0L) "과제 추가" else "과제 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    subjectId = subjectId,
                    title = title.trim(),
                    content = content.trim(),
                    dueEpochDay = dueDay ?: initial.dueEpochDay,
                    dueMinute = dueMinute ?: initial.dueMinute,
                    progressPercent = progressValue ?: 0,
                    isCompleted = if ((progressValue ?: 0) >= 100) true else initial.isCompleted
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("제목", title, { title = it })
        DfField("내용", content, { content = it }, singleLine = false)
        DfDateField("마감일", due, { due = it })
        DfTimeField("마감 시각", dueTime, { dueTime = it })
        DfField("진행률 (0~100)", progress, { progress = it.filter { c -> c.isDigit() }.take(3) }, numeric = true, isError = progressValue == null || progressValue !in 0..100)
    }
}

// ───────────────────────── 수행평가 ─────────────────────────

@Composable
private fun PerformanceTab(repo: DayflowRepository, subjects: List<Subject>, tasks: List<PerformanceTask>, today: Long) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<PerformanceTask?>(null) }

    DayflowSectionHeader(
        title = "수행평가",
        actionLabel = "추가",
        onAction = { dialog = PerformanceTask(evalEpochDay = today) }
    )
    if (tasks.isEmpty()) {
        DayflowEmptyState(
            title = "등록된 수행평가가 없어요",
            description = "배점과 진행률을 기록하며 수행평가를 관리해 보세요.",
            actionLabel = "수행평가 추가",
            onAction = { dialog = PerformanceTask(evalEpochDay = today) }
        )
    }
    tasks.sortedBy { it.evalEpochDay }.forEach { t ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${dfSubjectName(subjects, t.subjectId)} · 평가일 ${DayflowUseCases.formatDate(t.evalEpochDay)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    t.dueEpochDay?.let {
                        Text(
                            text = "제출 마감 ${DayflowUseCases.formatDate(it)} (${DayflowUseCases.formatDDay(it, today)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Text(
                    text = DayflowUseCases.formatDDay(t.evalEpochDay, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (t.evalEpochDay < today) colors.textSecondary else colors.primary
                )
            }
            if (t.statusText.isNotBlank()) {
                Text(text = t.statusText, style = MaterialTheme.typography.bodyMedium, color = colors.tertiary)
            }
            DfProgressBar(t.progressPercent)
            Text(text = "진행률 ${t.progressPercent}%", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            if (t.prepContent.isNotBlank()) {
                Text(text = t.prepContent, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("수정", { dialog = t })
                DfTextAction("삭제", { scope.launch { repo.deletePerformanceTask(t) } }, colors.error)
            }
        }
    }

    dialog?.let { initial ->
        PerformanceDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertPerformanceTask(saved) }; dialog = null }
        )
    }
}

@Composable
private fun PerformanceDialog(initial: PerformanceTask, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (PerformanceTask) -> Unit) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var title by remember(initial) { mutableStateOf(initial.title) }
    var evalDay by remember(initial) { mutableStateOf(dfDateText(initial.evalEpochDay)) }
    var dueDay by remember(initial) { mutableStateOf(initial.dueEpochDay?.let { dfDateText(it) } ?: "") }
    var statusText by remember(initial) { mutableStateOf(initial.statusText) }
    var prep by remember(initial) { mutableStateOf(initial.prepContent) }
    var progress by remember(initial) { mutableStateOf(initial.progressPercent.toString()) }

    val evalValue = dfParseDate(evalDay)
    val dueValue = dfParseDate(dueDay)
    val progressValue = progress.toIntOrNull()
    val valid = title.isNotBlank() && evalValue != null && (dueDay.isBlank() || dueValue != null) &&
        progressValue != null && progressValue in 0..100

    DfFormDialog(
        title = if (initial.id == 0L) "수행평가 추가" else "수행평가 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    subjectId = subjectId,
                    title = title.trim(),
                    evalEpochDay = evalValue ?: initial.evalEpochDay,
                    dueEpochDay = if (dueDay.isBlank()) null else dueValue,
                    statusText = statusText.trim(),
                    prepContent = prep.trim(),
                    progressPercent = progressValue ?: 0
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("제목", title, { title = it })
        DfDateField("평가일", evalDay, { evalDay = it })
        DfDateField("제출 마감일 (선택)", dueDay, { dueDay = it }, required = false)
        DfField("배점 / 상태 (예: 배점 20점)", statusText, { statusText = it })
        DfField("준비 내용", prep, { prep = it }, singleLine = false)
        DfField("진행률 (0~100)", progress, { progress = it.filter { c -> c.isDigit() }.take(3) }, numeric = true, isError = progressValue == null || progressValue !in 0..100)
    }
}

// ───────────────────────── 시험 ─────────────────────────

@Composable
private fun ExamTab(
    repo: DayflowRepository,
    subjects: List<Subject>,
    exams: List<Exam>,
    dailyGoalMinutes: Int,
    today: Long
) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Exam?>(null) }
    val plan = remember(exams, dailyGoalMinutes, today) {
        DayflowUseCases.distributeStudyPlan(exams, dailyGoalMinutes, today)
    }

    DayflowSectionHeader(
        title = "시험",
        actionLabel = "추가",
        onAction = { dialog = Exam(examEpochDay = today + 7) }
    )

    DayflowCard {
        Text(text = "추천 하루 공부 시간", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        if (plan.isEmpty()) {
            Text(
                text = "다가오는 시험이 없거나 하루 공부 목표가 0분이에요. 설정에서 하루 공부 목표를 확인해 보세요.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            Text(
                text = "오늘 ${DayflowUseCases.formatDuration(plan[today] ?: 0)} (하루 가용 ${DayflowUseCases.formatDuration(dailyGoalMinutes)} 기준)",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.primary
            )
            plan.entries.sortedBy { it.key }.take(7).forEach { (day, minutes) ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(DayflowUseCases.formatDate(day), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    Text(DayflowUseCases.formatDuration(minutes), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                }
            }
        }
    }

    if (exams.isEmpty()) {
        DayflowEmptyState(
            title = "등록된 시험이 없어요",
            description = "시험을 추가하면 D-Day와 추천 공부 시간을 보여 드려요.",
            actionLabel = "시험 추가",
            onAction = { dialog = Exam(examEpochDay = today + 7) }
        )
    }
    exams.sortedBy { it.examEpochDay }.forEach { e ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = e.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${dfSubjectName(subjects, e.subjectId)} · ${DayflowUseCases.formatDate(e.examEpochDay)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = DayflowUseCases.formatDDay(e.examEpochDay, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (e.examEpochDay < today) colors.textSecondary else colors.primary
                )
            }
            if (e.scopeText.isNotBlank()) {
                Text(text = "범위: ${e.scopeText}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            if (e.statusText.isNotBlank()) {
                Text(text = e.statusText, style = MaterialTheme.typography.bodyMedium, color = colors.tertiary)
            }
            DfProgressBar(e.progressPercent)
            Text(text = "준비 ${e.progressPercent}%", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("수정", { dialog = e })
                DfTextAction("삭제", { scope.launch { repo.deleteExam(e) } }, colors.error)
            }
        }
    }

    dialog?.let { initial ->
        ExamDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertExam(saved) }; dialog = null }
        )
    }
}

@Composable
private fun ExamDialog(initial: Exam, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (Exam) -> Unit) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var title by remember(initial) { mutableStateOf(initial.title) }
    var examDay by remember(initial) { mutableStateOf(dfDateText(initial.examEpochDay)) }
    var scope by remember(initial) { mutableStateOf(initial.scopeText) }
    var status by remember(initial) { mutableStateOf(initial.statusText) }
    var progress by remember(initial) { mutableStateOf(initial.progressPercent.toString()) }

    val dayValue = dfParseDate(examDay)
    val progressValue = progress.toIntOrNull()
    val valid = title.isNotBlank() && dayValue != null && progressValue != null && progressValue in 0..100

    DfFormDialog(
        title = if (initial.id == 0L) "시험 추가" else "시험 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    subjectId = subjectId,
                    title = title.trim(),
                    examEpochDay = dayValue ?: initial.examEpochDay,
                    scopeText = scope.trim(),
                    statusText = status.trim(),
                    progressPercent = progressValue ?: 0
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("시험명", title, { title = it })
        DfDateField("시험일", examDay, { examDay = it })
        DfField("시험 범위", scope, { scope = it }, singleLine = false)
        DfField("상태 메모", status, { status = it })
        DfField("준비 진행률 (0~100)", progress, { progress = it.filter { c -> c.isDigit() }.take(3) }, numeric = true, isError = progressValue == null || progressValue !in 0..100)
    }
}

// ───────────────────────── 학사일정 · 제출물 ─────────────────────────

private fun SchoolEventType.label(): String = when (this) {
    SchoolEventType.OPENING -> "개학"
    SchoolEventType.CLOSING -> "종업"
    SchoolEventType.VACATION -> "방학"
    SchoolEventType.EVENT -> "행사"
    SchoolEventType.HOLIDAY -> "휴일"
    SchoolEventType.EXAM_PERIOD -> "시험 기간"
    SchoolEventType.CUSTOM -> "기타"
}

@Composable
private fun CalendarTab(
    repo: DayflowRepository,
    subjects: List<Subject>,
    events: List<SchoolEvent>,
    submissions: List<Submission>,
    today: Long
) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    var eventDialog by remember { mutableStateOf<SchoolEvent?>(null) }
    var submissionDialog by remember { mutableStateOf<Submission?>(null) }

    DayflowSectionHeader(
        title = "학사일정",
        actionLabel = "추가",
        onAction = { eventDialog = SchoolEvent(startEpochDay = today, endEpochDay = today) }
    )
    if (events.isEmpty()) {
        DayflowEmptyState(title = "등록된 학사일정이 없어요", description = "개학, 방학, 행사 일정을 기록해 두세요.")
    }
    events.sortedBy { it.startEpochDay }.forEach { ev ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "[${ev.type.label()}] ${ev.title.ifBlank { "(제목 없음)" }}",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    val range = if (ev.endEpochDay > ev.startEpochDay) {
                        "${DayflowUseCases.formatDate(ev.startEpochDay)} ~ ${DayflowUseCases.formatDate(ev.endEpochDay)}"
                    } else DayflowUseCases.formatDate(ev.startEpochDay)
                    Text(text = range, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                Text(
                    text = DayflowUseCases.formatDDay(ev.startEpochDay, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (ev.endEpochDay < today) colors.textSecondary else colors.primary
                )
            }
            if (ev.memo.isNotBlank()) {
                Text(text = ev.memo, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("수정", { eventDialog = ev })
                DfTextAction("삭제", { scope.launch { repo.deleteSchoolEvent(ev) } }, colors.error)
            }
        }
    }

    Spacer(modifier = Modifier.padding(top = DayflowTokens.sm))
    DayflowSectionHeader(
        title = "제출물",
        actionLabel = "추가",
        onAction = { submissionDialog = Submission(submittedEpochDay = today) }
    )
    if (submissions.isEmpty()) {
        DayflowEmptyState(title = "등록된 제출물이 없어요", description = "제출할 서류나 과제물을 등록하고 제출 완료를 체크해 보세요.")
    }
    submissions.sortedWith(compareBy({ it.isArchived }, { it.submittedEpochDay })).forEach { sub ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = sub.isArchived,
                    onCheckedChange = { checked ->
                        scope.launch {
                            repo.upsertSubmission(
                                sub.copy(isArchived = checked, submittedEpochDay = if (checked) today else sub.submittedEpochDay)
                            )
                        }
                    },
                    colors = dfCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sub.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (sub.isArchived) colors.textSecondary else colors.textPrimary,
                        textDecoration = if (sub.isArchived) TextDecoration.LineThrough else null
                    )
                    Text(
                        text = "${dfSubjectName(subjects, sub.subjectId)} · ${if (sub.isArchived) "제출 완료" else "제출 예정"} ${DayflowUseCases.formatDate(sub.submittedEpochDay)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            if (sub.description.isNotBlank()) {
                Text(text = sub.description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("수정", { submissionDialog = sub })
                DfTextAction("삭제", { scope.launch { repo.deleteSubmission(sub) } }, colors.error)
            }
        }
    }

    eventDialog?.let { initial ->
        SchoolEventDialog(
            initial = initial,
            onDismiss = { eventDialog = null },
            onSave = { saved -> scope.launch { repo.upsertSchoolEvent(saved) }; eventDialog = null }
        )
    }
    submissionDialog?.let { initial ->
        SubmissionDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { submissionDialog = null },
            onSave = { saved -> scope.launch { repo.upsertSubmission(saved) }; submissionDialog = null }
        )
    }
}

@Composable
private fun SchoolEventDialog(initial: SchoolEvent, onDismiss: () -> Unit, onSave: (SchoolEvent) -> Unit) {
    var title by remember(initial) { mutableStateOf(initial.title) }
    var type by remember(initial) { mutableStateOf(initial.type) }
    var start by remember(initial) { mutableStateOf(dfDateText(initial.startEpochDay)) }
    var end by remember(initial) { mutableStateOf(if (initial.endEpochDay > initial.startEpochDay) dfDateText(initial.endEpochDay) else "") }
    var memo by remember(initial) { mutableStateOf(initial.memo) }

    val startValue = dfParseDate(start)
    val endValue = if (end.isBlank()) startValue else dfParseDate(end)
    val valid = title.isNotBlank() && startValue != null && endValue != null && endValue >= startValue

    DfFormDialog(
        title = if (initial.id == 0L) "학사일정 추가" else "학사일정 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    title = title.trim(),
                    type = type,
                    startEpochDay = startValue ?: initial.startEpochDay,
                    endEpochDay = endValue ?: initial.endEpochDay,
                    memo = memo.trim()
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfField("제목", title, { title = it })
        DfLabel("종류")
        DfChipRow {
            SchoolEventType.values().forEach { t ->
                DayflowChip(label = t.label(), selected = type == t, onClick = { type = t })
            }
        }
        DfDateField("시작일", start, { start = it })
        DfDateField("종료일 (비우면 하루)", end, { end = it }, required = false)
        DfField("메모", memo, { memo = it }, singleLine = false)
    }
}

@Composable
private fun SubmissionDialog(initial: Submission, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (Submission) -> Unit) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var title by remember(initial) { mutableStateOf(initial.title) }
    var day by remember(initial) { mutableStateOf(dfDateText(initial.submittedEpochDay)) }
    var description by remember(initial) { mutableStateOf(initial.description) }
    var tags by remember(initial) { mutableStateOf(initial.tags) }

    val dayValue = dfParseDate(day)
    val valid = title.isNotBlank() && dayValue != null

    DfFormDialog(
        title = if (initial.id == 0L) "제출물 추가" else "제출물 수정",
        confirmEnabled = valid,
        onConfirm = {
            onSave(
                initial.copy(
                    subjectId = subjectId,
                    title = title.trim(),
                    submittedEpochDay = dayValue ?: initial.submittedEpochDay,
                    description = description.trim(),
                    tags = tags.trim()
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId, { subjectId = it }, allowNone = true)
        DfField("제목", title, { title = it })
        DfDateField("제출일", day, { day = it })
        DfField("설명", description, { description = it }, singleLine = false)
        DfField("태그 (쉼표로 구분)", tags, { tags = it })
    }
}
