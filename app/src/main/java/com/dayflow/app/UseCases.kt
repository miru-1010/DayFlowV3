package com.dayflow.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * DAYFLOW 순수 계산 로직. Android Context 의존 없음 (단위 테스트 가능).
 * 요일: ISO 1=월 … 7=일, 비트마스크: bit0=월 … bit6=일.
 */
object DayflowUseCases {

    private const val MINUTE_MILLIS = 60_000L
    private const val MAX_EXPAND_DAYS = 3700L
    private const val SYNODIC_MONTH = 29.530588853
    private const val NEW_MOON_REF_EPOCH_DAY = 10962.76 // 2000-01-06 18:14 UTC

    // ───────────────────────── 출발 시간 ─────────────────────────

    fun calculateDepartureTime(startMillis: Long, travelMinutes: Int, prepMinutes: Int): Long =
        startMillis - (max(0, travelMinutes) + max(0, prepMinutes)) * MINUTE_MILLIS

    fun calculateDepartureMinute(startMinute: Int, travelMinutes: Int, prepMinutes: Int): Int =
        (startMinute - max(0, travelMinutes) - max(0, prepMinutes)).coerceAtLeast(0)

    // ───────────────────────── 반복 일정 ─────────────────────────

    fun expandRecurringSchedules(
        schedules: List<Schedule>,
        fromEpochDay: Long,
        toEpochDay: Long
    ): List<Schedule> {
        if (toEpochDay < fromEpochDay) return emptyList()

        // 예외 일정(취소 포함)은 같은 날짜의 부모 반복 일정을 대체한다.
        val suppressed = HashSet<Pair<Long, Long>>()
        for (s in schedules) {
            val parent = s.parentId
            if (s.isException && parent != null) suppressed.add(parent to s.epochDay)
        }

        val result = ArrayList<Schedule>()
        for (s in schedules) {
            if (s.isCancelled) continue
            if (s.isException || s.repeatRule == RepeatRule.NONE) {
                if (s.epochDay in fromEpochDay..toEpochDay) result.add(s)
                continue
            }
            val repeatEnd = s.repeatEndEpochDay ?: Long.MAX_VALUE
            val first = max(fromEpochDay, s.epochDay)
            val last = min(min(toEpochDay, repeatEnd), first + MAX_EXPAND_DAYS)
            var day = first
            while (day <= last) {
                if (matchesRule(s, day) && (s.id to day) !in suppressed) {
                    result.add(if (day == s.epochDay) s else s.copy(epochDay = day, isCompleted = false))
                }
                day++
            }
        }
        return result.sortedWith(compareBy({ it.epochDay }, { it.startMinute }, { it.id }))
    }

    private fun matchesRule(s: Schedule, day: Long): Boolean {
        val base = LocalDate.ofEpochDay(s.epochDay)
        val d = LocalDate.ofEpochDay(day)
        return when (s.repeatRule) {
            RepeatRule.NONE -> day == s.epochDay
            RepeatRule.DAILY -> true
            RepeatRule.WEEKLY -> d.dayOfWeek == base.dayOfWeek
            RepeatRule.MONTHLY -> d.dayOfMonth == min(base.dayOfMonth, d.lengthOfMonth())
            RepeatRule.YEARLY ->
                d.monthValue == base.monthValue && d.dayOfMonth == min(base.dayOfMonth, d.lengthOfMonth())
            RepeatRule.CUSTOM_DAYS -> {
                val mask = if (s.repeatDaysMask == 0) 1 shl (base.dayOfWeek.value - 1) else s.repeatDaysMask
                ((mask shr (d.dayOfWeek.value - 1)) and 1) == 1
            }
        }
    }

    // ───────────────────────── 충돌 감지 ─────────────────────────

    fun detectScheduleConflicts(schedules: List<Schedule>): List<Pair<Schedule, Schedule>> {
        val active = schedules.filter { !it.isCancelled }.sortedWith(compareBy({ it.epochDay }, { it.startMinute }))
        val conflicts = ArrayList<Pair<Schedule, Schedule>>()
        for (i in active.indices) {
            val a = active[i]
            val aEnd = effectiveEnd(a)
            for (j in i + 1 until active.size) {
                val b = active[j]
                if (b.epochDay != a.epochDay) break
                if (b.startMinute >= aEnd) break
                if (a.startMinute < effectiveEnd(b) && b.startMinute < aEnd) conflicts.add(a to b)
            }
        }
        return conflicts
    }

