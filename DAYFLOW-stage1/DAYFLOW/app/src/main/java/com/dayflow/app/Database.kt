package com.dayflow.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

/** Enum ↔ String 변환기. 알 수 없는 값은 안전한 기본값으로 복원한다. */
class DayflowConverters {
    @TypeConverter fun fromTransportMode(v: TransportMode): String = v.name
    @TypeConverter fun toTransportMode(s: String): TransportMode =
        TransportMode.entries.firstOrNull { it.name == s } ?: TransportMode.NONE

    @TypeConverter fun fromPriority(v: Priority): String = v.name
    @TypeConverter fun toPriority(s: String): Priority =
        Priority.entries.firstOrNull { it.name == s } ?: Priority.MEDIUM

    @TypeConverter fun fromRepeatRule(v: RepeatRule): String = v.name
    @TypeConverter fun toRepeatRule(s: String): RepeatRule =
        RepeatRule.entries.firstOrNull { it.name == s } ?: RepeatRule.NONE

    @TypeConverter fun fromTodoStatus(v: TodoStatus): String = v.name
    @TypeConverter fun toTodoStatus(s: String): TodoStatus =
        TodoStatus.entries.firstOrNull { it.name == s } ?: TodoStatus.PENDING

    @TypeConverter fun fromSchoolEventType(v: SchoolEventType): String = v.name
    @TypeConverter fun toSchoolEventType(s: String): SchoolEventType =
        SchoolEventType.entries.firstOrNull { it.name == s } ?: SchoolEventType.CUSTOM

    @TypeConverter fun fromReviewStage(v: ReviewStage): String = v.name
    @TypeConverter fun toReviewStage(s: String): ReviewStage =
        ReviewStage.entries.firstOrNull { it.name == s } ?: ReviewStage.DAY_1

    @TypeConverter fun fromReminderType(v: ReminderType): String = v.name
    @TypeConverter fun toReminderType(s: String): ReminderType =
        ReminderType.entries.firstOrNull { it.name == s } ?: ReminderType.SCHEDULE_START
}

@Dao
interface DayflowDao {

    // ── Schedule ──
    @Query("SELECT * FROM schedules ORDER BY epochDay, startMinute, id")
    fun observeAllSchedules(): Flow<List<Schedule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(item: Schedule): Long

    @Delete
    suspend fun deleteSchedule(item: Schedule)

    @Query("DELETE FROM schedules")
    suspend fun deleteAllSchedules()

    // ── Todo ──
    @Query("SELECT * FROM todos ORDER BY id")
    fun observeAllTodos(): Flow<List<Todo>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTodo(item: Todo): Long

    @Delete
    suspend fun deleteTodo(item: Todo)

    @Query("DELETE FROM todos")
    suspend fun deleteAllTodos()

    // ── Subject ──
    @Query("SELECT * FROM subjects ORDER BY sortOrder, id")
    fun observeAllSubjects(): Flow<List<Subject>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(item: Subject): Long

    @Delete
    suspend fun deleteSubject(item: Subject)

    @Query("DELETE FROM subjects")
    suspend fun deleteAllSubjects()

    // ── Homework ──
    @Query("SELECT * FROM homeworks ORDER BY dueEpochDay, id")
    fun observeAllHomeworks(): Flow<List<Homework>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHomework(item: Homework): Long

    @Delete
    suspend fun deleteHomework(item: Homework)

    @Query("DELETE FROM homeworks")
    suspend fun deleteAllHomeworks()

    // ── PerformanceTask ──
    @Query("SELECT * FROM performance_tasks ORDER BY evalEpochDay, id")
    fun observeAllPerformanceTasks(): Flow<List<PerformanceTask>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPerformanceTask(item: PerformanceTask): Long

    @Delete
    suspend fun deletePerformanceTask(item: PerformanceTask)

    @Query("DELETE FROM performance_tasks")
    suspend fun deleteAllPerformanceTasks()

    // ── Exam ──
    @Query("SELECT * FROM exams ORDER BY examEpochDay, id")
    fun observeAllExams(): Flow<List<Exam>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExam(item: Exam): Long

    @Delete
    suspend fun deleteExam(item: Exam)

    @Query("DELETE FROM exams")
    suspend fun deleteAllExams()

    // ── TimetableEntry ──
    @Query("SELECT * FROM timetable_entries ORDER BY dayOfWeek, period, id")
    fun observeAllTimetable(): Flow<List<TimetableEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimetableEntry(item: TimetableEntry): Long

    @Delete
    suspend fun deleteTimetableEntry(item: TimetableEntry)

    @Query("DELETE FROM timetable_entries")
    suspend fun deleteAllTimetable()

    // ── StudySession ──
    @Query("SELECT * FROM study_sessions ORDER BY epochDay DESC, startMillis DESC")
    fun observeAllStudySessions(): Flow<List<StudySession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudySession(item: StudySession): Long

    @Delete
    suspend fun deleteStudySession(item: StudySession)

    @Query("DELETE FROM study_sessions")
    suspend fun deleteAllStudySessions()

