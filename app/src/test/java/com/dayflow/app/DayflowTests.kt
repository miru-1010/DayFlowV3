package com.dayflow.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** DayflowUseCases 순수 로직 단위 테스트 (Android Context 불필요). */
class DayflowTests {

    // 2026-12-14 는 월요일 (ISO 1)
    private val monday: Long = LocalDate.of(2026, 12, 14).toEpochDay()

    private fun schedule(
        id: Long,
        day: Long = monday,
        start: Int = 540,
        end: Int = 600,
        title: String = "일정$id",
        rule: RepeatRule = RepeatRule.NONE,
        mask: Int = 0,
        repeatEnd: Long? = null,
        parentId: Long? = null,
        isException: Boolean = false,
        isCancelled: Boolean = false
    ) = Schedule(
        id = id,
        title = title,
        epochDay = day,
        startMinute = start,
        endMinute = end,
        repeatRule = rule,
        repeatDaysMask = mask,
        repeatEndEpochDay = repeatEnd,
        parentId = parentId,
        isException = isException,
        isCancelled = isCancelled
    )

    // ───────────── 1. 출발 시간 ─────────────

    @Test
    fun departureTime_subtractsTravelAndPrep() {
        val start = 10_000_000L
        assertEquals(start - 45 * 60_000L, DayflowUseCases.calculateDepartureTime(start, 30, 15))
    }

    @Test
    fun departureTime_ignoresNegativeInputs() {
        val start = 10_000_000L
        assertEquals(start - 10 * 60_000L, DayflowUseCases.calculateDepartureTime(start, -30, 10))
    }

    @Test
    fun departureMinute_subtractsAndNeverGoesBelowZero() {
        assertEquals(500, DayflowUseCases.calculateDepartureMinute(540, 30, 10))
        assertEquals(0, DayflowUseCases.calculateDepartureMinute(20, 30, 10))
    }

    // ───────────── 2. 반복 일정 ─────────────

