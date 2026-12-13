package com.tunez.lifetree.data.model.task

private val isoDay = Regex("[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])")

internal fun taskDateKey(date: String?): String? = date?.take(10)?.takeIf(isoDay::matches)

internal fun taskDateRange(task: Task): ClosedRange<String>? {
    val start = taskDateKey(task.start_date)
    val end = taskDateKey(task.due_date)
    val first = start ?: end ?: return null
    val last = end ?: first
    return minOf(first, last)..maxOf(first, last)
}
