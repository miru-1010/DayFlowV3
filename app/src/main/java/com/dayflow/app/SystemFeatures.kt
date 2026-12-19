package com.dayflow.app

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

private val systemJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private fun notificationIdOf(reminderId: Long): Int = (reminderId % Int.MAX_VALUE).toInt()

/** 알림 종류별로 앱을 열 때 이동할 탭. */
private fun ReminderType.targetTab(): DayflowTab = when (this) {
    ReminderType.SCHEDULE_START, ReminderType.DEPARTURE, ReminderType.PREP -> DayflowTab.PLANNER
    ReminderType.TODO_DUE -> DayflowTab.TODO
    ReminderType.HOMEWORK_DUE, ReminderType.PERFORMANCE_TASK, ReminderType.EXAM -> DayflowTab.SCHOOL
    ReminderType.REVIEW -> DayflowTab.STUDY
    ReminderType.WEATHER_ALERT, ReminderType.BRIEFING_MORNING, ReminderType.BRIEFING_EVENING -> DayflowTab.HOME
}

private fun launchIntent(context: Context, tab: DayflowTab): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra("target_tab", tab.name)
        // PendingIntent 가 탭마다 구분되도록 data 를 달리한다. (extras 는 구분 기준이 아니다)
        data = Uri.parse("dayflow://tab/${tab.name}")
    }

// ═════════════════════════════════════════════════════════════
// 1. 알림 스케줄러 (WorkManager 기반 로컬 알림)
// ═════════════════════════════════════════════════════════════

object DayflowNotificationScheduler {

    const val CHANNEL_ID = "dayflow_reminders"
    const val ACTION_DONE = "com.dayflow.app.action.REMINDER_DONE"
    const val ACTION_SNOOZE = "com.dayflow.app.action.REMINDER_SNOOZE"

    internal const val EXTRA_ID = "reminder_id"
    internal const val EXTRA_TYPE = "reminder_type"
    internal const val EXTRA_TARGET_ID = "reminder_target_id"
    internal const val EXTRA_TITLE = "reminder_title"
    internal const val EXTRA_MESSAGE = "reminder_message"
    internal const val EXTRA_SNOOZE = "reminder_snooze"
    internal const val EXTRA_SOUND = "reminder_sound"
    internal const val EXTRA_VIBRATE = "reminder_vibrate"

    private const val WORK_TAG = "dayflow_reminder"
    private const val MIRROR_PREFS = "dayflow_scheduler"
    private const val MIRROR_KEY = "scheduled_reminders"

    private fun workName(id: Long) = "dayflow_reminder_$id"

