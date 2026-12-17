package com.example.dialpad

import com.example.dialpad.data.TelecomHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class TelecomSanitizeTest {

    @Test
    fun `sanitizeDialString keeps valid dialer characters`() {
        assertEquals("+919876543210", TelecomHelper.sanitizeDialString("+91 98765-43210"))
        assertEquals("*#06#", TelecomHelper.sanitizeDialString("*#06#"))
        assertEquals("123,45;6", TelecomHelper.sanitizeDialString("123,45;6 abc"))
    }
}