    private fun effectiveEnd(s: Schedule): Int = if (s.endMinute > s.startMinute) s.endMinute else s.startMinute + 1

    // ───────────────────────── D-Day / 복습 ─────────────────────────

    fun calculateDDay(targetEpochDay: Long, todayEpochDay: Long): Long = targetEpochDay - todayEpochDay

    fun formatDDay(targetEpochDay: Long, todayEpochDay: Long): String {
        val d = calculateDDay(targetEpochDay, todayEpochDay)
        return when {
            d > 0 -> "D-$d"
            d == 0L -> "D-Day"
            else -> "D+${-d}"
        }
    }

    fun nextReviewDates(baseEpochDay: Long): List<Long> =
        listOf(1L, 3L, 7L, 14L).map { baseEpochDay + it }

    // ───────────────────────── 학습 계획 ─────────────────────────

    /** 오늘부터 마지막 시험 전날까지 날짜별 공부 분량(분). 시험이 가까울수록 100% 가용 시간 사용. */
    fun distributeStudyPlan(exams: List<Exam>, dailyAvailableMinutes: Int, todayEpochDay: Long): Map<Long, Int> {
        val upcoming = exams.map { it.examEpochDay }.filter { it > todayEpochDay }
        if (upcoming.isEmpty() || dailyAvailableMinutes <= 0) return emptyMap()
        val lastExam = upcoming.max()
        val horizonEnd = min(lastExam - 1, todayEpochDay + 60)
        val plan = LinkedHashMap<Long, Int>()
        var day = todayEpochDay
        while (day <= horizonEnd) {
            val nearest = upcoming.filter { it > day }.minOrNull()
            if (nearest != null) {
                val distance = nearest - day
                val ratio = when {
                    distance <= 7 -> 1.0
                    distance <= 14 -> 0.75
                    else -> 0.5
                }
                val minutes = ((dailyAvailableMinutes * ratio) / 10.0).roundToInt() * 10
                if (minutes > 0) plan[day] = minutes
            }
            day++
        }
        return plan
    }

    // ───────────────────────── 천문 정보 (추정) ─────────────────────────

    /** 서울(37.57N, 126.98E) 기준 근사 계산. 항상 isEstimated = true. */
    fun computeAstronomy(epochDay: Long): AstronomyInfo {
        val date = LocalDate.ofEpochDay(epochDay)
        val n = date.dayOfYear
        val latRad = Math.toRadians(37.57)
        val decl = Math.toRadians(23.44) * sin(2 * PI * (284 + n) / 365.0)
        val cosOmega = (-tan(latRad) * tan(decl)).coerceIn(-1.0, 1.0)
        val omegaDeg = Math.toDegrees(acos(cosOmega))
        val daylightMinutes = 2 * omegaDeg / 15.0 * 60.0
        val b = 2 * PI * (n - 81) / 364.0
        val eot = 9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)
        val noon = 720.0 + (135.0 - 126.98) * 4.0 - eot
        val sunrise = (noon - daylightMinutes / 2).roundToInt().coerceIn(0, 1439)
        val sunset = (noon + daylightMinutes / 2).roundToInt().coerceIn(0, 1439)

