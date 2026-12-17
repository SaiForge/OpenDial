package com.example.dialpad.data

import androidx.compose.runtime.Immutable

@Immutable
data class PhoneNumberEntry(
    val number: String,
    val normalizedNumber: String,
    val label: String
)

@Immutable
data class ContactItem(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val photoUri: String?,
    val starred: Boolean,
    val phoneNumbers: List<PhoneNumberEntry>,
    val initial: String = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
) {
    val primaryNumber: String
        get() = phoneNumbers.firstOrNull()?.number.orEmpty()
}

@Immutable
data class T9MatchResult(
    val contact: ContactItem,
    val matchedNumber: String,
    val score: Int
)

object T9Matcher {

    fun charToDigit(ch: Char): Char? {
        return when (ch.uppercaseChar()) {
            '0' -> '0'
            '1' -> '1'
            '2', 'A', 'B', 'C' -> '2'
            '3', 'D', 'E', 'F' -> '3'
            '4', 'G', 'H', 'I' -> '4'
            '5', 'J', 'K', 'L' -> '5'
            '6', 'M', 'N', 'O' -> '6'
            '7', 'P', 'Q', 'R', 'S' -> '7'
            '8', 'T', 'U', 'V' -> '8'
            '9', 'W', 'X', 'Y', 'Z' -> '9'
            else -> null
        }
    }

    fun toT9Digits(input: String): String {
        return buildString(input.length) {
            for (ch in input) {
                charToDigit(ch)?.let { append(it) }
            }
        }
    }

    fun filterContacts(contacts: List<ContactItem>, rawQuery: String): List<T9MatchResult> {
        val digitQuery = rawQuery.filter { it.isDigit() }
        val cleanQuery = rawQuery.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (cleanQuery.isEmpty()) return emptyList()

        val results = mutableListOf<T9MatchResult>()
        for (contact in contacts) {
            val bestScore = scoreContact(contact, digitQuery, cleanQuery)
            if (bestScore != null) {
                results.add(bestScore)
            }
        }
        return results.sortedWith(
            compareByDescending<T9MatchResult> { it.score }
                .thenByDescending { it.contact.starred }
                .thenBy { it.contact.displayName.lowercase() }
        )
    }

    private fun scoreContact(
        contact: ContactItem,
        digitQuery: String,
        cleanQuery: String
    ): T9MatchResult? {
        val primaryNumber = contact.primaryNumber
        if (primaryNumber.isBlank()) return null

        var bestScore = -1
        var matchedNumber = primaryNumber

        if (digitQuery.isNotEmpty()) {
            val nameWords = contact.displayName
                .split(' ', '-', '_', '.')
                .filter { it.isNotBlank() }

            // Initials T9 match (e.g., "JD" -> "53" for John Doe)
            val initialsT9 = buildString {
                nameWords.forEach { word ->
                    word.firstOrNull()?.let { charToDigit(it) }?.let { append(it) }
                }
            }
            if (initialsT9.startsWith(digitQuery)) {
                bestScore = maxOf(bestScore, 100)
            }

            // Word prefix match
            for ((idx, word) in nameWords.withIndex()) {
                val wordT9 = toT9Digits(word)
                if (wordT9.startsWith(digitQuery)) {
                    bestScore = maxOf(bestScore, if (idx == 0) 95 else 85)
                }
            }

            // Full name T9 substring match
            val fullNameT9 = toT9Digits(contact.displayName)
            val idx = fullNameT9.indexOf(digitQuery)
            if (idx == 0) {
                bestScore = maxOf(bestScore, 90)
            } else if (idx > 0) {
                bestScore = maxOf(bestScore, 70)
            }
        }

        // Phone number match
        for (entry in contact.phoneNumbers) {
            val normalizedDigits = entry.number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            val plainDigits = entry.number.filter { it.isDigit() }
            if (normalizedDigits.startsWith(cleanQuery) ||
                (digitQuery.isNotEmpty() && plainDigits.startsWith(digitQuery))
            ) {
                if (80 > bestScore) {
                    bestScore = 80
                    matchedNumber = entry.number
                }
            } else if (normalizedDigits.contains(cleanQuery) ||
                (digitQuery.isNotEmpty() && plainDigits.contains(digitQuery))
            ) {
                if (60 > bestScore) {
                    bestScore = 60
                    matchedNumber = entry.number
                }
            }
        }

        return if (bestScore >= 0) {
            T9MatchResult(contact = contact, matchedNumber = matchedNumber, score = bestScore)
        } else {
            null
        }
    }
}
