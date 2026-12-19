package com.dayflow.app

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Room + DataStore를 감싸는 단일 데이터 접근 지점. */
class DayflowRepository(
    private val db: DayflowDatabase,
    private val prefs: DayflowPreferences
) {

    private val dao: DayflowDao = db.dao()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val settings: Flow<AppSettings> = prefs.settings
    val cachedWeather: Flow<WeatherSnapshot?> = prefs.cachedWeather

    suspend fun saveWeatherCache(snapshot: WeatherSnapshot) = prefs.saveWeatherCache(snapshot)

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) =
        prefs.updateSettings(transform)

    // ── 테이블별 관찰 / 저장 / 삭제 ──────────────────────────────

    fun observeAllSchedules(): Flow<List<Schedule>> = dao.observeAllSchedules()
    suspend fun upsertSchedule(item: Schedule): Long = dao.upsertSchedule(item)
    suspend fun deleteSchedule(item: Schedule) = dao.deleteSchedule(item)

    fun observeAllTodos(): Flow<List<Todo>> = dao.observeAllTodos()
    suspend fun upsertTodo(item: Todo): Long = dao.upsertTodo(item)
    suspend fun deleteTodo(item: Todo) = dao.deleteTodo(item)

    fun observeAllSubjects(): Flow<List<Subject>> = dao.observeAllSubjects()
    suspend fun upsertSubject(item: Subject): Long = dao.upsertSubject(item)
    suspend fun deleteSubject(item: Subject) = dao.deleteSubject(item)

    fun observeAllHomeworks(): Flow<List<Homework>> = dao.observeAllHomeworks()
    suspend fun upsertHomework(item: Homework): Long = dao.upsertHomework(item)
    suspend fun deleteHomework(item: Homework) = dao.deleteHomework(item)

    fun observeAllPerformanceTasks(): Flow<List<PerformanceTask>> = dao.observeAllPerformanceTasks()
    suspend fun upsertPerformanceTask(item: PerformanceTask): Long = dao.upsertPerformanceTask(item)
    suspend fun deletePerformanceTask(item: PerformanceTask) = dao.deletePerformanceTask(item)

    fun observeAllExams(): Flow<List<Exam>> = dao.observeAllExams()
    suspend fun upsertExam(item: Exam): Long = dao.upsertExam(item)
    suspend fun deleteExam(item: Exam) = dao.deleteExam(item)

    fun observeAllTimetable(): Flow<List<TimetableEntry>> = dao.observeAllTimetable()
    suspend fun upsertTimetableEntry(item: TimetableEntry): Long = dao.upsertTimetableEntry(item)
    suspend fun deleteTimetableEntry(item: TimetableEntry) = dao.deleteTimetableEntry(item)

    fun observeAllStudySessions(): Flow<List<StudySession>> = dao.observeAllStudySessions()
    suspend fun upsertStudySession(item: StudySession): Long = dao.upsertStudySession(item)
    suspend fun deleteStudySession(item: StudySession) = dao.deleteStudySession(item)

    fun observeAllReviewItems(): Flow<List<ReviewItem>> = dao.observeAllReviewItems()
    suspend fun upsertReviewItem(item: ReviewItem): Long = dao.upsertReviewItem(item)
    suspend fun deleteReviewItem(item: ReviewItem) = dao.deleteReviewItem(item)

    fun observeAllMistakes(): Flow<List<MistakeRecord>> = dao.observeAllMistakes()
    suspend fun upsertMistake(item: MistakeRecord): Long = dao.upsertMistake(item)
    suspend fun deleteMistake(item: MistakeRecord) = dao.deleteMistake(item)

    fun observeAllImportantDates(): Flow<List<ImportantDate>> = dao.observeAllImportantDates()
    suspend fun upsertImportantDate(item: ImportantDate): Long = dao.upsertImportantDate(item)
    suspend fun deleteImportantDate(item: ImportantDate) = dao.deleteImportantDate(item)

    fun observeAllPackingItems(): Flow<List<PackingItem>> = dao.observeAllPackingItems()
    suspend fun upsertPackingItem(item: PackingItem): Long = dao.upsertPackingItem(item)
    suspend fun deletePackingItem(item: PackingItem) = dao.deletePackingItem(item)

    fun observeAllSchoolEvents(): Flow<List<SchoolEvent>> = dao.observeAllSchoolEvents()
    suspend fun upsertSchoolEvent(item: SchoolEvent): Long = dao.upsertSchoolEvent(item)
    suspend fun deleteSchoolEvent(item: SchoolEvent) = dao.deleteSchoolEvent(item)

    fun observeAllSchoolNotices(): Flow<List<SchoolNotice>> = dao.observeAllSchoolNotices()
    suspend fun upsertSchoolNotice(item: SchoolNotice): Long = dao.upsertSchoolNotice(item)
    suspend fun deleteSchoolNotice(item: SchoolNotice) = dao.deleteSchoolNotice(item)

    fun observeAllMeals(): Flow<List<Meal>> = dao.observeAllMeals()
    suspend fun upsertMeal(item: Meal): Long = dao.upsertMeal(item)
    suspend fun deleteMeal(item: Meal) = dao.deleteMeal(item)

    fun observeAllSubmissions(): Flow<List<Submission>> = dao.observeAllSubmissions()
    suspend fun upsertSubmission(item: Submission): Long = dao.upsertSubmission(item)
    suspend fun deleteSubmission(item: Submission) = dao.deleteSubmission(item)

    fun observeAllReminders(): Flow<List<Reminder>> = dao.observeAllReminders()
    suspend fun upsertReminder(item: Reminder): Long = dao.upsertReminder(item)
    suspend fun deleteReminder(item: Reminder) = dao.deleteReminder(item)

    fun observeAllOutings(): Flow<List<OutingLog>> = dao.observeAllOutings()
    suspend fun upsertOuting(item: OutingLog): Long = dao.upsertOuting(item)
    suspend fun deleteOuting(item: OutingLog) = dao.deleteOuting(item)

    // ── 백업 / 복원 / 초기화 ─────────────────────────────────────

    /** 전체 데이터를 하나의 일관된 시점으로 읽어 JSON 문자열로 내보낸다. */
    suspend fun exportBackupJson(): String {
        val appSettings = prefs.settings.first()
        val payload = db.withTransaction {
            BackupPayload(
                version = BACKUP_VERSION,
                exportedAtMillis = System.currentTimeMillis(),
                schedules = dao.observeAllSchedules().first(),
                todos = dao.observeAllTodos().first(),
                subjects = dao.observeAllSubjects().first(),
                homeworks = dao.observeAllHomeworks().first(),
                performanceTasks = dao.observeAllPerformanceTasks().first(),
                exams = dao.observeAllExams().first(),
                timetable = dao.observeAllTimetable().first(),
                studySessions = dao.observeAllStudySessions().first(),
                reviewItems = dao.observeAllReviewItems().first(),
                mistakes = dao.observeAllMistakes().first(),
                importantDates = dao.observeAllImportantDates().first(),
                packingItems = dao.observeAllPackingItems().first(),
                schoolEvents = dao.observeAllSchoolEvents().first(),
                schoolNotices = dao.observeAllSchoolNotices().first(),
                meals = dao.observeAllMeals().first(),
                submissions = dao.observeAllSubmissions().first(),
                reminders = dao.observeAllReminders().first(),
                outings = dao.observeAllOutings().first(),
                settings = appSettings
            )
        }
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    /**
     * 백업 JSON을 가져온다.
     * 파싱과 유효성 검사를 모두 통과한 뒤에만 단일 트랜잭션으로 반영하므로,
     * 실패하면 기존 데이터는 그대로 유지된다.
     * replaceAll=false 이면 같은 ID의 행을 덮어쓰며 기존 설정은 바꾸지 않는다.
     */
    suspend fun importBackupJson(json: String, replaceAll: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val payload = this@DayflowRepository.json.decodeFromString(BackupPayload.serializer(), json)
                validate(payload)
                db.withTransaction {
                    if (replaceAll) deleteEverything()
                    applyPayload(payload)
                }
                if (replaceAll) prefs.updateSettings { payload.settings }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun resetAllData() {
        withContext(Dispatchers.IO) { db.clearAllTables() }
        prefs.clearAll()
    }

    // ── 내부 구현 ───────────────────────────────────────────────

    private suspend fun deleteEverything() {
        dao.deleteAllSchedules()
        dao.deleteAllTodos()
        dao.deleteAllSubjects()
        dao.deleteAllHomeworks()
        dao.deleteAllPerformanceTasks()
        dao.deleteAllExams()
        dao.deleteAllTimetable()
        dao.deleteAllStudySessions()
        dao.deleteAllReviewItems()
        dao.deleteAllMistakes()
        dao.deleteAllImportantDates()
        dao.deleteAllPackingItems()
        dao.deleteAllSchoolEvents()
        dao.deleteAllSchoolNotices()
        dao.deleteAllMeals()
        dao.deleteAllSubmissions()
        dao.deleteAllReminders()
        dao.deleteAllOutings()
    }

    private suspend fun applyPayload(payload: BackupPayload) {
        payload.schedules.forEach { dao.upsertSchedule(it) }
        payload.todos.forEach { dao.upsertTodo(it) }
        payload.subjects.forEach { dao.upsertSubject(it) }
        payload.homeworks.forEach { dao.upsertHomework(it) }
        payload.performanceTasks.forEach { dao.upsertPerformanceTask(it) }
        payload.exams.forEach { dao.upsertExam(it) }
        payload.timetable.forEach { dao.upsertTimetableEntry(it) }
        payload.studySessions.forEach { dao.upsertStudySession(it) }
        payload.reviewItems.forEach { dao.upsertReviewItem(it) }
        payload.mistakes.forEach { dao.upsertMistake(it) }
        payload.importantDates.forEach { dao.upsertImportantDate(it) }
        payload.packingItems.forEach { dao.upsertPackingItem(it) }
        payload.schoolEvents.forEach { dao.upsertSchoolEvent(it) }
        payload.schoolNotices.forEach { dao.upsertSchoolNotice(it) }
        payload.meals.forEach { dao.upsertMeal(it) }
        payload.submissions.forEach { dao.upsertSubmission(it) }
        payload.reminders.forEach { dao.upsertReminder(it) }
        payload.outings.forEach { dao.upsertOuting(it) }
    }

    private fun validate(p: BackupPayload) {
        require(p.version in 1..BACKUP_VERSION) { "지원하지 않는 백업 버전입니다: ${p.version}" }

        fun ids(name: String, list: List<Long>) {
            require(list.all { it >= 0L }) { "$name: 잘못된 ID가 있습니다." }
            require(list.toSet().size == list.size) { "$name: 중복된 ID가 있습니다." }
        }
        ids("schedules", p.schedules.map { it.id })
        ids("todos", p.todos.map { it.id })
        ids("subjects", p.subjects.map { it.id })
        ids("homeworks", p.homeworks.map { it.id })
        ids("performanceTasks", p.performanceTasks.map { it.id })
        ids("exams", p.exams.map { it.id })
        ids("timetable", p.timetable.map { it.id })
        ids("studySessions", p.studySessions.map { it.id })
        ids("reviewItems", p.reviewItems.map { it.id })
        ids("mistakes", p.mistakes.map { it.id })
        ids("importantDates", p.importantDates.map { it.id })
        ids("packingItems", p.packingItems.map { it.id })
        ids("schoolEvents", p.schoolEvents.map { it.id })
        ids("schoolNotices", p.schoolNotices.map { it.id })
        ids("meals", p.meals.map { it.id })
        ids("submissions", p.submissions.map { it.id })
        ids("reminders", p.reminders.map { it.id })
        ids("outings", p.outings.map { it.id })

        p.schedules.forEach { s ->
            require(s.startMinute in 0..1440 && s.endMinute in 0..1440) { "일정 시간 범위 오류: ${s.title}" }
            require(s.isAllDay || s.endMinute >= s.startMinute) { "일정 종료 시각이 시작보다 빠릅니다: ${s.title}" }
            require(s.travelMinutes >= 0 && s.prepMinutes >= 0) { "일정 이동/준비 시간 오류: ${s.title}" }
        }
        p.todos.forEach { t ->
            require(t.dueMinute.let { it == null || it in 0..1440 }) { "할 일 마감 시각 오류: ${t.title}" }
            require(t.estimatedMinutes >= 0) { "할 일 예상 시간 오류: ${t.title}" }
        }
        p.homeworks.forEach { h ->
            require(h.progressPercent in 0..100) { "숙제 진행률 오류: ${h.title}" }
            require(h.dueMinute in 0..1440) { "숙제 마감 시각 오류: ${h.title}" }
        }
        p.performanceTasks.forEach { t ->
            require(t.progressPercent in 0..100) { "수행평가 진행률 오류: ${t.title}" }
        }
        p.exams.forEach { e ->
            require(e.progressPercent in 0..100) { "시험 진행률 오류: ${e.title}" }
        }
        p.timetable.forEach { t ->
            require(t.dayOfWeek in 1..7) { "시간표 요일 오류" }
            require(t.startMinute in 0..1440 && t.endMinute in 0..1440) { "시간표 시간 범위 오류" }
        }
        p.studySessions.forEach { s ->
            require(s.durationMinutes >= 0 && s.breakMinutes >= 0) { "공부 기록 시간 오류: ${s.title}" }
            require(s.endMillis >= s.startMillis) { "공부 기록 종료 시각 오류: ${s.title}" }
        }
        p.schoolEvents.forEach { e ->
            require(e.endEpochDay >= e.startEpochDay) { "학사 일정 기간 오류: ${e.title}" }
        }
        p.reminders.forEach { r ->
            require(r.snoozeMinutes >= 0) { "알림 스누즈 시간 오류: ${r.title}" }
        }
        p.outings.forEach { o ->
            require(o.durationMinutes >= 0) { "외출 기록 시간 오류" }
        }

        val s = p.settings
        require(s.morningBriefingMinute in 0..1439 && s.eveningBriefingMinute in 0..1439) {
            "브리핑 시각 설정 오류"
        }
        require(s.weekStartDay in 1..7) { "주 시작 요일 설정 오류" }
        require(s.fontScale in 0.5f..3f) { "글꼴 크기 설정 오류" }
        require(s.dailyStudyGoalMinutes >= 0) { "공부 목표 설정 오류" }
    }

    private companion object {
        const val BACKUP_VERSION = 1
    }
}