        val age = (((epochDay + 0.5 - NEW_MOON_REF_EPOCH_DAY) % SYNODIC_MONTH) + SYNODIC_MONTH) % SYNODIC_MONTH
        val illumination = ((1 - cos(2 * PI * age / SYNODIC_MONTH)) / 2 * 100).roundToInt()
        val phaseName = when {
            age < 1.85 || age >= 27.68 -> "삭"
            age < 5.54 -> "초승달"
            age < 9.23 -> "상현달"
            age < 12.92 -> "차오르는 달"
            age < 16.61 -> "보름달"
            age < 20.30 -> "기우는 달"
            age < 23.99 -> "하현달"
            else -> "그믐달"
        }
        val dayLength = (sunset - sunrise).coerceAtLeast(0)
        return AstronomyInfo(
            epochDay = epochDay,
            moonPhaseName = phaseName,
            moonAgeDays = (age * 10).roundToInt() / 10.0,
            moonIlluminationPercent = illumination,
            sunriseMinute = sunrise,
            sunsetMinute = sunset,
            dayLengthMinutes = dayLength,
            nightLengthMinutes = 1440 - dayLength,
            isEstimated = true
        )
    }

    // ───────────────────────── 날씨 알림 ─────────────────────────

    fun evaluateWeatherAlerts(snapshot: WeatherSnapshot): List<WeatherAlertType> {
        val alerts = ArrayList<WeatherAlertType>()
        val temp = snapshot.tempC
        if (snapshot.precipProb >= 50 || snapshot.precipMm > 0.0) alerts.add(WeatherAlertType.UMBRELLA)
        if (temp <= 10.0) alerts.add(WeatherAlertType.COAT)
        if (temp >= 30.0) alerts.add(WeatherAlertType.HEAT)
        if (temp <= 0.0) alerts.add(WeatherAlertType.COLD)
        if (snapshot.windMs >= 8.0) alerts.add(WeatherAlertType.WIND)
        if ((snapshot.pm10 ?: 0) >= 80 || (snapshot.pm25 ?: 0) >= 35) alerts.add(WeatherAlertType.DUST)
        if (snapshot.maxTempC - snapshot.minTempC >= 10.0) alerts.add(WeatherAlertType.TEMP_SWING)
        return alerts
    }

    fun alertLabel(type: WeatherAlertType): String = when (type) {
        WeatherAlertType.UMBRELLA -> "우산 챙기기"
        WeatherAlertType.COAT -> "겉옷 필요"
        WeatherAlertType.HEAT -> "더위 주의"
        WeatherAlertType.COLD -> "한파 주의"
        WeatherAlertType.WIND -> "강풍 주의"
        WeatherAlertType.DUST -> "미세먼지 주의"
        WeatherAlertType.TEMP_SWING -> "일교차 큼"
    }

    // ───────────────────────── 브리핑 ─────────────────────────

    fun buildBriefingSummary(
        period: BriefingPeriod,
        weather: WeatherSnapshot?,
        schedules: List<Schedule>,
        todos: List<Todo>,
        homeworks: List<Homework>,
        packingItems: List<PackingItem>,
        studyMinutesToday: Int,
        exams: List<Exam>,
        todayEpochDay: Long
    ): String {
        val lines = ArrayList<String>()
        val todaySchedules = schedules
            .filter { it.epochDay == todayEpochDay && !it.isCancelled }
            .sortedBy { it.startMinute }
        val tomorrowSchedules = schedules.filter { it.epochDay == todayEpochDay + 1 && !it.isCancelled }
        val openTodos = todos.filter { !it.isArchived && it.status != TodoStatus.DONE }
        val dueTodos = openTodos.filter { val d = it.dueEpochDay; d != null && d <= todayEpochDay }
        val doneToday = todos.count { t ->
            val at = t.completedAtMillis
            at != null && Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() == todayEpochDay
        }
        val urgentHomeworks = homeworks.filter { !it.isCompleted && it.dueEpochDay in todayEpochDay..(todayEpochDay + 2) }
        val tomorrowHomeworks = homeworks.filter { !it.isCompleted && it.dueEpochDay == todayEpochDay + 1 }
        val unchecked = packingItems.filter { !it.isChecked }
        val nextExam = exams.filter { it.examEpochDay >= todayEpochDay }.minByOrNull { it.examEpochDay }

        fun weatherLine(): String? = weather?.let { w ->
            val alerts = evaluateWeatherAlerts(w).joinToString(", ") { alertLabel(it) }
            val base = "현재 ${w.tempC.roundToInt()}°C"
            if (alerts.isEmpty()) base else "$base · $alerts"
        }

        when (period) {
            BriefingPeriod.MORNING -> {
                lines.add("좋은 아침이에요! 오늘 하루를 준비해 볼까요?")
                weatherLine()?.let { lines.add("🌤 $it") }
                if (todaySchedules.isEmpty()) lines.add("📅 오늘은 등록된 일정이 없어요.")
                else {
                    val first = todaySchedules.first()
                    lines.add("📅 오늘 일정 ${todaySchedules.size}개 · 첫 일정 ${formatMinute(first.startMinute)} ${first.title}")
                }
                if (dueTodos.isNotEmpty()) lines.add("✅ 오늘까지 할 일 ${dueTodos.size}개")
                if (urgentHomeworks.isNotEmpty()) lines.add("📝 마감 임박 과제 ${urgentHomeworks.size}개")
                if (unchecked.isNotEmpty()) {
                    lines.add("🎒 준비물 ${unchecked.size}개 미확인: " + unchecked.take(4).joinToString(", ") { it.name })
                }
            }
            BriefingPeriod.EVENING -> {
                lines.add("오늘도 수고했어요. 하루를 정리해 볼까요?")
                lines.add("✅ 오늘 완료한 할 일 ${doneToday}개 · 남은 할 일 ${openTodos.size}개")
                lines.add("📖 오늘 공부 ${formatDuration(studyMinutesToday)}")
                if (tomorrowSchedules.isNotEmpty()) lines.add("📅 내일 일정 ${tomorrowSchedules.size}개")
                if (tomorrowHomeworks.isNotEmpty()) lines.add("📝 내일 마감 과제 ${tomorrowHomeworks.size}개")
                if (unchecked.isNotEmpty()) lines.add("🎒 내일 준비물 ${unchecked.size}개를 확인하세요.")
            }
        }
        nextExam?.let { lines.add("🎯 ${it.title} ${formatDDay(it.examEpochDay, todayEpochDay)}") }
        return lines.joinToString("\n")
    }

    // ───────────────────────── 통계 ─────────────────────────

    /** 비율(Rate)은 0f..1f 범위. 일정은 호출자가 원하는 기간으로 미리 펼쳐서 전달한다. */
    fun computeStats(
        schedules: List<Schedule>,
        todos: List<Todo>,
        sessions: List<StudySession>,
        outings: List<OutingLog>,
        todayEpochDay: Long
    ): DashboardStats {
        val today = LocalDate.ofEpochDay(todayEpochDay)
        val weekStart = todayEpochDay - (today.dayOfWeek.value - 1)
        val monthStart = today.withDayOfMonth(1).toEpochDay()
        val monthEnd = today.withDayOfMonth(today.lengthOfMonth()).toEpochDay()

        val activeSchedules = schedules.filter { !it.isCancelled }
        val scheduleDone = activeSchedules.count { it.isCompleted }

        val activeTodos = todos.filter { !it.isArchived }
        val todoDone = activeTodos.count { it.status == TodoStatus.DONE }
        val todoOverdue = activeTodos.count { t ->
            t.status != TodoStatus.DONE &&
                (t.status == TodoStatus.OVERDUE || (t.dueEpochDay?.let { it < todayEpochDay } ?: false))
        }
        val finishedOutings = outings.filter { it.durationMinutes > 0 }

        return DashboardStats(
            scheduleCompletionRate = if (activeSchedules.isEmpty()) 0f else scheduleDone.toFloat() / activeSchedules.size,
            scheduleTotal = activeSchedules.size,
            scheduleDone = scheduleDone,
            scheduleCancelled = schedules.count { it.isCancelled },
            todoCompletionRate = if (activeTodos.isEmpty()) 0f else todoDone.toFloat() / activeTodos.size,
            todoPending = activeTodos.count { it.status != TodoStatus.DONE },
            todoOverdue = todoOverdue,
            studyMinutesToday = sessions.filter { it.epochDay == todayEpochDay }.sumOf { it.durationMinutes },
            studyMinutesWeek = sessions.filter { it.epochDay in weekStart..(weekStart + 6) }.sumOf { it.durationMinutes },
            studyMinutesMonth = sessions.filter { it.epochDay in monthStart..monthEnd }.sumOf { it.durationMinutes },
            studyBySubject = sessions
                .filter { it.subjectId != null }
                .groupBy { it.subjectId ?: 0L }
                .mapValues { (_, list) -> list.sumOf { it.durationMinutes } },
            avgOutingMinutes = if (finishedOutings.isEmpty()) 0 else finishedOutings.sumOf { it.durationMinutes } / finishedOutings.size
        )
    }

    // ───────────────────────── 통합 검색 ─────────────────────────

    fun searchAll(
        query: String,
        schedules: List<Schedule>,
        todos: List<Todo>,
        subjects: List<Subject>,
        homeworks: List<Homework>,
        performanceTasks: List<PerformanceTask>,
        exams: List<Exam>,
        timetable: List<TimetableEntry>,
        mistakes: List<MistakeRecord>,
        schoolEvents: List<SchoolEvent>,
        importantDates: List<ImportantDate>,
        submissions: List<Submission>
    ): List<SearchResult> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        fun hit(vararg texts: String?): Boolean = texts.any { it != null && it.contains(q, ignoreCase = true) }

        val out = ArrayList<SearchResult>()
        fun add(id: Long, category: String, title: String, subtitle: String, tab: DayflowTab) {
            out.add(SearchResult(id = id, category = category, title = title, subtitle = subtitle, targetTab = tab))
        }
        schedules.filter { hit(it.title, it.location, it.memo) }.forEach {
            add(it.id, "일정", it.title, "${formatDate(it.epochDay)} ${formatMinute(it.startMinute)}", DayflowTab.PLANNER)
        }
        todos.filter { hit(it.title, it.memo) }.forEach {
            add(it.id, "할 일", it.title, it.dueEpochDay?.let { d -> formatDate(d) } ?: "기한 없음", DayflowTab.TODO)
        }
        subjects.filter { hit(it.name, it.teacher) }.forEach {
            add(it.id, "과목", it.name, it.teacher, DayflowTab.SCHOOL)
        }
        homeworks.filter { hit(it.title, it.content) }.forEach {
            add(it.id, "숙제", it.title, "마감 ${formatDate(it.dueEpochDay)}", DayflowTab.SCHOOL)
        }
        performanceTasks.filter { hit(it.title, it.prepContent) }.forEach {
            add(it.id, "수행평가", it.title, "평가일 ${formatDate(it.evalEpochDay)}", DayflowTab.SCHOOL)
        }
        exams.filter { hit(it.title, it.scopeText) }.forEach {
            add(it.id, "시험", it.title, formatDate(it.examEpochDay), DayflowTab.SCHOOL)
        }
        val subjectNames = subjects.associate { it.id to it.name }
        timetable.filter { hit(subjectNames[it.subjectId], it.room) }.forEach {
            add(it.id, "시간표", subjectNames[it.subjectId] ?: "시간표", "${weekdayShort(it.dayOfWeek)}요일 ${it.period}교시", DayflowTab.SCHOOL)
        }
        mistakes.filter { hit(it.title, it.problemText) }.forEach {
            add(it.id, "오답", it.title, subjectNames[it.subjectId] ?: "", DayflowTab.STUDY)
        }
        schoolEvents.filter { hit(it.title, it.memo) }.forEach {
            add(it.id, "학교 행사", it.title, formatDate(it.startEpochDay), DayflowTab.SCHOOL)
        }
        importantDates.filter { hit(it.title, it.memo) }.forEach {
            add(it.id, "중요한 날", it.title, formatDate(it.epochDay), DayflowTab.SCHOOL)
        }
        submissions.filter { hit(it.title, it.description, it.tags) }.forEach {
            add(it.id, "제출물", it.title, "제출 ${formatDate(it.submittedEpochDay)}", DayflowTab.SCHOOL)
        }
        return out
    }

    // ───────────────────────── 표시/파싱 보조 ─────────────────────────

    fun formatMinute(minuteOfDay: Int): String {
        val m = minuteOfDay.coerceIn(0, 1439)
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun formatDuration(minutes: Int): String = when {
        minutes <= 0 -> "0분"
        minutes < 60 -> "${minutes}분"
        minutes % 60 == 0 -> "${minutes / 60}시간"
        else -> "${minutes / 60}시간 ${minutes % 60}분"
    }

    /** isoDay: 1=월 … 7=일 */
    fun weekdayShort(isoDay: Int): String =
        java.time.DayOfWeek.of(isoDay.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, Locale.KOREAN)

    fun weekdayShortOf(epochDay: Long): String = weekdayShort(LocalDate.ofEpochDay(epochDay).dayOfWeek.value)

    fun formatDate(epochDay: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        return "${d.monthValue}월 ${d.dayOfMonth}일 (${weekdayShort(d.dayOfWeek.value)})"
    }

    /** "HH:mm" → 자정 기준 분. 잘못된 입력은 null. */
    fun parseMinute(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun todayEpochDay(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
}