    /** 알림 채널 생성 (여러 번 호출해도 안전). */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "DAYFLOW 알림", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "일정, 할 일, 과제, 시험, 브리핑 알림"
        }
        manager.createNotificationChannel(channel)
    }

    /** 알림 하나를 예약한다. 같은 ID 의 기존 예약은 교체된다. */
    fun schedule(context: Context, reminder: Reminder) {
        val app = context.applicationContext
        if (!reminder.isEnabled) {
            cancel(app, reminder.id)
            return
        }
        ensureChannel(app)
        val delay = (reminder.triggerMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val data = Data.Builder()
            .putLong(EXTRA_ID, reminder.id)
            .putString(EXTRA_TYPE, reminder.type.name)
            .putLong(EXTRA_TARGET_ID, reminder.targetId)
            .putString(EXTRA_TITLE, reminder.title)
            .putString(EXTRA_MESSAGE, reminder.message)
            .putInt(EXTRA_SNOOZE, reminder.snoozeMinutes)
            .putBoolean(EXTRA_SOUND, reminder.soundEnabled)
            .putBoolean(EXTRA_VIBRATE, reminder.vibrationEnabled)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag(WORK_TAG)
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork(workName(reminder.id), ExistingWorkPolicy.REPLACE, request)
        saveMirror(app, readMirror(app).filter { it.id != reminder.id } + reminder)
    }

    fun scheduleAll(context: Context, reminders: List<Reminder>) {
        reminders.forEach { schedule(context, it) }
    }

    fun cancel(context: Context, reminderId: Long) {
        val app = context.applicationContext
        WorkManager.getInstance(app).cancelUniqueWork(workName(reminderId))
        saveMirror(app, readMirror(app).filter { it.id != reminderId })
    }

    /** 예약된 알림과 표시 중인 알림을 모두 정리한다. */
    fun cancelAll(context: Context) {
        val app = context.applicationContext
        WorkManager.getInstance(app).cancelAllWorkByTag(WORK_TAG)
        saveMirror(app, emptyList())
        NotificationManagerCompat.from(app).cancelAll()
    }

    /**
     * 부팅 후 재등록. 예약 시점에 SharedPreferences 에 남겨 둔 목록에서
     * 아직 지나지 않은 알림만 다시 등록한다.
     */
    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val upcoming = readMirror(app).filter { it.isEnabled && it.triggerMillis >= now }
        saveMirror(app, emptyList())
        upcoming.forEach { schedule(app, it) }
    }

    internal fun notificationId(reminderId: Long): Int = notificationIdOf(reminderId)

    internal fun readReminder(intent: Intent): Reminder? {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0L) return null
        val type = runCatching { ReminderType.valueOf(intent.getStringExtra(EXTRA_TYPE).orEmpty()) }
            .getOrDefault(ReminderType.SCHEDULE_START)
        return Reminder(
            id = id,
            type = type,
            targetId = intent.getLongExtra(EXTRA_TARGET_ID, 0L),
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty(),
            snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE, 10),
            soundEnabled = intent.getBooleanExtra(EXTRA_SOUND, true),
            vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATE, true)
        )
    }

    internal fun putReminder(intent: Intent, r: Reminder): Intent = intent.apply {
        putExtra(EXTRA_ID, r.id)
        putExtra(EXTRA_TYPE, r.type.name)
        putExtra(EXTRA_TARGET_ID, r.targetId)
        putExtra(EXTRA_TITLE, r.title)
        putExtra(EXTRA_MESSAGE, r.message)
        putExtra(EXTRA_SNOOZE, r.snoozeMinutes)
        putExtra(EXTRA_SOUND, r.soundEnabled)
        putExtra(EXTRA_VIBRATE, r.vibrationEnabled)
    }

    private fun readMirror(context: Context): List<Reminder> {
        val raw = context.getSharedPreferences(MIRROR_PREFS, Context.MODE_PRIVATE).getString(MIRROR_KEY, null)
            ?: return emptyList()
        return runCatching { systemJson.decodeFromString(ListSerializer(Reminder.serializer()), raw) }
            .getOrDefault(emptyList())
    }

    private fun saveMirror(context: Context, list: List<Reminder>) {
        val raw = systemJson.encodeToString(ListSerializer(Reminder.serializer()), list)
        context.getSharedPreferences(MIRROR_PREFS, Context.MODE_PRIVATE).edit().putString(MIRROR_KEY, raw).apply()
    }
}

