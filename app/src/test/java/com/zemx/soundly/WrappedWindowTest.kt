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
