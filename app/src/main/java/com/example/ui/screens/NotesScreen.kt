package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SharedNote
import com.example.data.UiState
import com.example.data.formatShortDate
import com.example.ui.components.EditorialCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingSection
import com.example.ui.components.OurlyEmptyState
import com.example.ui.theme.LocalOurlyColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    notesState: UiState<List<SharedNote>>,
    onSaveNote: (existingId: String?, title: String, content: String, tint: String, pinned: Boolean) -> Unit,
    onTogglePin: (SharedNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    showHeaderTitle: Boolean = true
) {
    val ext = LocalOurlyColors.current
    var searchQuery by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<SharedNote?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    fun tintColorFor(tint: String): Color = when (tint) {
        "sand" -> ext.noteSand
        "sage" -> ext.noteSage
        "cream" -> ext.noteCream
        else -> ext.noteBlush
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = if (showHeaderTitle) 14.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showHeaderTitle) {
                    Text(
                        text = "Shared Notes",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search letters, lists, or reminders…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_search_input")
                )
            }

            when (notesState) {
                is UiState.Loading -> LoadingSection()
                is UiState.Error -> Box(Modifier.padding(20.dp)) { ErrorStateBanner(notesState.message) }
                is UiState.Success -> {
                    val filtered = notesState.data.filter { note ->
                        searchQuery.isBlank() ||
                            note.title.contains(searchQuery, ignoreCase = true) ||
                            note.content.contains(searchQuery, ignoreCase = true)
                    }
                    if (filtered.isEmpty()) {
                        Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                            OurlyEmptyState(
                                title = if (searchQuery.isNotBlank()) "No matching notes" else "Leave a warm note",
                                subtitle = "Write love letters, grocery lists, gift ideas, or little thoughts for each other to find.",
                                icon = Icons.Rounded.EditNote,
                                actionLabel = "Write a Note",
                                onAction = {
                                    editingNote = null
                                    showEditor = true
                                }
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { note ->
                                EditorialCard(
                                    onClick = {
                                        editingNote = note
                                        showEditor = true
                                    },
                                    containerColor = tintColorFor(note.tint),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = note.title,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onTogglePin(note) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (note.pinned) "Unpin note" else "Pin note",
                                                tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "By ${note.authorName} · ${formatShortDate(note.updatedAt ?: note.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(
                                            onClick = { onDeleteNote(note.id) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingNote = null
                showEditor = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("notes_add_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_item))
        }
    }

    if (showEditor) {
        val current = editingNote
        var title by remember(current?.id) { mutableStateOf(current?.title.orEmpty()) }
        var content by remember(current?.id) { mutableStateOf(current?.content.orEmpty()) }
        var tint by remember(current?.id) { mutableStateOf(current?.tint ?: "blush") }
        var pinned by remember(current?.id) { mutableStateOf(current?.pinned ?: false) }

        ModalBottomSheet(
            onDismissRequest = { showEditor = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (current == null) "New Shared Note" else "Edit Note",
                    style = MaterialTheme.typography.headlineSmall
                )

                // Stationery Tint Picker
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Stationery:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf("blush", "sand", "sage", "cream").forEach { key ->
                        val selected = tint == key
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(tintColorFor(key))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else ext.subtleBorder,
                                    shape = CircleShape
                                )
                                .clickable { tint = key }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("note_title_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(4000) },
                    label = { Text("Write your note…") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("note_content_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { pinned = !pinned },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (pinned) MaterialTheme.colorScheme.primary else ext.subtleBorder),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(
                            imageVector = if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (pinned) "Pinned" else "Pin")
                    }

                    Button(
                        onClick = {
                            onSaveNote(current?.id, title, content, tint, pinned)
                            showEditor = false
                        },
                        enabled = title.isNotBlank() && content.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("note_save_button")
                    ) {
                        Text("Save Note")
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
