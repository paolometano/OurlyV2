package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SharedMemory
import com.example.data.SharedNote
import com.example.data.SharedPlan
import com.example.data.UiState
import com.example.ui.theme.LocalOurlyColors

private enum class SharedSection(
    val label: String,
    val icon: ImageVector,
    val tag: String
) {
    PLANS("Plans", Icons.Rounded.CalendarMonth, "shared_segment_plans"),
    NOTES("Notes", Icons.Rounded.Description, "shared_segment_notes"),
    MEMORIES("Memories", Icons.Rounded.PhotoLibrary, "shared_segment_memories")
}

@Composable
fun SharedHubScreen(
    plansState: UiState<List<SharedPlan>>,
    notesState: UiState<List<SharedNote>>,
    memoriesState: UiState<List<SharedMemory>>,
    onAddPlan: (title: String, desc: String, date: String, time: String, location: String, category: String) -> Unit,
    onTogglePlan: (SharedPlan) -> Unit,
    onDeletePlan: (String) -> Unit,
    onSaveNote: (existingId: String?, title: String, content: String, tint: String, pinned: Boolean) -> Unit,
    onTogglePinNote: (SharedNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAddMemory: (title: String, story: String, dateLabel: String, location: String, imageBase64: String?) -> Unit,
    onToggleFavoriteMemory: (SharedMemory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onOpenQuickSnap: () -> Unit,
    onInfoFeedback: (String) -> Unit
) {
    var activeSection by rememberSaveable { mutableStateOf(SharedSection.PLANS) }
    val ext = LocalOurlyColors.current

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Unified Editorial Header + 3-Way Segmented Switcher for Plans, Notes, and Memories
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when (activeSection) {
                    SharedSection.PLANS -> "Shared Plans"
                    SharedSection.NOTES -> "Shared Notes"
                    SharedSection.MEMORIES -> "Memories"
                },
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SharedSection.entries.forEach { section ->
                        val selected = activeSection == section
                        Surface(
                            onClick = { activeSection = section },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                            border = if (selected) BorderStroke(1.dp, ext.subtleBorder) else null,
                            tonalElevation = if (selected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag(section.tag)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = section.icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full working content of the active section
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (activeSection) {
                SharedSection.PLANS -> PlansScreen(
                    plansState = plansState,
                    onAddPlan = onAddPlan,
                    onTogglePlan = onTogglePlan,
                    onDeletePlan = onDeletePlan,
                    showHeaderTitle = false
                )
                SharedSection.NOTES -> NotesScreen(
                    notesState = notesState,
                    onSaveNote = onSaveNote,
                    onTogglePin = onTogglePinNote,
                    onDeleteNote = onDeleteNote,
                    showHeaderTitle = false
                )
                SharedSection.MEMORIES -> MemoriesScreen(
                    memoriesState = memoriesState,
                    onAddMemory = onAddMemory,
                    onToggleFavorite = onToggleFavoriteMemory,
                    onDeleteMemory = onDeleteMemory,
                    onOpenQuickSnap = onOpenQuickSnap,
                    onInfoFeedback = onInfoFeedback,
                    showHeaderTitle = false
                )
            }
        }
    }
}
