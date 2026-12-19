package com.dayflow.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

private val StudyTabs = listOf("타이머", "복습·오답", "통계")

@Composable
fun StudyScreen(repo: DayflowRepository) {
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        DfChipRow(
            modifier = Modifier.padding(horizontal = DayflowTokens.cardPad, vertical = DayflowTokens.sm)
        ) {
            StudyTabs.forEachIndexed { index, label ->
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
                0 -> TimerTab(repo)
                1 -> ReviewTab(repo)
                else -> StatsTab(repo)
            }
        }
    }
}

private fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

// ───────────────────────── 타이머 ─────────────────────────
// 시간은 벽시계(System.currentTimeMillis) 기준으로 누적하므로 탭을 이동해도 정확히 유지된다.

@Composable
private fun TimerTab(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val subjects by dfList(repo) { it.observeAllSubjects() }
    val sessions by dfList(repo) { it.observeAllStudySessions() }
    val today = remember { DayflowUseCases.todayEpochDay() }

    var pomodoro by rememberSaveable { mutableStateOf(false) }
    var focusGoalText by rememberSaveable { mutableStateOf("25") }
    var breakGoalText by rememberSaveable { mutableStateOf("5") }
    var phase by rememberSaveable { mutableStateOf(0) } // 0 = 집중, 1 = 휴식
    var focusAcc by rememberSaveable { mutableStateOf(0L) }
    var breakAcc by rememberSaveable { mutableStateOf(0L) }
    var cycleAcc by rememberSaveable { mutableStateOf(0L) }
    var runStart by rememberSaveable { mutableStateOf(0L) } // 0 = 정지
    var sessionStart by rememberSaveable { mutableStateOf(0L) }
    var subjectId by rememberSaveable { mutableStateOf(0L) }
    var title by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    val focusGoalMin = (focusGoalText.toIntOrNull() ?: 25).coerceIn(1, 240)
    val breakGoalMin = (breakGoalText.toIntOrNull() ?: 5).coerceIn(1, 60)
    val running = runStart != 0L

    // 진행 중인 구간을 누적값에 반영한다.
    fun commit(at: Long) {
        if (runStart != 0L) {
            val delta = (at - runStart).coerceAtLeast(0L)
            if (phase == 0) focusAcc += delta else breakAcc += delta
            cycleAcc += delta
            runStart = at
        }
    }

    LaunchedEffect(running, pomodoro) {
        while (runStart != 0L) {
            now = System.currentTimeMillis()
            if (pomodoro) {
                val target = (if (phase == 0) focusGoalMin else breakGoalMin) * 60_000L
                if (cycleAcc + (now - runStart) >= target) {
                    commit(now)
                    cycleAcc = 0L
                    phase = 1 - phase
                }
            }
            delay(250)
        }
    }

    val delta = if (running) (now - runStart).coerceAtLeast(0L) else 0L
    val liveFocusMs = focusAcc + if (running && phase == 0) delta else 0L
    val liveBreakMs = breakAcc + if (running && phase == 1) delta else 0L
    val targetMs = (if (phase == 0) focusGoalMin else breakGoalMin) * 60_000L
    val displaySeconds = if (pomodoro) {
        ((targetMs - (cycleAcc + delta)).coerceAtLeast(0L) + 999L) / 1000L
    } else {
        (if (phase == 0) liveFocusMs else liveBreakMs) / 1000L
    }

    val savedToday = sessions.filter { it.epochDay == today }.sumOf { it.durationMinutes }
    val liveToday = savedToday + (liveFocusMs / 60_000L).toInt()

    DayflowCard {
        Text(text = "오늘 누적 공부 시간", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        Text(
            text = DayflowUseCases.formatDuration(liveToday),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.primary
        )
    }

    DayflowCard {
        DfChipRow {
            DayflowChip("스톱워치", !pomodoro, {
                if (!running) { pomodoro = false; cycleAcc = 0L }
            })
            DayflowChip("포모도로", pomodoro, {
                if (!running) { pomodoro = true; cycleAcc = 0L }
            })
        }
        DfChipRow {
            DayflowChip("집중", phase == 0, {
                if (!running) { phase = 0; cycleAcc = 0L }
            })
            DayflowChip("휴식", phase == 1, {
                if (!running) { phase = 1; cycleAcc = 0L }
            })
        }
        Text(
            text = formatClock(displaySeconds),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.displayMedium,
            color = if (phase == 0) colors.textPrimary else colors.secondary
        )
        Text(
            text = (if (phase == 0) "집중 중" else "휴식 중") +
                " · 집중 ${DayflowUseCases.formatDuration((liveFocusMs / 60_000L).toInt())}" +
                " · 휴식 ${DayflowUseCases.formatDuration((liveBreakMs / 60_000L).toInt())}",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        if (pomodoro) {
            Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm)) {
                DfField("집중(분)", focusGoalText, { focusGoalText = it.filter { c -> c.isDigit() }.take(3) }, modifier = Modifier.weight(1f), numeric = true)
                DfField("휴식(분)", breakGoalText, { breakGoalText = it.filter { c -> c.isDigit() }.take(2) }, modifier = Modifier.weight(1f), numeric = true)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm), modifier = Modifier.fillMaxWidth()) {
            DayflowPrimaryButton(
                text = if (running) "일시정지" else if (focusAcc + breakAcc > 0L) "계속" else "시작",
                onClick = {
                    val t = System.currentTimeMillis()
                    if (running) {
                        commit(t)
                        runStart = 0L
                    } else {
                        if (sessionStart == 0L) sessionStart = t
                        runStart = t
                    }
                    now = t
                    message = ""
                },
                modifier = Modifier.weight(1f)
            )
            DayflowPrimaryButton(
                text = "초기화",
                onClick = {
                    runStart = 0L; focusAcc = 0L; breakAcc = 0L; cycleAcc = 0L
                    sessionStart = 0L; phase = 0; message = ""
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    DayflowCard {
        Text(text = "기록 저장", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("공부 내용 (선택)", title, { title = it })
        DayflowPrimaryButton(
            text = "세션 저장",
            onClick = {
                val t = System.currentTimeMillis()
                commit(t)
                runStart = 0L
                val focusMinutes = (focusAcc / 60_000L).toInt()
                val breakMinutes = (breakAcc / 60_000L).toInt()
                if (focusMinutes < 1) {
                    message = "집중 시간이 1분 이상이어야 저장할 수 있어요."
                } else {
                    val start = if (sessionStart != 0L) sessionStart else t - focusAcc - breakAcc
                    val session = StudySession(
                        subjectId = subjectId.takeIf { it != 0L },
                        title = title.trim(),
                        epochDay = today,
                        startMillis = start,
                        endMillis = maxOf(t, start),
                        durationMinutes = focusMinutes,
                        breakMinutes = breakMinutes,
                        isFocusMode = pomodoro
                    )
                    scope.launch { repo.upsertStudySession(session) }
                    focusAcc = 0L; breakAcc = 0L; cycleAcc = 0L; sessionStart = 0L; phase = 0
                    title = ""
                    message = "${DayflowUseCases.formatDuration(focusMinutes)} 기록을 저장했어요."
                }
                now = t
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (message.isNotBlank()) {
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }

    val todaySessions = sessions.filter { it.epochDay == today }.sortedByDescending { it.startMillis }
    DayflowSectionHeader(title = "오늘 기록")
    if (todaySessions.isEmpty()) {
        DayflowEmptyState(title = "아직 저장된 기록이 없어요", description = "타이머를 시작하고 세션을 저장하면 여기에 쌓여요.")
    }
    todaySessions.forEach { s ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.title.ifBlank { dfSubjectName(subjects, s.subjectId) },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${dfSubjectName(subjects, s.subjectId)} · 집중 ${DayflowUseCases.formatDuration(s.durationMinutes)}" +
                            if (s.breakMinutes > 0) " · 휴식 ${DayflowUseCases.formatDuration(s.breakMinutes)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                DfTextAction("삭제", { scope.launch { repo.deleteStudySession(s) } }, colors.error)
            }
        }
    }
}

// ───────────────────────── 복습 · 오답 ─────────────────────────

private fun ReviewStage.label(): String = when (this) {
    ReviewStage.DAY_1 -> "1일 후"
    ReviewStage.DAY_3 -> "3일 후"
    ReviewStage.DAY_7 -> "7일 후"
    ReviewStage.DAY_14 -> "14일 후"
}

@Composable
private fun ReviewTab(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val subjects by dfList(repo) { it.observeAllSubjects() }
    val reviews by dfList(repo) { it.observeAllReviewItems() }
    val mistakes by dfList(repo) { it.observeAllMistakes() }
    val today = remember { DayflowUseCases.todayEpochDay() }
    var reviewDialog by remember { mutableStateOf(false) }
    var mistakeDialog by remember { mutableStateOf<MistakeRecord?>(null) }

    fun createReviewSet(subjectId: Long, content: String, baseDay: Long) {
        val stages = ReviewStage.values()
        DayflowUseCases.nextReviewDates(baseDay).forEachIndexed { i, due ->
            scope.launch {
                repo.upsertReviewItem(
                    ReviewItem(
                        subjectId = subjectId,
                        content = content,
                        baseEpochDay = baseDay,
                        dueEpochDay = due,
                        stage = stages[i]
                    )
                )
            }
        }
    }

    // ── 복습 일정 ──
    DayflowSectionHeader(title = "복습 일정 (1·3·7·14일)", actionLabel = "추가", onAction = { reviewDialog = true })
    val pending = reviews.filter { !it.isCompleted }.sortedWith(compareBy({ it.dueEpochDay }, { it.stage.ordinal }))
    val done = reviews.filter { it.isCompleted }.sortedByDescending { it.completedEpochDay ?: 0L }
    if (reviews.isEmpty()) {
        DayflowEmptyState(
            title = "복습 일정이 없어요",
            description = "공부한 내용을 추가하면 1·3·7·14일 뒤 복습 날짜를 자동으로 만들어 드려요.",
            actionLabel = "복습 추가",
            onAction = { reviewDialog = true }
        )
    }
    pending.forEach { r ->
        val late = r.dueEpochDay < today
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = false,
                    onCheckedChange = {
                        scope.launch { repo.upsertReviewItem(r.copy(isCompleted = true, completedEpochDay = today)) }
                    },
                    colors = dfCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = r.content.ifBlank { "(내용 없음)" }, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    Text(
                        text = "${dfSubjectName(subjects, r.subjectId)} · ${r.stage.label()} 복습 · ${DayflowUseCases.formatDate(r.dueEpochDay)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = DayflowUseCases.formatDDay(r.dueEpochDay, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (late) colors.error else colors.primary
                )
                DfTextAction("삭제", { scope.launch { repo.deleteReviewItem(r) } }, colors.error)
            }
        }
    }
    if (done.isNotEmpty()) {
        Text(text = "복습 완료 ${done.size}개", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        done.take(10).forEach { r ->
            DayflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = true,
                        onCheckedChange = {
                            scope.launch { repo.upsertReviewItem(r.copy(isCompleted = false, completedEpochDay = null)) }
                        },
                        colors = dfCheckboxColors()
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = r.content.ifBlank { "(내용 없음)" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textDecoration = TextDecoration.LineThrough
                        )
                        Text(
                            text = "${r.stage.label()} 복습 · ${dfSubjectName(subjects, r.subjectId)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    DfTextAction("삭제", { scope.launch { repo.deleteReviewItem(r) } }, colors.error)
                }
            }
        }
    }

    // ── 오답 노트 ──
    DayflowSectionHeader(title = "오답 노트", actionLabel = "추가", onAction = { mistakeDialog = MistakeRecord() })
    if (mistakes.isEmpty()) {
        DayflowEmptyState(
            title = "기록된 오답이 없어요",
            description = "틀린 문제를 기록하고 복습 일정까지 한 번에 만들 수 있어요.",
            actionLabel = "오답 추가",
            onAction = { mistakeDialog = MistakeRecord() }
        )
    }
    mistakes.sortedWith(compareBy({ it.isResolved }, { -it.id })).forEach { m ->
        DayflowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = m.isResolved,
                    onCheckedChange = { checked -> scope.launch { repo.upsertMistake(m.copy(isResolved = checked)) } },
                    colors = dfCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = m.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (m.isResolved) colors.textSecondary else colors.textPrimary,
                        textDecoration = if (m.isResolved) TextDecoration.LineThrough else null
                    )
                    Text(
                        text = dfSubjectName(subjects, m.subjectId) + if (m.isResolved) " · 해결됨" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            if (m.problemText.isNotBlank()) Text("문제: ${m.problemText}", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            if (m.myAnswer.isNotBlank()) Text("내 답: ${m.myAnswer}", style = MaterialTheme.typography.bodyMedium, color = colors.error)
            if (m.correctAnswer.isNotBlank()) Text("정답: ${m.correctAnswer}", style = MaterialTheme.typography.bodyMedium, color = colors.success)
            if (m.reason.isNotBlank()) Text("틀린 이유: ${m.reason}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            if (m.explanation.isNotBlank()) Text("해설: ${m.explanation}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DfTextAction("복습 만들기", {
                    createReviewSet(m.subjectId, m.title.ifBlank { "오답 복습" }, today)
                })
                DfTextAction("수정", { mistakeDialog = m })
                DfTextAction("삭제", { scope.launch { repo.deleteMistake(m) } }, colors.error)
            }
        }
    }

    if (reviewDialog) {
        ReviewDialog(
            subjects = subjects,
            today = today,
            onDismiss = { reviewDialog = false },
            onSave = { subjectId, content, base ->
                createReviewSet(subjectId, content, base)
                reviewDialog = false
            }
        )
    }
    mistakeDialog?.let { initial ->
        MistakeDialog(
            initial = initial,
            subjects = subjects,
            onDismiss = { mistakeDialog = null },
            onSave = { saved -> scope.launch { repo.upsertMistake(saved) }; mistakeDialog = null }
        )
    }
}

@Composable
private fun ReviewDialog(
    subjects: List<Subject>,
    today: Long,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, content: String, baseEpochDay: Long) -> Unit
) {
    var subjectId by remember { mutableStateOf(0L) }
    var content by remember { mutableStateOf("") }
    var base by remember { mutableStateOf(dfDateText(today)) }
    val baseValue = dfParseDate(base)
    val preview = baseValue?.let { b ->
        DayflowUseCases.nextReviewDates(b).joinToString(", ") { DayflowUseCases.formatDate(it) }
    }

    DfFormDialog(
        title = "복습 일정 추가",
        confirmEnabled = content.isNotBlank() && baseValue != null,
        confirmLabel = "만들기",
        onConfirm = { onSave(subjectId, content.trim(), baseValue ?: today) },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("공부한 내용", content, { content = it })
        DfDateField("공부한 날짜", base, { base = it })
        if (preview != null) DfLabel("복습 예정일: $preview")
    }
}

@Composable
private fun MistakeDialog(initial: MistakeRecord, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (MistakeRecord) -> Unit) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var title by remember(initial) { mutableStateOf(initial.title) }
    var problem by remember(initial) { mutableStateOf(initial.problemText) }
    var myAnswer by remember(initial) { mutableStateOf(initial.myAnswer) }
    var correct by remember(initial) { mutableStateOf(initial.correctAnswer) }
    var reason by remember(initial) { mutableStateOf(initial.reason) }
    var explanation by remember(initial) { mutableStateOf(initial.explanation) }

    DfFormDialog(
        title = if (initial.id == 0L) "오답 추가" else "오답 수정",
        confirmEnabled = title.isNotBlank(),
        onConfirm = {
            onSave(
                initial.copy(
                    subjectId = subjectId,
                    title = title.trim(),
                    problemText = problem.trim(),
                    myAnswer = myAnswer.trim(),
                    correctAnswer = correct.trim(),
                    reason = reason.trim(),
                    explanation = explanation.trim()
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfSubjectPicker(subjects, subjectId.takeIf { it != 0L }, { subjectId = it ?: 0L }, allowNone = true)
        DfField("제목", title, { title = it })
        DfField("문제", problem, { problem = it }, singleLine = false)
        DfField("내가 쓴 답", myAnswer, { myAnswer = it })
        DfField("정답", correct, { correct = it })
        DfField("틀린 이유", reason, { reason = it })
        DfField("해설", explanation, { explanation = it }, singleLine = false)
    }
}

// ───────────────────────── 통계 ─────────────────────────

private fun percentText(rate: Float): String = "${(rate * 100f).roundToInt()}%"

@Composable
private fun StatsTab(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val schedules by dfList(repo) { it.observeAllSchedules() }
    val todos by dfList(repo) { it.observeAllTodos() }
    val sessions by dfList(repo) { it.observeAllStudySessions() }
    val outings by dfList(repo) { it.observeAllOutings() }
    val subjects by dfList(repo) { it.observeAllSubjects() }
    val settings by remember(repo) { repo.settings }.collectAsState(initial = AppSettings())
    val today = remember { DayflowUseCases.todayEpochDay() }

    val stats = remember(schedules, todos, sessions, outings, today) {
        val now = LocalDate.ofEpochDay(today)
        val monthStart = now.withDayOfMonth(1).toEpochDay()
        val monthEnd = now.withDayOfMonth(now.lengthOfMonth()).toEpochDay()
        // 이번 달 일정(반복 일정 포함)을 펼쳐서 집계한다.
        val monthSchedules = DayflowUseCases.expandRecurringSchedules(schedules, monthStart, monthEnd)
        DayflowUseCases.computeStats(monthSchedules, todos, sessions, outings, today)
    }

    DayflowSectionHeader(title = "공부 시간")
    DayflowCard {
        Text(text = "오늘", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        Text(
            text = DayflowUseCases.formatDuration(stats.studyMinutesToday),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.primary
        )
        if (settings.dailyStudyGoalMinutes > 0) {
            val goalRate = (stats.studyMinutesToday.toFloat() / settings.dailyStudyGoalMinutes).coerceIn(0f, 1f)
            DfProgressBar((goalRate * 100).roundToInt())
            Text(
                text = "하루 목표 ${DayflowUseCases.formatDuration(settings.dailyStudyGoalMinutes)} 중 ${percentText(goalRate)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        MetricCard("이번 주", DayflowUseCases.formatDuration(stats.studyMinutesWeek), Modifier.weight(1f))
        MetricCard("이번 달", DayflowUseCases.formatDuration(stats.studyMinutesMonth), Modifier.weight(1f))
    }

    DayflowSectionHeader(title = "과목별 누적")
    if (stats.studyBySubject.isEmpty()) {
        DayflowEmptyState(title = "과목이 지정된 공부 기록이 없어요", description = "타이머에서 과목을 선택해 저장하면 과목별로 집계돼요.")
    } else {
        val max = stats.studyBySubject.values.maxOrNull() ?: 1
        DayflowCard {
            stats.studyBySubject.entries.sortedByDescending { it.value }.forEach { (id, minutes) ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(dfSubjectName(subjects, id), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                    Text(DayflowUseCases.formatDuration(minutes), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
                DfProgressBar(((minutes.toFloat() / max) * 100).roundToInt())
            }
        }
    }

    DayflowSectionHeader(title = "이번 달 일정")
    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        MetricCard("완료율", percentText(stats.scheduleCompletionRate), Modifier.weight(1f))
        MetricCard("완료 / 전체", "${stats.scheduleDone} / ${stats.scheduleTotal}", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        MetricCard("취소된 일정", "${stats.scheduleCancelled}개", Modifier.weight(1f))
        MetricCard("평균 외출", DayflowUseCases.formatDuration(stats.avgOutingMinutes), Modifier.weight(1f))
    }

    DayflowSectionHeader(title = "할 일")
    Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        MetricCard("완료율", percentText(stats.todoCompletionRate), Modifier.weight(1f))
        MetricCard("남은 할 일", "${stats.todoPending}개", Modifier.weight(1f))
        MetricCard("기한 지남", "${stats.todoOverdue}개", Modifier.weight(1f), highlight = stats.todoOverdue > 0)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val colors = LocalDayflowColors.current
    DayflowCard(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = if (highlight) colors.error else colors.textPrimary
        )
    }
}
