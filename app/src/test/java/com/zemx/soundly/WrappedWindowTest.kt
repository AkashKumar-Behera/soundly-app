package com.zemx.soundly

import com.zemx.soundly.util.WrappedWindow
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WrappedWindowTest {
    @Test fun opensOn25DecemberAndClosesAfter10January() {
        assertNull(WrappedWindow.year(2026, Calendar.DECEMBER, 24))
        assertEquals(2026, WrappedWindow.year(2026, Calendar.DECEMBER, 25))
        assertEquals(2026, WrappedWindow.year(2027, Calendar.JANUARY, 10))
        assertNull(WrappedWindow.year(2027, Calendar.JANUARY, 11))
        assertNull(WrappedWindow.year(2026, Calendar.JUNE, 1))
    }
}

class AlarmNextTriggerTest {
    @org.junit.Test fun picksTheNextSelectedDay() {
        // Wednesday 2026-12-16 08:00; alarm 07:00 on Mon+Fri only -> Friday 2026-12-18 07:00
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 16, 8, 0, 0); set(Calendar.MILLISECOND, 0) }
        val t = com.zemx.soundly.alarm.Alarm.nextTrigger(7 * 60, 0b0010001, now)!!
        val c = Calendar.getInstance().apply { timeInMillis = t }
        assertEquals(18, c.get(Calendar.DAY_OF_MONTH)); assertEquals(7, c.get(Calendar.HOUR_OF_DAY))
        // later today when the time has not passed yet
        val today = com.zemx.soundly.alarm.Alarm.nextTrigger(9 * 60, 0b0000100, now)!!
        assertEquals(16, Calendar.getInstance().apply { timeInMillis = today }.get(Calendar.DAY_OF_MONTH))
        assertNull(com.zemx.soundly.alarm.Alarm.nextTrigger(7 * 60, 0, now))
    }
}
