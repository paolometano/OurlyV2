package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CoupleSpace
import com.example.data.computeDaysTogether
import com.example.data.haversineKm
import com.example.data.todayIsoDate
import com.example.ui.components.EditorialCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingSection
import com.example.ui.components.OurlySubScreenTopBar
import com.example.ui.theme.LocalOurlyColors
import com.example.viewmodel.AiDateIdea
import com.example.viewmodel.DateIdeasUiState
import com.example.viewmodel.OurlyAiViewModel
import com.example.viewmodel.SparkTextUiState

private enum class AiCompanionTab(val label: String, val tag: String) {
    DATE_IDEAS("Date Ideas", "ai_tab_date_ideas"),
    SPARK("Daily Spark", "ai_tab_spark"),
    ASK("Ask AI", "ai_tab_ask")
}

private val DATE_VIBES = listOf("Cozy Night In", "Outdoor Adventure", "Long Distance", "Low Budget", "Foodie Date")
private val SPARK_TYPES = listOf("Deep Question", "Love Note", "Cheer Up", "Milestone Toast")
private val QUICK_QUESTIONS = listOf(
    "Plan a surprise anniversary evening",
    "Movie night picks with a cozy snack pairing",
    "Thoughtful ways to stay close from afar"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OurlyAiCompanionScreen(
    space: CoupleSpace,
    currentUserId: String,
    aiViewModel: OurlyAiViewModel,
    onSavePlan: (title: String, desc: String, dateIso: String, timeLabel: String, location: String, category: String) -> Unit,
    onSaveActivity: (title: String, category: String) -> Unit,
    onSendToChat: (text: String) -> Unit,
    onSaveNote: (title: String, content: String) -> Unit,
    onInfoFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val ext = LocalOurlyColors.current
    var activeTab by rememberSaveable { mutableStateOf(AiCompanionTab.DATE_IDEAS) }
    var selectedVibe by rememberSaveable { mutableStateOf(DATE_VIBES.first()) }
    var selectedSparkType by rememberSaveable { mutableStateOf(SPARK_TYPES.first()) }
    var askInput by remember { mutableStateOf("") }

    val dateIdeasState by aiViewModel.dateIdeasState.collectAsStateWithLifecycle()
    val sparkState by aiViewModel.sparkState.collectAsStateWithLifecycle()
    val chatMessages by aiViewModel.chatMessages.collectAsStateWithLifecycle()
    val chatStreamingText by aiViewModel.chatStreamingText.collectAsStateWithLifecycle()
    val chatLoading by aiViewModel.chatLoading.collectAsStateWithLifecycle()
    val chatError by aiViewModel.chatError.collectAsStateWithLifecycle()

    val myName = space.myName(currentUserId)
    val partnerUid = space.partnerUidFor(currentUserId)
    val partnerName = space.partnerName(currentUserId)
    val myMood = space.memberMoods[currentUserId].orEmpty()
    val partnerMood = partnerUid?.let { space.memberMoods[it] }.orEmpty()
    val daysSummary = remember(space.relationshipStartDate) {
        computeDaysTogether(space.relationshipStartDate)
    }
    val distanceKm = remember(space.memberLocations, currentUserId, partnerUid) {
        val mine = space.locationFor(currentUserId)
        val theirs = space.locationFor(partnerUid)
        if (mine != null && theirs != null) haversineKm(mine, theirs) else null
    }
    val coupleContext = remember(myName, partnerName, daysSummary, distanceKm, myMood, partnerMood) {
        buildString {
            append("Partners: $myName and $partnerName. ")
            if (daysSummary.totalDays > 0) append("Together for ${daysSummary.totalDays} days. ")
            if (distanceKm != null) append("Currently %.1f km apart. ".format(distanceKm))
            if (myMood.isNotBlank()) append("$myName's mood: $myMood. ")
            if (partnerMood.isNotBlank()) append("$partnerName's mood: $partnerMood.")
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OurlySubScreenTopBar(
                title = "Ourly AI Companion",
                onBack = onBack,
                actions = {
                    if (activeTab == AiCompanionTab.ASK && chatMessages.isNotEmpty()) {
                        IconButton(
                            onClick = { aiViewModel.clearCompanionChat() },
                            modifier = Modifier.testTag("ai_clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear AI conversation"
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Segmented Mode Switcher
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AiCompanionTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                            border = if (selected) BorderStroke(1.dp, ext.subtleBorder) else null,
                            tonalElevation = if (selected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag(tab.tag)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tab.label,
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

            when (activeTab) {
                AiCompanionTab.DATE_IDEAS -> {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Pick a vibe for $myName & $partnerName",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DATE_VIBES.forEach { vibe ->
                                        FilterChip(
                                            selected = selectedVibe == vibe,
                                            onClick = { selectedVibe = vibe },
                                            label = { Text(vibe, style = MaterialTheme.typography.labelMedium) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        aiViewModel.generateDateIdeas(
                                            vibe = selectedVibe,
                                            myName = myName,
                                            partnerName = partnerName,
                                            daysTogether = daysSummary.totalDays,
                                            distanceKm = distanceKm,
                                            myMood = myMood,
                                            partnerMood = partnerMood
                                        )
                                    },
                                    enabled = dateIdeasState !is DateIdeasUiState.Loading,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_generate_date_ideas_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generate 3 Tailored Ideas")
                                }
                            }
                        }

                        when (val state = dateIdeasState) {
                            DateIdeasUiState.Idle -> {
                                item {
                                    Text(
                                        text = "Tap Generate to get 3 fresh date ideas tailored to your vibe, distance, and moods. Save any idea straight to Shared Plans or Activities.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                            DateIdeasUiState.Loading -> {
                                item { LoadingSection() }
                            }
                            is DateIdeasUiState.Error -> {
                                item { ErrorStateBanner(state.message) }
                            }
                            is DateIdeasUiState.Success -> {
                                items(state.ideas) { idea ->
                                    AiDateIdeaCard(
                                        idea = idea,
                                        onAddPlan = {
                                            onSavePlan(
                                                idea.title,
                                                idea.description,
                                                todayIsoDate(),
                                                idea.suggestedTime,
                                                idea.locationHint,
                                                idea.category
                                            )
                                            onInfoFeedback("Saved \"${idea.title}\" to Plans")
                                        },
                                        onAddActivity = {
                                            onSaveActivity(idea.title, idea.category)
                                            onInfoFeedback("Added \"${idea.title}\" to Activities")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                AiCompanionTab.SPARK -> {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Draft a Spark or Love Note",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SPARK_TYPES.forEach { kind ->
                                        FilterChip(
                                            selected = selectedSparkType == kind,
                                            onClick = { selectedSparkType = kind },
                                            label = { Text(kind, style = MaterialTheme.typography.labelMedium) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        aiViewModel.generateSpark(
                                            sparkType = selectedSparkType,
                                            myName = myName,
                                            partnerName = partnerName,
                                            daysTogether = daysSummary.totalDays,
                                            partnerMood = partnerMood
                                        )
                                    },
                                    enabled = sparkState !is SparkTextUiState.Loading && sparkState !is SparkTextUiState.Streaming,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_generate_spark_button")
                                ) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Write $selectedSparkType")
                                }
                            }
                        }

                        when (val state = sparkState) {
                            SparkTextUiState.Idle -> Unit
                            SparkTextUiState.Loading -> {
                                item { LoadingSection() }
                            }
                            is SparkTextUiState.Error -> {
                                item { ErrorStateBanner(state.message) }
                            }
                            is SparkTextUiState.Streaming -> {
                                item {
                                    EditorialCard(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = state.text,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            is SparkTextUiState.Success -> {
                                item {
                                    EditorialCard(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = state.text,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(14.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    onSendToChat(state.text)
                                                    onInfoFeedback("Sent to shared Chat")
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("ai_spark_send_chat_button")
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Send to Chat", maxLines = 1)
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    onSaveNote(selectedSparkType, state.text)
                                                    onInfoFeedback("Saved to Shared Notes")
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("ai_spark_save_note_button")
                                            ) {
                                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Save Note", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AiCompanionTab.ASK -> {
                    val listState = rememberLazyListState()
                    LaunchedEffect(chatMessages.size, chatStreamingText) {
                        val target = chatMessages.size + (if (chatStreamingText != null) 1 else 0) - 1
                        if (target >= 0) {
                            listState.animateScrollToItem(target)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (chatMessages.isEmpty() && !chatLoading) {
                                item {
                                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "Ask anything for the two of you",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Gift ideas, anniversary itineraries, cozy movie pairings, or sweet ways to stay connected.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            QUICK_QUESTIONS.forEach { sample ->
                                                Surface(
                                                    onClick = { aiViewModel.sendCompanionPrompt(sample, coupleContext) },
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                    border = BorderStroke(1.dp, ext.subtleBorder),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = sample,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            items(chatMessages, key = { it.id }) { msg ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        border = if (msg.isUser) null else BorderStroke(1.dp, ext.subtleBorder),
                                        modifier = Modifier.widthIn(max = 320.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (!msg.isUser) {
                                                Spacer(Modifier.height(8.dp))
                                                Surface(
                                                    onClick = {
                                                        onSendToChat(msg.text)
                                                        onInfoFeedback("Shared reply to Chat")
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.ChatBubbleOutline,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Text(
                                                            text = "Share to Chat",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (chatStreamingText != null) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ext.subtleBorder),
                                        modifier = Modifier.widthIn(max = 320.dp)
                                    ) {
                                        Text(
                                            text = chatStreamingText.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            } else if (chatLoading) {
                                item {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Thinking…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (chatError != null) {
                                item { ErrorStateBanner(chatError!!) }
                            }
                        }

                        HorizontalDivider(color = ext.subtleBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = askInput,
                                onValueChange = { askInput = it.take(500) },
                                placeholder = { Text("Ask Ourly AI…") },
                                maxLines = 3,
                                shape = RoundedCornerShape(20.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = ext.subtleBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_ask_input")
                            )
                            FilledIconButton(
                                onClick = {
                                    val q = askInput.trim()
                                    if (q.isNotBlank()) {
                                        askInput = ""
                                        aiViewModel.sendCompanionPrompt(q, coupleContext)
                                    }
                                },
                                enabled = askInput.isNotBlank() && !chatLoading,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("ai_ask_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiDateIdeaCard(
    idea: AiDateIdea,
    onAddPlan: () -> Unit,
    onAddActivity: () -> Unit
) {
    EditorialCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = idea.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = idea.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = idea.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = idea.suggestedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = idea.locationHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onAddPlan,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Plan", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onAddActivity,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Idea", maxLines = 1)
            }
        }
    }
}
