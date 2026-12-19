package com.dayflow.app

import android.app.*
import android.content.*
import kotlinx.coroutines.*
import java.time.ZoneId

private const val PREP = 0
private const val LEAVE = 1
private const val SNOOZE = 2

object Alarms {
    private fun pending(c: Context, id: Long, kind: Int, action: String = "fire") = PendingIntent.getBroadcast(
        c, (id * 10 + kind).toInt(),
        Intent(c, AlarmReceiver::class.java).setAction(action).putExtra("id", id).putExtra("kind", kind),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun set(c: Context, at: Long, pi: PendingIntent) {
        if (at <= System.currentTimeMillis()) return
        val am = c.getSystemService(AlarmManager::class.java)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun cancel(c: Context, id: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        listOf(PREP, LEAVE, SNOOZE).forEach { am.cancel(pending(c, id, it)) }
        c.getSystemService(NotificationManager::class.java).cancel(id.toInt())
    }

    fun schedule(c: Context, item: Item) {
        cancel(c, item.id)
        val t = item.leaveAt()?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: return
        if (item.done) return
        if (item.prep > 0) set(c, t - item.prep * 60_000L, pending(c, item.id, PREP))
        set(c, t, pending(c, item.id, LEAVE))
    }

    fun handle(c: Context, intent: Intent, item: Item) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val minutes = when (intent.action) { "snooze5" -> 5; "snooze10" -> 10; else -> 0 }
        if (minutes > 0) {
            nm.cancel(item.id.toInt())
            set(c, System.currentTimeMillis() + minutes * 60_000L, pending(c, item.id, SNOOZE))
            return
        }
        nm.createNotificationChannel(NotificationChannel("leave", "출발 알림", NotificationManager.IMPORTANCE_HIGH))
        fun action(label: String, name: String) =
            Notification.Action.Builder(null, label, pending(c, item.id, LEAVE, name)).build()
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = if (intent.getIntExtra("kind", LEAVE) == PREP) "준비를 시작해. ${item.prep}분 뒤 출발이야."
            else "아직 출발하지 않았다면 지금 출발해야 해."
        nm.notify(item.id.toInt(), Notification.Builder(c, "leave")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(item.title).setContentText(text).setContentIntent(open)
            .addAction(action("출발했어", "done"))
            .addAction(action("5분 뒤", "snooze5"))
            .addAction(action("10분 뒤", "snooze10"))
            .build())
    }
}

private fun BroadcastReceiver.background(block: suspend () -> Unit) {
    val result = goAsync()
    CoroutineScope(Dispatchers.IO).launch { try { block() } finally { result.finish() } }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) = background {
        val dao = Db.dao(c)
        val item = dao.get(intent.getLongExtra("id", 0)) ?: return@background
        if (intent.action == "done") { dao.save(item.copy(done = true)); Alarms.cancel(c, item.id) }
        else if (!item.done) Alarms.handle(c, intent, item)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) = background {
        Db.dao(c).open().forEach { Alarms.schedule(c, it) }
    }
}
