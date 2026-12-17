package com.example.dialpad

import com.example.dialpad.data.ContactItem
import com.example.dialpad.data.PhoneNumberEntry
import com.example.dialpad.data.T9Matcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class T9MatcherTest {

    private val contacts = listOf(
        ContactItem(
            id = 1L,
            lookupKey = "k1",
            displayName = "Alice Cooper",
            photoUri = null,
            starred = false,
            phoneNumbers = listOf(PhoneNumberEntry("9876543210", "9876543210", "Mobile"))
        ),
        ContactItem(
            id = 2L,
            lookupKey = "k2",
            displayName = "Bob Dylan",
            photoUri = null,
            starred = true,
            phoneNumbers = listOf(PhoneNumberEntry("+91 91234 56789", "+919123456789", "Mobile"))
        ),
        ContactItem(
            id = 3L,
            lookupKey = "k3",
            displayName = "Alex Carter",
            photoUri = null,
            starred = false,
            phoneNumbers = listOf(PhoneNumberEntry("5551234", "5551234", "Work"))
        )
    )

    @Test
    fun `toT9Digits converts letters accurately`() {
        assertEquals("25423", T9Matcher.toT9Digits("Alice"))
        assertEquals("22", T9Matcher.toT9Digits("AC"))
        assertEquals("7777", T9Matcher.toT9Digits("pqrs"))
    }

    @Test
    fun `filterContacts matches T9 name prefix and initials`() {
        // "22" matches initials "AC" (Alice Cooper, Alex Carter) and prefix
        val matches = T9Matcher.filterContacts(contacts, "22")
        assertEquals(2, matches.size)
        assertTrue(matches.any { it.contact.displayName == "Alice Cooper" })
        assertTrue(matches.any { it.contact.displayName == "Alex Carter" })
    }

    @Test
    fun `filterContacts matches phone number digits`() {
        val matches = T9Matcher.filterContacts(contacts, "9123")
        assertEquals(1, matches.size)
        assertEquals("Bob Dylan", matches.first().contact.displayName)
    }

    @Test
    fun `filterContacts ranks prefix match above substring`() {
        val matches = T9Matcher.filterContacts(contacts, "254") // "Ali..."
        assertTrue(matches.isNotEmpty())
        assertEquals("Alice Cooper", matches.first().contact.displayName)
    }
}
