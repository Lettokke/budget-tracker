package com.lettokke.budgettracker

import com.lettokke.budgettracker.notifications.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ReminderSchedulerTest {

    @Test
    fun schedulesSameDayWhenBefore9Pm() {
        val now = LocalDateTime.of(2026, 12, 26, 18, 30)
        val delayMs = ReminderScheduler.delayUntilNext9PmMillis(now)
        assertEquals(2L * 60L * 60L * 1000L + 30L * 60L * 1000L, delayMs)
    }

    @Test
    fun schedulesNextDayWhenAtOrAfter9Pm() {
        val now = LocalDateTime.of(2026, 12, 26, 21, 0)
        val delayMs = ReminderScheduler.delayUntilNext9PmMillis(now)
        assertEquals(24L * 60L * 60L * 1000L, delayMs)
    }
}
