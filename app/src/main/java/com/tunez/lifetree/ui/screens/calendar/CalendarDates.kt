package com.tunez.lifetree.ui.screens.calendar

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

private val utc = TimeZone.getTimeZone("UTC")
private val russian = Locale.forLanguageTag("ru")

internal fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Calendar.getInstance().time)

internal fun monthOf(day: String): String = day.take(7)

internal fun monthTitle(month: String): String =
    SimpleDateFormat("LLLL yyyy", russian).apply { timeZone = utc }
        .format(calendarForMonth(month).time).replaceFirstChar { it.titlecase(russian) }

internal fun dayTitle(day: String): String =
    SimpleDateFormat("d MMMM", russian).apply { timeZone = utc }.format(
        calendarForMonth(monthOf(day)).apply { set(Calendar.DAY_OF_MONTH, day.takeLast(2).toInt()) }.time
    )

internal fun moveMonth(month: String, delta: Int): String =
    SimpleDateFormat("yyyy-MM", Locale.ROOT).apply { timeZone = utc }
        .format(calendarForMonth(month).apply { add(Calendar.MONTH, delta) }.time)

internal fun monthCells(month: String): List<String?> {
    val calendar = calendarForMonth(month)
    val leading = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val days = (1..calendar.getActualMaximum(Calendar.DAY_OF_MONTH)).map {
        "$month-${it.toString().padStart(2, '0')}"
    }
    return List<String?>(leading) { null } + days + List<String?>((7 - (leading + days.size) % 7) % 7) { null }
}

private fun calendarForMonth(month: String): Calendar =
    GregorianCalendar(utc, Locale.ROOT).apply {
        clear()
        set(month.take(4).toInt(), month.takeLast(2).toInt() - 1, 1)
    }