/** 예약 시각이 되면 알림을 띄우는 Worker. (WorkManager 특성상 시각이 몇 분 늦어질 수 있다.) */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val input = inputData
        val id = input.getLong(DayflowNotificationScheduler.EXTRA_ID, 0L)
        val type = runCatching {
            ReminderType.valueOf(input.getString(DayflowNotificationScheduler.EXTRA_TYPE).orEmpty())
        }.getOrDefault(ReminderType.SCHEDULE_START)
        val reminder = Reminder(
            id = id,
            type = type,
            targetId = input.getLong(DayflowNotificationScheduler.EXTRA_TARGET_ID, 0L),
            title = input.getString(DayflowNotificationScheduler.EXTRA_TITLE).orEmpty(),
            message = input.getString(DayflowNotificationScheduler.EXTRA_MESSAGE).orEmpty(),
            snoozeMinutes = input.getInt(DayflowNotificationScheduler.EXTRA_SNOOZE, 10),
            soundEnabled = input.getBoolean(DayflowNotificationScheduler.EXTRA_SOUND, true),
            vibrationEnabled = input.getBoolean(DayflowNotificationScheduler.EXTRA_VIBRATE, true)
        )

        DayflowNotificationScheduler.ensureChannel(ctx)
        val manager = NotificationManagerCompat.from(ctx)
        if (!manager.areNotificationsEnabled()) return Result.success()

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val openIntent = PendingIntent.getActivity(
            ctx, notificationIdOf(id), launchIntent(ctx, type.targetTab()), flags
        )
        val doneIntent = PendingIntent.getBroadcast(
            ctx, notificationIdOf(id) * 10 + 1,
            DayflowNotificationScheduler.putReminder(
                Intent(ctx, ReminderActionReceiver::class.java).setAction(DayflowNotificationScheduler.ACTION_DONE),
                reminder
            ),
            flags
        )
        val snoozeIntent = PendingIntent.getBroadcast(
            ctx, notificationIdOf(id) * 10 + 2,
            DayflowNotificationScheduler.putReminder(
                Intent(ctx, ReminderActionReceiver::class.java).setAction(DayflowNotificationScheduler.ACTION_SNOOZE),
                reminder
            ),
            flags
        )

        var defaults = 0
        if (reminder.soundEnabled) defaults = defaults or NotificationCompat.DEFAULT_SOUND
        if (reminder.vibrationEnabled) defaults = defaults or NotificationCompat.DEFAULT_VIBRATE

        val builder = NotificationCompat.Builder(ctx, DayflowNotificationScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(reminder.title.ifBlank { "DAYFLOW" })
            .setContentText(reminder.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(defaults)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "완료", doneIntent)
            .addAction(0, "${reminder.snoozeMinutes}분 후", snoozeIntent)

        manager.notify(notificationIdOf(id), builder.build())
        return Result.success()
    }
}

// ═════════════════════════════════════════════════════════════
// 2. 브로드캐스트 리시버
// ═════════════════════════════════════════════════════════════

/** 부팅(또는 앱 업데이트) 후 알림 예약을 다시 등록한다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                DayflowNotificationScheduler.ensureChannel(context)
                DayflowNotificationScheduler.rescheduleAll(context)
            }
        }
    }
}

/**
 * 알림의 [완료] / [스누즈] 버튼 처리.
 * - 완료: 알림을 닫고 이 알림의 남은 예약을 정리한다.
 * - 스누즈: 알림을 닫고 snoozeMinutes 뒤로 다시 예약한다.
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminder = DayflowNotificationScheduler.readReminder(intent) ?: return
        val manager = NotificationManagerCompat.from(context)
        when (intent.action) {
            DayflowNotificationScheduler.ACTION_DONE -> {
                manager.cancel(DayflowNotificationScheduler.notificationId(reminder.id))
                DayflowNotificationScheduler.cancel(context, reminder.id)
            }
            DayflowNotificationScheduler.ACTION_SNOOZE -> {
                manager.cancel(DayflowNotificationScheduler.notificationId(reminder.id))
                val minutes = reminder.snoozeMinutes.coerceAtLeast(1)
                DayflowNotificationScheduler.schedule(
                    context,
                    reminder.copy(
                        triggerMillis = System.currentTimeMillis() + minutes * 60_000L,
                        isEnabled = true
                    )
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════
// 3. Glance 위젯
// ═════════════════════════════════════════════════════════════

@Serializable
private data class WidgetSchedule(val epochDay: Long = 0L, val startMinute: Int = 0, val title: String = "")

@Serializable
private data class WidgetTodo(val title: String = "", val dueEpochDay: Long? = null)

@Serializable
private data class WidgetPayload(
    val schedules: List<WidgetSchedule> = emptyList(),
    val todos: List<WidgetTodo> = emptyList()
)

/** 위젯이 읽는 요약 데이터. 앱이 데이터를 바꿀 때 [publish] 로 갱신한다. */
object DayflowWidgetSync {
    private const val PREFS = "dayflow_widget"
    private const val KEY = "payload"