    // ── ReviewItem ──
    @Query("SELECT * FROM review_items ORDER BY dueEpochDay, id")
    fun observeAllReviewItems(): Flow<List<ReviewItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReviewItem(item: ReviewItem): Long

    @Delete
    suspend fun deleteReviewItem(item: ReviewItem)

    @Query("DELETE FROM review_items")
    suspend fun deleteAllReviewItems()

    // ── MistakeRecord ──
    @Query("SELECT * FROM mistake_records ORDER BY id DESC")
    fun observeAllMistakes(): Flow<List<MistakeRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMistake(item: MistakeRecord): Long

    @Delete
    suspend fun deleteMistake(item: MistakeRecord)

    @Query("DELETE FROM mistake_records")
    suspend fun deleteAllMistakes()

    // ── ImportantDate ──
    @Query("SELECT * FROM important_dates ORDER BY epochDay, id")
    fun observeAllImportantDates(): Flow<List<ImportantDate>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportantDate(item: ImportantDate): Long

    @Delete
    suspend fun deleteImportantDate(item: ImportantDate)

    @Query("DELETE FROM important_dates")
    suspend fun deleteAllImportantDates()

    // ── PackingItem ──
    @Query("SELECT * FROM packing_items ORDER BY id")
    fun observeAllPackingItems(): Flow<List<PackingItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackingItem(item: PackingItem): Long

    @Delete
    suspend fun deletePackingItem(item: PackingItem)

    @Query("DELETE FROM packing_items")
    suspend fun deleteAllPackingItems()

    // ── SchoolEvent ──
    @Query("SELECT * FROM school_events ORDER BY startEpochDay, id")
    fun observeAllSchoolEvents(): Flow<List<SchoolEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchoolEvent(item: SchoolEvent): Long

    @Delete
    suspend fun deleteSchoolEvent(item: SchoolEvent)

    @Query("DELETE FROM school_events")
    suspend fun deleteAllSchoolEvents()

    // ── SchoolNotice ──
    @Query("SELECT * FROM school_notices ORDER BY writtenEpochDay DESC, id DESC")
    fun observeAllSchoolNotices(): Flow<List<SchoolNotice>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchoolNotice(item: SchoolNotice): Long

    @Delete
    suspend fun deleteSchoolNotice(item: SchoolNotice)

    @Query("DELETE FROM school_notices")
    suspend fun deleteAllSchoolNotices()

    // ── Meal ──
    @Query("SELECT * FROM meals ORDER BY epochDay, id")
    fun observeAllMeals(): Flow<List<Meal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeal(item: Meal): Long

    @Delete
    suspend fun deleteMeal(item: Meal)

    @Query("DELETE FROM meals")
    suspend fun deleteAllMeals()

    // ── Submission ──
    @Query("SELECT * FROM submissions ORDER BY submittedEpochDay DESC, id DESC")
    fun observeAllSubmissions(): Flow<List<Submission>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubmission(item: Submission): Long

    @Delete
    suspend fun deleteSubmission(item: Submission)

    @Query("DELETE FROM submissions")
    suspend fun deleteAllSubmissions()

    // ── Reminder ──
    @Query("SELECT * FROM reminders ORDER BY triggerMillis, id")
    fun observeAllReminders(): Flow<List<Reminder>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(item: Reminder): Long

    @Delete
    suspend fun deleteReminder(item: Reminder)

    @Query("DELETE FROM reminders")
    suspend fun deleteAllReminders()

    // ── OutingLog ──
    @Query("SELECT * FROM outing_logs ORDER BY leaveMillis DESC")
    fun observeAllOutings(): Flow<List<OutingLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOuting(item: OutingLog): Long

    @Delete
    suspend fun deleteOuting(item: OutingLog)

    @Query("DELETE FROM outing_logs")
    suspend fun deleteAllOutings()
}

@Database(
    entities = [
        Schedule::class,
        Todo::class,
        Subject::class,
        Homework::class,
        PerformanceTask::class,
        Exam::class,
        TimetableEntry::class,
        StudySession::class,
        ReviewItem::class,
        MistakeRecord::class,
        ImportantDate::class,
        PackingItem::class,
        SchoolEvent::class,
        SchoolNotice::class,
        Meal::class,
        Submission::class,
        Reminder::class,
        OutingLog::class
    ],
    version = DayflowDatabase.DB_VERSION,
    exportSchema = false
)
@TypeConverters(DayflowConverters::class)
abstract class DayflowDatabase : RoomDatabase() {

    abstract fun dao(): DayflowDao

    companion object {
        const val DB_NAME = "dayflow.db"

        /**
         * 스키마를 바꿀 때마다 1씩 올리고 Migration을 추가한다.
         * (사용자 데이터 보호를 위해 destructive migration은 사용하지 않는다.)
         */
        const val DB_VERSION = 1

        @Volatile
        private var instance: DayflowDatabase? = null

        fun getInstance(context: Context): DayflowDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayflowDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
