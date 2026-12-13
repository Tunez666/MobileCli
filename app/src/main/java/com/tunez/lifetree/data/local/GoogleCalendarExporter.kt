package com.tunez.lifetree.data.local

import android.Manifest
import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import com.tunez.lifetree.data.model.task.CreateTaskResponse
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GoogleCalendar(val id: Long, val name: String, val account: String)

class GoogleCalendarExporter(context: Context) {
    private val app = context.applicationContext

    fun hasPermissions(): Boolean = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }

    suspend fun calendars(): List<GoogleCalendar> = withContext(Dispatchers.IO) {
        if (!hasPermissions()) return@withContext emptyList()
        val columns = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME)
        val selection = "${Calendars.ACCOUNT_TYPE} = ? AND ${Calendars.SYNC_EVENTS} = 1 AND ${Calendars.VISIBLE} = 1 AND " +
            "${Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        app.contentResolver.query(
            Calendars.CONTENT_URI, columns, selection,
            arrayOf("com.google", Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            Calendars.CALENDAR_DISPLAY_NAME
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(GoogleCalendar(cursor.getLong(0), cursor.getString(1), cursor.getString(2)))
            }
        }.orEmpty()
    }

    private fun requestGoogleSync(calendar: GoogleCalendar) {
        try {
            ContentResolver.requestSync(
                Account(calendar.account, "com.google"),
                CalendarContract.AUTHORITY,
                Bundle().apply { putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true) }
            )
        } catch (_: SecurityException) {
            // The account's normal sync can still pick up the locally saved event.
        } catch (_: IllegalArgumentException) {
            // Some devices do not expose this account to the sync manager.
        }
    }

    suspend fun export(task: CreateTaskResponse, calendarId: Long): Uri? {
        return try {
            val calendar = calendars().find { it.id == calendarId } ?: return null
            withContext(Dispatchers.IO) {
                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val start = task.start_date?.take(10)?.let { parser.parse(it)?.time }
                val due = task.due_date?.take(10)?.let { parser.parse(it)?.time }
                val first = start ?: due ?: return@withContext null
                val last = due ?: first
                val values = ContentValues().apply {
                    put(Events.CALENDAR_ID, calendarId)
                    put(Events.TITLE, task.name)
                    put(Events.DESCRIPTION, task.description)
                    put(Events.ALL_DAY, 1)
                    put(Events.DTSTART, minOf(first, last))
                    put(Events.DTEND, maxOf(first, last) + 86_400_000L)
                    put(Events.EVENT_TIMEZONE, "UTC")
                    put(Events.STATUS, Events.STATUS_CONFIRMED)
                }
                val event = app.contentResolver.insert(Events.CONTENT_URI, values)
                if (event != null) requestGoogleSync(calendar)
                event
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}
