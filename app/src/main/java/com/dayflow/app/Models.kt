package com.dayflow.app

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

// ─────────────────────────────────────────────────────────────
// Enum 12종
// ─────────────────────────────────────────────────────────────

@Serializable
enum class DayflowTab(val label: String) {
    HOME("홈"),
    PLANNER("일정"),
    TODO("할 일"),
    SCHOOL("학교"),
    STUDY("기록"),
    SETTINGS("설정")
}

@Serializable
enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Serializable
enum class AccentPreset { SKY_BLUE, MINT, AMBER }

@Serializable
enum class Priority { LOW, MEDIUM, HIGH, URGENT }

@Serializable
enum class RepeatRule { NONE, DAILY, WEEKLY, MONTHLY, YEARLY, CUSTOM_DAYS }

@Serializable
enum class TodoStatus { PENDING, IN_PROGRESS, DONE, OVERDUE }

@Serializable
enum class TransportMode { WALK, BUS, SUBWAY, BIKE, CAR, NONE }

@Serializable
enum class SchoolEventType { OPENING, CLOSING, VACATION, EVENT, HOLIDAY, EXAM_PERIOD, CUSTOM }

@Serializable
enum class ReviewStage { DAY_1, DAY_3, DAY_7, DAY_14 }

@Serializable
enum class ReminderType {
    SCHEDULE_START,
    DEPARTURE,
    PREP,
    TODO_DUE,
    HOMEWORK_DUE,
    PERFORMANCE_TASK,
    EXAM,
    REVIEW,
    WEATHER_ALERT,
    BRIEFING_MORNING,
    BRIEFING_EVENING
}

@Serializable
enum class BriefingPeriod { MORNING, EVENING }

@Serializable
enum class WeatherAlertType { UMBRELLA, COAT, HEAT, COLD, WIND, DUST, TEMP_SWING }

// ─────────────────────────────────────────────────────────────
// 데이터 모델 (Room 엔티티 18종 + AppSettings)
// 날짜: epochDay(Long) / 시각: epochMillis(Long) 또는 minuteOfDay(Int)
// ─────────────────────────────────────────────────────────────

@Serializable
@Entity(tableName = "schedules", indices = [Index("epochDay")])
data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val description: String = "",
    val epochDay: Long = 0L,
    val startMinute: Int = 540,
    val endMinute: Int = 600,
    val isAllDay: Boolean = false,
    val location: String = "",
    val transportMode: TransportMode = TransportMode.NONE,
    val travelMinutes: Int = 0,
    val prepMinutes: Int = 0,
    val priority: Priority = Priority.MEDIUM,
    val category: String = "",
    val memo: String = "",
    val packingText: String = "",
    val repeatRule: RepeatRule = RepeatRule.NONE,
    /** CUSTOM_DAYS용 요일 비트마스크: bit0=월 … bit6=일 */
    val repeatDaysMask: Int = 0,
    val repeatEndEpochDay: Long? = null,
    /** 반복 일정의 예외/취소 행이 가리키는 원본 일정 ID */
    val parentId: Long? = null,
    val isException: Boolean = false,
    val isCancelled: Boolean = false,
    val isCompleted: Boolean = false,
    val reminderEnabled: Boolean = true
)

@Serializable
@Entity(tableName = "todos")
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val description: String = "",
    val dueEpochDay: Long? = null,
    val dueMinute: Int? = null,
    val priority: Priority = Priority.MEDIUM,
    val estimatedMinutes: Int = 0,
    val category: String = "",
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val status: TodoStatus = TodoStatus.PENDING,
    val memo: String = "",
    val isArchived: Boolean = false,
    val completedAtMillis: Long? = null
)

@Serializable
@Entity(tableName = "subjects")
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val colorHex: String = "#9BBEFF",
    val teacher: String = "",
    val room: String = "",
    val sortOrder: Int = 0
)

@Serializable
@Entity(tableName = "homeworks")
data class Homework(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long = 0L,
    val title: String = "",
    val content: String = "",
    val dueEpochDay: Long = 0L,
    val dueMinute: Int = 1439,
    val priority: Priority = Priority.MEDIUM,
    val estimatedMinutes: Int = 0,
    val progressPercent: Int = 0,
    val attachmentUri: String? = null,
    val memo: String = "",
    val isCompleted: Boolean = false
)