    suspend fun publish(context: Context, schedules: List<Schedule>, todos: List<Todo>) {
        val app = context.applicationContext
        val today = DayflowUseCases.todayEpochDay()
        val upcoming = DayflowUseCases.expandRecurringSchedules(schedules, today, today + 7)
            .filter { !it.isCancelled && !it.isCompleted }
            .take(12)
            .map { WidgetSchedule(it.epochDay, it.startMinute, it.title) }
        val openTodos = todos
            .filter { !it.isArchived && it.status != TodoStatus.DONE }
            .sortedWith(compareBy({ it.dueEpochDay ?: Long.MAX_VALUE }, { it.id }))
            .take(5)
            .map { WidgetTodo(it.title, it.dueEpochDay) }
        val raw = systemJson.encodeToString(WidgetPayload.serializer(), WidgetPayload(upcoming, openTodos))
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, raw).apply()
        DayflowGlanceWidget().updateAll(app)
    }

    internal fun read(context: Context): Pair<List<Pair<Long, Pair<Int, String>>>, List<Pair<String, Long?>>> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        val payload = raw?.let {
            runCatching { systemJson.decodeFromString(WidgetPayload.serializer(), it) }.getOrNull()
        } ?: WidgetPayload()
        return payload.schedules.map { it.epochDay to (it.startMinute to it.title) } to
            payload.todos.map { it.title to it.dueEpochDay }
    }
}

/**
 * 앱이 열려 있는 동안 일정/할 일 변경을 위젯 요약에 반영한다.
 * DayflowAppShell 안에서 한 번 호출하면 된다: `WidgetSyncEffect(repo)`
 */
@Composable
fun WidgetSyncEffect(repo: DayflowRepository) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(repo) {
        combine(repo.observeAllSchedules(), repo.observeAllTodos()) { s, t -> s to t }
            .collectLatest { (schedules, todos) ->
                delay(800)
                runCatching { DayflowWidgetSync.publish(context, schedules, todos) }
            }
    }
}

class DayflowGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val (schedules, todos) = DayflowWidgetSync.read(context)
        provideContent {
            val now = LocalDateTime.now()
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()
            val nowMinute = now.hour * 60 + now.minute

            val nextSchedule = schedules
                .filter { (day, info) -> day > todayEpoch || (day == todayEpoch && info.first >= nowMinute) }
                .minWithOrNull(compareBy({ it.first }, { it.second.first }))
            val nextTodo = todos.firstOrNull()

            val textPrimary = ColorProvider(day = LightDayflowColors.textPrimary, night = DarkDayflowColors.textPrimary)
            val textSecondary = ColorProvider(day = LightDayflowColors.textSecondary, night = DarkDayflowColors.textSecondary)
            val accent = ColorProvider(day = LightDayflowColors.primary, night = DarkDayflowColors.primary)
            val surface = ColorProvider(day = LightDayflowColors.surface, night = DarkDayflowColors.surface)

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(surface)
                    .cornerRadius(DayflowTokens.card)
                    .padding(DayflowTokens.md)
                    .clickable(actionStartActivity(launchIntent(context, DayflowTab.HOME)))
            ) {
                Text(
                    text = DayflowUseCases.formatDate(todayEpoch),
                    style = TextStyle(color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = GlanceModifier.height(DayflowTokens.sm))

                Text(text = "다음 일정", style = TextStyle(color = textSecondary, fontSize = 11.sp))
                Text(
                    text = if (nextSchedule == null) {
                        "예정된 일정이 없어요"
                    } else {
                        val (day, info) = nextSchedule
                        val prefix = if (day == todayEpoch) "" else "${DayflowUseCases.formatDDay(day, todayEpoch)} "
                        "$prefix${DayflowUseCases.formatMinute(info.first)} ${info.second.ifBlank { "(제목 없음)" }}"
                    },
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity(launchIntent(context, DayflowTab.PLANNER))),
                    style = TextStyle(color = textPrimary, fontSize = 14.sp),
                    maxLines = 2
                )
                Spacer(modifier = GlanceModifier.height(DayflowTokens.sm))

                Text(text = "할 일", style = TextStyle(color = textSecondary, fontSize = 11.sp))
                Text(
                    text = if (nextTodo == null) {
                        "남은 할 일이 없어요"
                    } else {
                        val due = nextTodo.second?.let { " (${DayflowUseCases.formatDDay(it, todayEpoch)})" }.orEmpty()
                        nextTodo.first.ifBlank { "(제목 없음)" } + due
                    },
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity(launchIntent(context, DayflowTab.TODO))),
                    style = TextStyle(color = textPrimary, fontSize = 14.sp),
                    maxLines = 2
                )
            }
        }
    }
}

class DayflowGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayflowGlanceWidget()
}
