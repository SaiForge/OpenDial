package com.example.dialpad.data

import android.Manifest
import android.content.Context
import android.provider.CallLog
import android.telephony.PhoneNumberUtils
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
    VOICEMAIL
}

@Immutable
data class RawCallLogEntry(
    val id: Long,
    val number: String,
    val normalizedNumber: String,
    val cachedName: String?,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSeconds: Long,
    val simLabel: String?
)

@Immutable
data class GroupedCallLogItem(
    val groupKey: String,
    val number: String,
    val displayName: String,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSeconds: Long,
    val simLabel: String?,
    val count: Int,
    val isMissed: Boolean
)

class CallLogRepository(private val context: Context) {

    suspend fun loadRecentCalls(
        simLabelLookup: Map<String, String>,
        contactsByNumber: Map<String, String> = emptyMap(),
        limit: Int = 250
    ): List<GroupedCallLogItem> = withContext(Dispatchers.IO) {
        if (!PermissionsHelper.isGranted(context, Manifest.permission.READ_CALL_LOG)) {
            return@withContext emptyList()
        }

        val rawEntries = mutableListOf<RawCallLogEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val accountIdIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)

                while (cursor.moveToNext() && rawEntries.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val number = cursor.getString(numberIdx).orEmpty().trim()
                    val normalized = PhoneNumberUtils.normalizeNumber(number).orEmpty()
                        .ifBlank { number }
                    val cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }
                        ?: contactsByNumber[normalized]
                        ?: contactsByNumber[number]
                    val type = cursor.getInt(typeIdx)
                    val timestamp = cursor.getLong(dateIdx)
                    val duration = cursor.getLong(durationIdx)
                    val accountId = cursor.getString(accountIdIdx)
                    val simLabel = accountId?.let { idVal ->
                        simLabelLookup[idVal] ?: simLabelLookup.entries.firstOrNull {
                            idVal.contains(it.key) || it.key.contains(idVal)
                        }?.value
                    }

                    rawEntries.add(
                        RawCallLogEntry(
                            id = id,
                            number = number,
                            normalizedNumber = normalized,
                            cachedName = cachedName,
                            direction = mapDirection(type),
                            timestampMillis = timestamp,
                            durationSeconds = duration,
                            simLabel = simLabel
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        groupCallLogs(rawEntries)
    }

    private fun mapDirection(type: Int): CallDirection {
        return when (type) {
            CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
            CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
            CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
            CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallDirection.REJECTED
            CallLog.Calls.VOICEMAIL_TYPE -> CallDirection.VOICEMAIL
            else -> CallDirection.INCOMING
        }
    }

    companion object {
        fun groupCallLogs(entries: List<RawCallLogEntry>): List<GroupedCallLogItem> {
            if (entries.isEmpty()) return emptyList()

            val grouped = mutableListOf<GroupedCallLogItem>()
            var index = 0
            while (index < entries.size) {
                val head = entries[index]
                val headDay = dayBucket(head.timestampMillis)
                var count = 1
                var nextIdx = index + 1

                while (nextIdx < entries.size) {
                    val candidate = entries[nextIdx]
                    val sameNumber = head.normalizedNumber.isNotBlank() &&
                        candidate.normalizedNumber == head.normalizedNumber
                    val sameDirection = candidate.direction == head.direction
                    val sameDay = dayBucket(candidate.timestampMillis) == headDay

                    if (sameNumber && sameDirection && sameDay) {
                        count++
                        nextIdx++
                    } else {
                        break
                    }
                }

                val display = head.cachedName?.takeIf { it.isNotBlank() }
                    ?: head.number.takeIf { it.isNotBlank() }
                    ?: "Private number"

                grouped.add(
                    GroupedCallLogItem(
                        groupKey = "${head.id}_${head.timestampMillis}",
                        number = head.number,
                        displayName = display,
                        direction = head.direction,
                        timestampMillis = head.timestampMillis,
                        durationSeconds = head.durationSeconds,
                        simLabel = head.simLabel,
                        count = count,
                        isMissed = head.direction == CallDirection.MISSED ||
                            head.direction == CallDirection.REJECTED
                    )
                )
                index = nextIdx
            }
            return grouped
        }

        private fun dayBucket(timestampMillis: Long): Long {
            val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
            return cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)
        }
    }
}
