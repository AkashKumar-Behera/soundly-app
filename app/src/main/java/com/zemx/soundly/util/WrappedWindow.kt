package com.zemx.soundly.util

import java.util.Calendar

/** Wrapped is a yearly story: it opens on 25 December and stays until 10 January. */
object WrappedWindow {
    /** The Wrapped year that is open on this date, or null when it is closed. [month] is 0-based like Calendar. */
    fun year(year: Int, month: Int, day: Int): Int? = when {
        month == Calendar.DECEMBER && day >= 25 -> year
        month == Calendar.JANUARY && day <= 10 -> year - 1
        else -> null
    }

    fun openYear(now: Calendar = Calendar.getInstance()): Int? = year(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))

    /** In January the server's "this year" is already the new year, so the last 30 days is the closest range it offers. */
    fun range(now: Calendar = Calendar.getInstance()): String = if (now.get(Calendar.MONTH) == Calendar.JANUARY) "30d" else "year"
}
