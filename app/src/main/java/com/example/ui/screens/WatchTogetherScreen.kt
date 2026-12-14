package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.LocalMovies
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.CoupleActivity
import com.example.data.CoupleSpace
import com.example.data.UiState
import com.example.ui.components.EditorialCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingSection
import com.example.ui.components.OurlyEmptyState
import com.example.ui.components.OurlySubScreenTopBar
import com.example.ui.theme.LocalOurlyColors
import kotlinx.coroutines.delay
import java.util.Locale

private val ACTIVITY_CATEGORIES = listOf(
    "watch" to "Watch",
    "cozy" to "Cozy",
    "food" to "Food",
    "outdoors" to "Outdoors",
    "play" to "Play"
)
private val WATCH_REACTIONS = listOf("🍿", "❤️", "😂", "🥹", "😮")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchTogetherScreen(
    space: CoupleSpace,
    activitiesState: UiState<List<CoupleActivity>>,
    onUpdateWatchTogether: (title: String, note: String, playing: Boolean, elapsedSeconds: Long, reaction: String) -> Unit,
    onAddActivity: (title: String, category: String) -> Unit,
    onToggleActivity: (CoupleActivity) -> Unit,
    onDeleteActivity: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val ext = LocalOurlyColors.current
    val watch = space.watchState()

    var titleDraft by remember(watch.title) { mutableStateOf(watch.title) }
    var noteDraft by remember(watch.mediaNote) { mutableStateOf(watch.mediaNote) }
    var displaySeconds by remember(watch.elapsedSeconds, watch.playing) { mutableLongStateOf(watch.elapsedSeconds) }
    var showAddActivity by remember { mutableStateOf(false) }

    LaunchedEffect(watch.playing, watch.elapsedSeconds) {
        displaySeconds = watch.elapsedSeconds
        while (watch.playing) {
            delay(1000L)
            displaySeconds += 1L
        }
    }

    Scaffold(
        topBar = { OurlySubScreenTopBar(title = "Watch Together & Activities", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddActivity = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("activity_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add shared activity")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Synced Watch Together Lounge Card
                item {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LocalMovies,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Watch Together Room",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (watch.playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (watch.playing) "Live Synced" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (watch.playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it.take(100) },
                            label = { Text("Movie, episode, or video title") },
                            placeholder = { Text("e.g., Past Lives · Episode 1") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("watch_title_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it.take(200) },
                            label = { Text("Platform or link cue (optional)") },
                            placeholder = { Text("Netflix · Ready on 3-2-1") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(16.dp))

                        // Synced Timer & Transport Controls
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = formatElapsed(displaySeconds),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (watch.updatedBy.isNotBlank()) {
                                Text(
                                    text = "Synced by ${watch.updatedBy}" + if (watch.reaction.isNotBlank()) " · ${watch.reaction}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val nextSec = (displaySeconds - 10L).coerceAtLeast(0L)
                                        onUpdateWatchTogether(titleDraft.ifBlank { "Movie Night" }, noteDraft, watch.playing, nextSec, watch.reaction)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10 seconds")
                                }

                                Button(
                                    onClick = {
                                        onUpdateWatchTogether(
                                            titleDraft.ifBlank { "Movie Night" },
                                            noteDraft,
                                            !watch.playing,
                                            displaySeconds,
                                            watch.reaction
                                        )
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .testTag("watch_play_pause_button"),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Icon(
                                        imageVector = if (watch.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (watch.playing) "Pause watch room" else "Play watch room",
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                FilledTonalIconButton(
                                    onClick = {
                                        val nextSec = displaySeconds + 10L
                                        onUpdateWatchTogether(titleDraft.ifBlank { "Movie Night" }, noteDraft, watch.playing, nextSec, watch.reaction)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds")
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = ext.subtleBorder)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            WATCH_REACTIONS.forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (watch.reaction == emoji) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ext.subtleBorder),
                                    onClick = {
                                        onUpdateWatchTogether(
                                            titleDraft.ifBlank { "Movie Night" },
                                            noteDraft,
                                            watch.playing,
                                            displaySeconds,
                                            emoji
                                        )
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // Shared Activities Header
                item {
                    Text(
                        text = "Shared Activities & Watchlist",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                when (activitiesState) {
                    is UiState.Loading -> item { LoadingSection() }
                    is UiState.Error -> item { ErrorStateBanner(activitiesState.message) }
                    is UiState.Success -> {
                        if (activitiesState.data.isEmpty()) {
                            item {
                                OurlyEmptyState(
                                    title = "Build your shared wishlist",
                                    subtitle = "Keep movies to watch together, cozy rainy-day ideas, and date prompts ready anytime.",
                                    icon = Icons.Rounded.LocalMovies,
                                    actionLabel = "Add an Idea",
                                    onAction = { showAddActivity = true }
                                )
                            }
                        } else {
                            items(activitiesState.data, key = { it.id }) { act ->
                                EditorialCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        IconButton(
                                            onClick = { onToggleActivity(act) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (act.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = if (act.completed) "Mark incomplete" else "Mark complete",
                                                tint = if (act.completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = act.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                textDecoration = if (act.completed) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            Text(
                                                text = "${act.category.replaceFirstChar { it.uppercase() }} · Suggested by ${act.suggestedBy}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteActivity(act.id) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete activity",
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
    }

    if (showAddActivity) {
        var ideaTitle by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("watch") }

        ModalBottomSheet(
            onDismissRequest = { showAddActivity = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Add Shared Activity", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ACTIVITY_CATEGORIES.take(4).forEach { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = ideaTitle,
                    onValueChange = { ideaTitle = it.take(120) },
                    label = { Text("Movie, show, or date idea") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAddActivity(ideaTitle, category)
                        showAddActivity = false
                    },
                    enabled = ideaTitle.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text("Add to Wishlist")
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

private fun formatElapsed(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    else String.format(Locale.US, "%02d:%02d", mins, secs)
}
