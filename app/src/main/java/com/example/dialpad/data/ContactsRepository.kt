package com.example.dialpad.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ContactsRepository(private val context: Context) {

    suspend fun loadContacts(): List<ContactItem> = withContext(Dispatchers.IO) {
        if (!PermissionsHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
            return@withContext emptyList()
        }

        val contactsById = linkedMapOf<Long, MutableContactBuilder>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val lookupIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val starredIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)
                val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idIdx)
                    val rawNumber = cursor.getString(numberIdx)?.trim().orEmpty()
                    if (rawNumber.isEmpty()) continue

                    val displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: rawNumber
                    val lookupKey = cursor.getString(lookupIdx).orEmpty()
                    val photoUri = cursor.getString(photoIdx)
                    val starred = cursor.getInt(starredIdx) == 1
                    val normalized = cursor.getString(normIdx)
                        ?: PhoneNumberUtils.normalizeNumber(rawNumber)
                        ?: rawNumber
                    val type = cursor.getInt(typeIdx)
                    val customLabel = cursor.getString(labelIdx)
                    val typeLabel = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(context.resources, type, customLabel)
                        .toString()

                    val builder = contactsById.getOrPut(contactId) {
                        MutableContactBuilder(
                            id = contactId,
                            lookupKey = lookupKey,
                            displayName = displayName,
                            photoUri = photoUri,
                            starred = starred
                        )
                    }
                    val alreadyHas = builder.numbers.any {
                        it.normalizedNumber == normalized && it.number == rawNumber
                    }
                    if (!alreadyHas) {
                        builder.numbers.add(
                            PhoneNumberEntry(
                                number = rawNumber,
                                normalizedNumber = normalized,
                                label = typeLabel
                            )
                        )
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        contactsById.values
            .map { it.build() }
            .sortedBy { it.displayName.lowercase(Locale.getDefault()) }
    }

    suspend fun setStarred(contactId: Long, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!PermissionsHelper.isGranted(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext false
        }
        return@withContext try {
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
            }
            context.contentResolver.update(uri, values, null, null) > 0
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun createInsertContactIntent(phoneNumber: String): Intent {
        return Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        }
    }

    private class MutableContactBuilder(
        val id: Long,
        val lookupKey: String,
        val displayName: String,
        val photoUri: String?,
        val starred: Boolean
    ) {
        val numbers = mutableListOf<PhoneNumberEntry>()
        fun build() = ContactItem(
            id = id,
            lookupKey = lookupKey,
            displayName = displayName,
            photoUri = photoUri,
            starred = starred,
            phoneNumbers = numbers.toList()
        )
    }
}