@Serializable
@Entity(tableName = "performance_tasks")
data class PerformanceTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long = 0L,
    val title: String = "",
    val evalEpochDay: Long = 0L,
    val dueEpochDay: Long? = null,
    val prepContent: String = "",
    val progressPercent: Int = 0,
    val statusText: String = "",
    val referenceUri: String? = null,
    val memo: String = ""
)

@Serializable
@Entity(tableName = "exams")
data class Exam(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long = 0L,
    val title: String = "",
    val examEpochDay: Long = 0L,
    val scopeText: String = "",
    val progressPercent: Int = 0,
    val statusText: String = "",
    val memo: String = ""
)

@Serializable
@Entity(tableName = "timetable_entries")
data class TimetableEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** ISO 기준 1=월 … 7=일 */
    val dayOfWeek: Int = 1,
    val period: Int = 1,
    val subjectId: Long = 0L,
    val room: String = "",
    val startMinute: Int = 540,
    val endMinute: Int = 590
)

@Serializable
@Entity(tableName = "study_sessions", indices = [Index("epochDay")])
data class StudySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long? = null,
    val title: String = "",
    val epochDay: Long = 0L,
    val startMillis: Long = 0L,
    val endMillis: Long = 0L,
    val durationMinutes: Int = 0,
    val breakMinutes: Int = 0,
    val isFocusMode: Boolean = false
)

@Serializable
@Entity(tableName = "review_items", indices = [Index("dueEpochDay")])
data class ReviewItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long = 0L,
    val content: String = "",
    val baseEpochDay: Long = 0L,
    val dueEpochDay: Long = 0L,
    val stage: ReviewStage = ReviewStage.DAY_1,
    val isCompleted: Boolean = false,
    val completedEpochDay: Long? = null,
    val memo: String = ""
)

@Serializable
@Entity(tableName = "mistake_records")
data class MistakeRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subjectId: Long = 0L,
    val title: String = "",
    val problemText: String = "",
    val myAnswer: String = "",
    val correctAnswer: String = "",
    val reason: String = "",
    val explanation: String = "",
    val photoUri: String? = null,
    val memo: String = "",
    val retryNeeded: Boolean = true,
    val isResolved: Boolean = false
)

@Serializable
@Entity(tableName = "important_dates")
data class ImportantDate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val epochDay: Long = 0L,
    val category: String = "",
    val memo: String = "",
    val isAnnual: Boolean = false
)

@Serializable
@Entity(tableName = "packing_items")
data class PackingItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val quantity: Int = 1,
    val scheduleId: Long? = null,
    val isRecurring: Boolean = false,
    val isChecked: Boolean = false,
    val templateName: String = "",
    val weatherLinked: Boolean = false
)

@Serializable
@Entity(tableName = "school_events")
data class SchoolEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val type: SchoolEventType = SchoolEventType.EVENT,
    val startEpochDay: Long = 0L,
    val endEpochDay: Long = 0L,
    val memo: String = ""
)

@Serializable
@Entity(tableName = "school_notices")
data class SchoolNotice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val content: String = "",
    val writtenEpochDay: Long = 0L,
    val relatedEpochDay: Long? = null,
    val attachmentUri: String? = null,
    val sourceUrl: String = "",
    val isRead: Boolean = false
)

@Serializable
@Entity(tableName = "meals", indices = [Index("epochDay")])
data class Meal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val epochDay: Long = 0L,
    val breakfast: String = "",
    val lunch: String = "",
    val dinner: String = "",
    val nutrition: String = "",
    val allergyInfo: String = "",
    val isManual: Boolean = true
)

@Serializable
@Entity(tableName = "submissions")
data class Submission(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val subjectId: Long? = null,
    val submittedEpochDay: Long = 0L,
    val fileUri: String? = null,
    val description: String = "",
    val tags: String = "",
    val isArchived: Boolean = false
)

@Serializable
@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: ReminderType = ReminderType.SCHEDULE_START,
    /** 대상(일정/할 일/과제 등)의 ID. 대상이 없으면 0 */
    val targetId: Long = 0L,
    val title: String = "",
    val message: String = "",
    val triggerMillis: Long = 0L,
    val isEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val snoozeMinutes: Int = 10
)

