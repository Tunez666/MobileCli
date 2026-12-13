package com.tunez.lifetree.data.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tunez.lifetree.MainActivity
import com.tunez.lifetree.R
import com.tunez.lifetree.data.model.task.isOpen
import com.tunez.lifetree.data.sync.EntityKind
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.data.sync.SessionChanged
import com.tunez.lifetree.data.sync.task
import com.tunez.lifetree.data.model.task.taskDateRange
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object TaskReminders {
    private const val WORK = "lifetree-task-reminders"
    private const val CHANNEL = "lifetree_open_tasks"
    private const val NOTIFICATION_ID = 501

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                manager?.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    fun configure(context: Context, enabled: Boolean) {
        val work = WorkManager.getInstance(context)
        if (enabled) {
            work.enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TaskReminderWorker>(30, TimeUnit.MINUTES).build()
            )
        } else {
            work.cancelUniqueWork(WORK)
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    fun show(context: Context, title: String, message: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Напоминания о задачах", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val openApp = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_task_reminder)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
        )
    }
}

class TaskReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!TaskReminders.canNotify(applicationContext)) return Result.success()
        val runtime = OfflineRuntime.get(applicationContext)
        return try {
            val session = runtime.tokens.credentials() ?: return Result.success()
            if (!runtime.tokens.remindersEnabled(session.accountId)) return Result.success()
            val now = Calendar.getInstance()
            val slot = ReminderSlot.entries.lastOrNull { now.get(Calendar.HOUR_OF_DAY) >= it.hour }
                ?: return Result.success()
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = now.timeZone }.format(now.time)
            val openTasks = runtime.store.read(session.accountId) {
                val view = projection()
                view.list(EntityKind.Task).map { view.task(it) }.filter { it.isOpen() }
            }
            if (openTasks.isEmpty()) return Result.success()
            val today = openTasks.filter { taskDateRange(it)?.contains(day) == true }
            val title = if (slot == ReminderSlot.Morning && today.isNotEmpty()) "Задачи на сегодня" else slot.label
            val message = buildString {
                if (today.isNotEmpty()) append("На сегодня: ${today.size}. ")
                append("Открытых задач: ${openTasks.size}.")
                val examples = (today + openTasks).distinctBy { it.id }.take(3)
                    .joinToString(", ") { it.name.take(70) }
                if (examples.isNotBlank()) append("\n$examples")
            }
            runtime.withActiveSession(session) {
                if (TaskReminders.canNotify(applicationContext) &&
                    runtime.tokens.claimReminder(session.accountId, day, slot.name)
                ) {
                    TaskReminders.show(applicationContext, title, message)
                }
            }
            Result.success()
        } catch (_: SessionChanged) {
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }
}

private enum class ReminderSlot(val hour: Int, val label: String) {
    Morning(8, "Утреннее напоминание"),
    Afternoon(13, "Дневное напоминание"),
    Evening(19, "Вечернее напоминание")
}