    @Test
    fun expand_daily_coversEveryDayInRange() {
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, rule = RepeatRule.DAILY)), monday, monday + 6
        )
        assertEquals(7, result.size)
        assertEquals((monday..monday + 6).toList(), result.map { it.epochDay })
    }

    @Test
    fun expand_weekly_repeatsOnSameWeekday() {
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, rule = RepeatRule.WEEKLY)), monday, monday + 20
        )
        assertEquals(listOf(monday, monday + 7, monday + 14), result.map { it.epochDay })
    }

    @Test
    fun expand_customDays_usesBitmask_mondayAndWednesday() {
        // bit0 = 월, bit2 = 수
        val mask = (1 shl 0) or (1 shl 2)
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, rule = RepeatRule.CUSTOM_DAYS, mask = mask)), monday, monday + 6
        )
        assertEquals(listOf(monday, monday + 2), result.map { it.epochDay })
    }

    @Test
    fun expand_customDays_weekendBits() {
        // bit5 = 토, bit6 = 일
        val mask = (1 shl 5) or (1 shl 6)
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, rule = RepeatRule.CUSTOM_DAYS, mask = mask)), monday, monday + 6
        )
        assertEquals(listOf(monday + 5, monday + 6), result.map { it.epochDay })
    }

    @Test
    fun expand_respectsRepeatEnd() {
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, rule = RepeatRule.DAILY, repeatEnd = monday + 2)), monday, monday + 10
        )
        assertEquals(3, result.size)
    }

    @Test
    fun expand_exceptionReplacesParentOnThatDay() {
        val base = schedule(1, title = "정기 모임", rule = RepeatRule.WEEKLY)
        val exception = schedule(
            2, day = monday + 7, start = 780, end = 840, title = "변경된 모임",
            parentId = 1L, isException = true
        )
        val result = DayflowUseCases.expandRecurringSchedules(listOf(base, exception), monday, monday + 14)
        assertEquals(3, result.size)
        val onSecondWeek = result.filter { it.epochDay == monday + 7 }
        assertEquals(1, onSecondWeek.size)
        assertEquals("변경된 모임", onSecondWeek.first().title)
    }

    @Test
    fun expand_cancelledException_removesThatOccurrence() {
        val base = schedule(1, rule = RepeatRule.WEEKLY)
        val cancelled = schedule(
            2, day = monday + 7, parentId = 1L, isException = true, isCancelled = true
        )
        val result = DayflowUseCases.expandRecurringSchedules(listOf(base, cancelled), monday, monday + 14)
        assertEquals(listOf(monday, monday + 14), result.map { it.epochDay })
    }

    @Test
    fun expand_cancelledSingleSchedule_isExcluded() {
        val result = DayflowUseCases.expandRecurringSchedules(
            listOf(schedule(1, isCancelled = true), schedule(2)), monday, monday
        )
        assertEquals(listOf(2L), result.map { it.id })
    }

    @Test
    fun expand_emptyWhenRangeIsReversed() {
        val result = DayflowUseCases.expandRecurringSchedules(listOf(schedule(1)), monday + 5, monday)
        assertTrue(result.isEmpty())
    }

    // ───────────── 3. 충돌 감지 ─────────────

    @Test
    fun conflicts_detectsOverlappingSchedules() {
        val a = schedule(1, start = 540, end = 600)
        val b = schedule(2, start = 570, end = 630)
        val c = schedule(3, start = 700, end = 760)
        val result = DayflowUseCases.detectScheduleConflicts(listOf(a, b, c))
        assertEquals(1, result.size)
        assertEquals(1L, result[0].first.id)
        assertEquals(2L, result[0].second.id)
    }

    @Test
    fun conflicts_backToBackSchedulesDoNotConflict() {
        val a = schedule(1, start = 540, end = 600)
        val b = schedule(2, start = 600, end = 660)
        assertTrue(DayflowUseCases.detectScheduleConflicts(listOf(a, b)).isEmpty())
    }

    @Test
    fun conflicts_ignoresCancelledAndOtherDays() {
        val a = schedule(1, start = 540, end = 600)
        val cancelled = schedule(2, start = 560, end = 620, isCancelled = true)
        val nextDay = schedule(3, day = monday + 1, start = 560, end = 620)
        assertTrue(DayflowUseCases.detectScheduleConflicts(listOf(a, cancelled, nextDay)).isEmpty())
    }

    // ───────────── 4. D-Day / 복습 ─────────────

    @Test
    fun dday_calculateAndFormat() {
        assertEquals(3L, DayflowUseCases.calculateDDay(103L, 100L))
        assertEquals(0L, DayflowUseCases.calculateDDay(100L, 100L))
        assertEquals(-2L, DayflowUseCases.calculateDDay(98L, 100L))
        assertEquals("D-3", DayflowUseCases.formatDDay(103L, 100L))
        assertEquals("D-Day", DayflowUseCases.formatDDay(100L, 100L))
        assertEquals("D+2", DayflowUseCases.formatDDay(98L, 100L))
    }

    @Test
    fun nextReviewDates_are_1_3_7_14_daysLater() {
        assertEquals(listOf(101L, 103L, 107L, 114L), DayflowUseCases.nextReviewDates(100L))
    }

    // ───────────── 5. 학습 계획 ─────────────

    @Test
    fun studyPlan_scalesByDistanceToExam() {
        val today = monday
        val exams = listOf(Exam(id = 1, examEpochDay = today + 10))
        val plan = DayflowUseCases.distributeStudyPlan(exams, 120, today)

        // 시험 전날까지만 계획한다.
        assertEquals((today..today + 9).toList(), plan.keys.sorted())
        // 시험 8~10일 전: 가용 시간의 75%
        assertEquals(90, plan[today])
        assertEquals(90, plan[today + 2])
        // 시험 7일 전부터: 100%
        assertEquals(120, plan[today + 3])
        assertEquals(120, plan[today + 9])
    }

    @Test
    fun studyPlan_emptyWhenNoUpcomingExamOrNoTime() {
        val today = monday
        assertTrue(DayflowUseCases.distributeStudyPlan(emptyList(), 120, today).isEmpty())
        assertTrue(DayflowUseCases.distributeStudyPlan(listOf(Exam(id = 1, examEpochDay = today - 1)), 120, today).isEmpty())
        assertTrue(DayflowUseCases.distributeStudyPlan(listOf(Exam(id = 1, examEpochDay = today + 5)), 0, today).isEmpty())
    }

    // ───────────── 6. 천문 정보 ─────────────

    @Test
    fun astronomy_isAlwaysEstimated_andInValidRanges() {
        val info = DayflowUseCases.computeAstronomy(monday)
        assertTrue(info.isEstimated)
        assertEquals(monday, info.epochDay)
        assertTrue(info.sunriseMinute < info.sunsetMinute)
        assertTrue(info.moonIlluminationPercent in 0..100)
        assertTrue(info.moonAgeDays >= 0.0 && info.moonAgeDays < 29.6)
        assertEquals(1440, info.dayLengthMinutes + info.nightLengthMinutes)
    }

    @Test
    fun astronomy_knownNewMoonAndFullMoon() {
        // 2000-01-06 신월, 2000-01-21 보름 (기준 epoch 부근)
        val newMoon = DayflowUseCases.computeAstronomy(LocalDate.of(2000, 1, 6).toEpochDay())
        assertEquals("삭", newMoon.moonPhaseName)
        assertTrue(newMoon.moonIlluminationPercent <= 5)

        val fullMoon = DayflowUseCases.computeAstronomy(LocalDate.of(2000, 1, 21).toEpochDay())
        assertEquals("보름달", fullMoon.moonPhaseName)
        assertTrue(fullMoon.moonIlluminationPercent >= 95)
        assertTrue(fullMoon.isEstimated)
    }

    @Test
    fun astronomy_summerDaysAreLongerThanWinterDays() {
        val summer = DayflowUseCases.computeAstronomy(LocalDate.of(2026, 6, 21).toEpochDay())
        val winter = DayflowUseCases.computeAstronomy(LocalDate.of(2026, 12, 21).toEpochDay())
        assertTrue(summer.dayLengthMinutes > winter.dayLengthMinutes)
    }

    // ───────────── 7. 날씨 알림 ─────────────

    /** 아무 알림도 발생하지 않는 기준 날씨. */
    private fun calm() = WeatherSnapshot(
        tempC = 20.0, feelsLikeC = 20.0, minTempC = 15.0, maxTempC = 22.0,
        precipProb = 10, precipMm = 0.0, windMs = 2.0, pm10 = null, pm25 = null
    )

    @Test
    fun weather_calmDayHasNoAlerts() {
        assertTrue(DayflowUseCases.evaluateWeatherAlerts(calm()).isEmpty())
    }

    @Test
    fun weather_umbrella_onHighProbabilityOrAnyRain() {
        assertTrue(WeatherAlertType.UMBRELLA in DayflowUseCases.evaluateWeatherAlerts(calm().copy(precipProb = 60)))
        assertTrue(WeatherAlertType.UMBRELLA in DayflowUseCases.evaluateWeatherAlerts(calm().copy(precipMm = 0.5)))
    }

    @Test
    fun weather_coat_whenCool() {
        val alerts = DayflowUseCases.evaluateWeatherAlerts(calm().copy(tempC = 8.0, minTempC = 6.0, maxTempC = 12.0))
        assertTrue(WeatherAlertType.COAT in alerts)
        assertFalse(WeatherAlertType.COLD in alerts)
    }

    @Test
    fun weather_heat_whenVeryHot() {
        val alerts = DayflowUseCases.evaluateWeatherAlerts(calm().copy(tempC = 33.0, minTempC = 27.0, maxTempC = 35.0))
        assertTrue(WeatherAlertType.HEAT in alerts)
        assertFalse(WeatherAlertType.COAT in alerts)
    }

    @Test
    fun weather_cold_whenFreezing_alsoNeedsCoat() {
        val alerts = DayflowUseCases.evaluateWeatherAlerts(calm().copy(tempC = -3.0, minTempC = -6.0, maxTempC = 1.0))
        assertTrue(WeatherAlertType.COLD in alerts)
        assertTrue(WeatherAlertType.COAT in alerts)
    }

    @Test
    fun weather_wind_whenStrong() {
        assertTrue(WeatherAlertType.WIND in DayflowUseCases.evaluateWeatherAlerts(calm().copy(windMs = 9.0)))
        assertFalse(WeatherAlertType.WIND in DayflowUseCases.evaluateWeatherAlerts(calm().copy(windMs = 7.9)))
    }

    @Test
    fun weather_dust_fromPm10OrPm25() {
        assertTrue(WeatherAlertType.DUST in DayflowUseCases.evaluateWeatherAlerts(calm().copy(pm10 = 100)))
        assertTrue(WeatherAlertType.DUST in DayflowUseCases.evaluateWeatherAlerts(calm().copy(pm25 = 40)))
        assertFalse(WeatherAlertType.DUST in DayflowUseCases.evaluateWeatherAlerts(calm().copy(pm10 = 30, pm25 = 10)))
    }

    @Test
    fun weather_tempSwing_whenRangeIsWide() {
        val alerts = DayflowUseCases.evaluateWeatherAlerts(calm().copy(minTempC = 10.0, maxTempC = 22.0))
        assertTrue(WeatherAlertType.TEMP_SWING in alerts)
    }

    // ───────────── 8. 통합 검색 ─────────────

    private fun search(
        query: String,
        schedules: List<Schedule> = emptyList(),
        todos: List<Todo> = emptyList(),
        subjects: List<Subject> = emptyList(),
        homeworks: List<Homework> = emptyList(),
        performanceTasks: List<PerformanceTask> = emptyList(),
        exams: List<Exam> = emptyList(),
        timetable: List<TimetableEntry> = emptyList(),
        mistakes: List<MistakeRecord> = emptyList(),
        schoolEvents: List<SchoolEvent> = emptyList(),
        importantDates: List<ImportantDate> = emptyList(),
        submissions: List<Submission> = emptyList()
    ) = DayflowUseCases.searchAll(
        query, schedules, todos, subjects, homeworks, performanceTasks, exams,
        timetable, mistakes, schoolEvents, importantDates, submissions
    )

    @Test
    fun search_blankQueryReturnsNothing() {
        assertTrue(search("   ", schedules = listOf(schedule(1, title = "수학"))).isEmpty())
    }

    @Test
    fun search_findsAcrossCategoriesAndRoutesToTabs() {
        val results = search(
            "수학",
            schedules = listOf(schedule(1, title = "수학 학원")),
            todos = listOf(Todo(id = 2, title = "수학 문제집 풀기")),
            subjects = listOf(Subject(id = 3, name = "수학")),
            homeworks = listOf(Homework(id = 4, title = "수학 숙제")),
            exams = listOf(Exam(id = 5, title = "수학 중간고사", examEpochDay = monday)),
            mistakes = listOf(MistakeRecord(id = 6, title = "수학 오답")),
            submissions = listOf(Submission(id = 7, title = "수학 보고서"))
        )
        assertEquals(7, results.size)
        assertEquals(DayflowTab.PLANNER, results.first { it.category == "일정" }.targetTab)
        assertEquals(DayflowTab.TODO, results.first { it.category == "할 일" }.targetTab)
        assertEquals(DayflowTab.SCHOOL, results.first { it.category == "시험" }.targetTab)
        assertEquals(DayflowTab.STUDY, results.first { it.category == "오답" }.targetTab)
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L, 6L, 7L), results.map { it.id }.toSet())
    }

    @Test
    fun search_isCaseInsensitiveAndSkipsNonMatches() {
        val results = search(
            "english",
            subjects = listOf(Subject(id = 1, name = "English"), Subject(id = 2, name = "국어")),
            importantDates = listOf(ImportantDate(id = 3, title = "생일", epochDay = monday))
        )
        assertEquals(1, results.size)
        assertEquals("English", results.first().title)
    }

    @Test
    fun search_matchesTimetableBySubjectNameOrRoom() {
        val subjects = listOf(Subject(id = 1, name = "물리"))
        val entry = TimetableEntry(id = 9, dayOfWeek = 2, period = 3, subjectId = 1, room = "과학실")
        assertEquals(1, search("물리", subjects = subjects, timetable = listOf(entry)).count { it.category == "시간표" })
        assertEquals(1, search("과학실", subjects = subjects, timetable = listOf(entry)).count { it.category == "시간표" })
    }
}