@Serializable
@Entity(tableName = "outing_logs")
data class OutingLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val leaveMillis: Long = 0L,
    val returnMillis: Long? = null,
    val durationMinutes: Int = 0,
    val wifiSsid: String = ""
)

/** DataStore에 저장되는 앱 설정 (Room 엔티티 아님). */
@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.SKY_BLUE,
    val fontScale: Float = 1.0f,
    val use24HourFormat: Boolean = true,
    /** ISO 기준 1=월 … 7=일 */
    val weekStartDay: Int = 1,
    val defaultLocation: String = "서울",
    val homeWifiSsid: String = "",
    val morningBriefingMinute: Int = 450,
    val eveningBriefingMinute: Int = 1290,
    val morningBriefingEnabled: Boolean = true,
    val eveningBriefingEnabled: Boolean = true,
    val dailyStudyGoalMinutes: Int = 120,
    val weatherAutoRefresh: Boolean = true,
    val notificationsEnabled: Boolean = true
)

// ─────────────────────────────────────────────────────────────
// 보조 모델 5종
// ─────────────────────────────────────────────────────────────

@Serializable
data class WeatherSnapshot(
    val location: String = "",
    val tempC: Double = 0.0,
    val feelsLikeC: Double = 0.0,
    val minTempC: Double = 0.0,
    val maxTempC: Double = 0.0,
    val precipProb: Int = 0,
    val precipMm: Double = 0.0,
    val humidity: Int = 0,
    val windMs: Double = 0.0,
    val pm10: Int? = null,
    val pm25: Int? = null,
    val conditionText: String = "",
    val updatedMillis: Long = 0L,
    val hourlyJson: String = "[]",
    val dailyJson: String = "[]"
)

@Serializable
data class AstronomyInfo(
    val epochDay: Long = 0L,
    val moonPhaseName: String = "",
    val moonAgeDays: Double = 0.0,
    val moonIlluminationPercent: Int = 0,
    val sunriseMinute: Int = 0,
    val sunsetMinute: Int = 0,
    val dayLengthMinutes: Int = 0,
    val nightLengthMinutes: Int = 0,
    /** 계산식 기반 추정값이면 true */
    val isEstimated: Boolean = true
)

@Serializable
data class SearchResult(
    val id: Long = 0L,
    val category: String = "",
    val title: String = "",
    val subtitle: String = "",
    val targetTab: DayflowTab = DayflowTab.HOME
)

@Serializable
data class DashboardStats(
    val scheduleCompletionRate: Float = 0f,
    val scheduleTotal: Int = 0,
    val scheduleDone: Int = 0,
    val scheduleCancelled: Int = 0,
    val todoCompletionRate: Float = 0f,
    val todoPending: Int = 0,
    val todoOverdue: Int = 0,
    val studyMinutesToday: Int = 0,
    val studyMinutesWeek: Int = 0,
    val studyMinutesMonth: Int = 0,
    /** subjectId → 누적 공부 분 */
    val studyBySubject: Map<Long, Int> = emptyMap(),
    val avgOutingMinutes: Int = 0
)

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAtMillis: Long = 0L,
    val schedules: List<Schedule> = emptyList(),
    val todos: List<Todo> = emptyList(),
    val subjects: List<Subject> = emptyList(),
    val homeworks: List<Homework> = emptyList(),
    val performanceTasks: List<PerformanceTask> = emptyList(),
    val exams: List<Exam> = emptyList(),
    val timetable: List<TimetableEntry> = emptyList(),
    val studySessions: List<StudySession> = emptyList(),
    val reviewItems: List<ReviewItem> = emptyList(),
    val mistakes: List<MistakeRecord> = emptyList(),
    val importantDates: List<ImportantDate> = emptyList(),
    val packingItems: List<PackingItem> = emptyList(),
    val schoolEvents: List<SchoolEvent> = emptyList(),
    val schoolNotices: List<SchoolNotice> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val submissions: List<Submission> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val outings: List<OutingLog> = emptyList(),
    val settings: AppSettings = AppSettings()
)
