package com.example.dialpad.ui.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dialpad.data.ContactItem
import com.example.dialpad.ui.theme.OpenDialGreen
import kotlinx.coroutines.launch

private val RowCardShape = RoundedCornerShape(18.dp)
private val SearchFieldShape = RoundedCornerShape(50)

@Composable
fun ContactsScreen(
    contacts: List<ContactItem>,
    searchQuery: String,
    hasContactsPermission: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onSearchQueryChange: (String) -> Unit,
    onSelectContact: (ContactItem) -> Unit,
    onCall: (String) -> Unit,
    onRequestPermission: () -> Unit
) {
    if (!hasContactsPermission) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Contacts permission needed",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Grant contacts access to browse favourites, search, and see caller names.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Grant permission")
                }
            }
        }
        return
    }

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            contacts
        } else {
            contacts.filter { contact ->
                contact.displayName.lowercase().contains(q) ||
                    contact.phoneNumbers.any { it.number.contains(q) || it.normalizedNumber.contains(q) }
            }
        }
    }

    val favourites = remember(contacts, searchQuery) {
        if (searchQuery.isBlank()) contacts.filter { it.starred } else emptyList()
    }

    val scope = rememberCoroutineScope()

    val letterIndexMap = remember(filtered, favourites.size) {
        val map = linkedMapOf<Char, Int>()
        val headerOffset = if (favourites.isNotEmpty()) 1 else 0
        filtered.forEachIndexed { idx, item ->
            val firstChar = item.displayName.firstOrNull()?.uppercaseChar()
            val bucket = if (firstChar != null && firstChar in 'A'..'Z') firstChar else '#'
            if (!map.containsKey(bucket)) {
                map[bucket] = idx + headerOffset
            }
        }
        map
    }
    val letters = remember(letterIndexMap) { letterIndexMap.keys.toList() }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search contacts") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = SearchFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Contacts,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (searchQuery.isBlank()) "No contacts found" else "No matching contacts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val cardColor = MaterialTheme.colorScheme.surface
                val avatarBg = MaterialTheme.colorScheme.surfaceVariant
                val callBtnBg = OpenDialGreen.copy(alpha = 0.14f)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 24.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (favourites.isNotEmpty()) {
                        item(key = "favourites_header", contentType = "favourites_strip") {
                            FavouritesStrip(
                                favourites = favourites,
                                onSelectContact = onSelectContact,
                                onCall = onCall
                            )
                        }
                    }

                    items(
                        items = filtered,
                        key = { it.id },
                        contentType = { "contact_row" }
                    ) { contact ->
                        ContactRow(
                            contact = contact,
                            cardColor = cardColor,
                            avatarBg = avatarBg,
                            callBtnBg = callBtnBg,
                            onClick = { onSelectContact(contact) },
                            onCall = {
                                if (contact.primaryNumber.isNotBlank()) {
                                    onCall(contact.primaryNumber)
                                }
                            }
                        )
                    }
                }

                AlphabetScroller(
                    letters = letters,
                    onJumpToLetter = { letter ->
                        val targetIdx = letterIndexMap[letter] ?: return@AlphabetScroller
                        scope.launch {
                            listState.scrollToItem(targetIdx)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun FavouritesStrip(
    favourites: List<ContactItem>,
    onSelectContact: (ContactItem) -> Unit,
    onCall: (String) -> Unit
) {
    val cardColor = MaterialTheme.colorScheme.surface
    val avatarBg = MaterialTheme.colorScheme.primaryContainer
    val avatarFg = MaterialTheme.colorScheme.onPrimaryContainer

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Favourites",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(favourites, key = { it.id }, contentType = { "fav_card" }) { contact ->
                Column(
                    modifier = Modifier
                        .width(106.dp)
                        .clip(RowCardShape)
                        .background(cardColor)
                        .clickable { onSelectContact(contact) }
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(avatarBg)
                            .clickable {
                                if (contact.primaryNumber.isNotBlank()) {
                                    onCall(contact.primaryNumber)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = contact.initial,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = avatarFg
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactItem,
    cardColor: androidx.compose.ui.graphics.Color,
    avatarBg: androidx.compose.ui.graphics.Color,
    callBtnBg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    onCall: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RowCardShape)
            .background(cardColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = contact.initial,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (contact.primaryNumber.isNotBlank()) {
                Text(
                    text = contact.primaryNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (contact.primaryNumber.isNotBlank()) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(callBtnBg)
                    .clickable(onClick = onCall),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call ${contact.displayName}",
                    tint = OpenDialGreen,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AlphabetScroller(
    letters: List<Char>,
    onJumpToLetter: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    if (letters.isEmpty()) return

    Column(
        modifier = modifier
            .width(22.dp)
            .padding(vertical = 8.dp)
            .pointerInput(letters) {
                var lastIndex = -1
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val height = size.height.coerceAtLeast(1).toFloat()
                    val firstIdx = ((down.position.y / height) * letters.size)
                        .toInt()
                        .coerceIn(0, letters.lastIndex)
                    lastIndex = firstIdx
                    onJumpToLetter(letters[firstIdx])

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        val idx = ((change.position.y / height) * letters.size)
                            .toInt()
                            .coerceIn(0, letters.lastIndex)
                        if (idx != lastIndex) {
                            lastIndex = idx
                            onJumpToLetter(letters[idx])
                        }
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        letters.forEach { ch ->
            Text(
                text = ch.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
