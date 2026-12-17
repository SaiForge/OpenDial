package com.example.dialpad

import com.example.dialpad.data.CallDirection
import com.example.dialpad.data.CallLogRepository
import com.example.dialpad.data.RawCallLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CallLogGroupingTest {

    private fun timestampFor(dayOfMonth: Int, hour: Int): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, dayOfMonth, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `consecutive calls with same number, direction, and day are grouped`() {
        val entries = listOf(
            RawCallLogEntry(1L, "9876543210", "9876543210", "Alice", CallDirection.MISSED, timestampFor(17, 15), 0L, "SIM 1"),
            RawCallLogEntry(2L, "9876543210", "9876543210", "Alice", CallDirection.MISSED, timestampFor(17, 14), 0L, "SIM 1"),
            RawCallLogEntry(3L, "9876543210", "9876543210", "Alice", CallDirection.OUTGOING, timestampFor(17, 13), 45L, "SIM 1"),
            RawCallLogEntry(4L, "9876543210", "9876543210", "Alice", CallDirection.OUTGOING, timestampFor(16, 12), 20L, "SIM 1")
        )

        val grouped = CallLogRepository.groupCallLogs(entries)
        assertEquals(3, grouped.size)
        assertEquals(2, grouped[0].count)
        assertTrue(grouped[0].isMissed)
        assertEquals(1, grouped[1].count)
        assertFalse(grouped[1].isMissed)
        assertEquals(1, grouped[2].count)
    }
}
