package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnniversaryItem
import com.example.data.ChatMessage
import com.example.data.CoupleActivity
import com.example.data.CoupleSpace
import com.example.data.OurlyRepository
import com.example.data.SharedMemory
import com.example.data.SharedNote
import com.example.data.SharedPlan
import com.example.data.SpaceNotification
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyErrorMessage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class OurlyViewModel(
    private val repository: OurlyRepository,
    val currentUserId: String
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private var syncedSpaceId: String? = null

    init {
        viewModelScope.launch {
            val res = repository.ensureUserProfile()
            res.onFailure { err ->
                _feedback.value = friendlyErrorMessage(err, "Could not initialize profile.")
            }
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .asUiState("Failed to load user profile")

    private val activeSpaceIdFlow: Flow<String?> = userProfileState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data?.activeSpaceId?.takeIf { it.isNotBlank() }
                else -> null
            }
        }
        .distinctUntilChanged()

    val spaceState: StateFlow<UiState<CoupleSpace?>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeSpace(spaceId)
                    .onEach { space ->
                        if (space != null && space.memberUids.size == 2 && syncedSpaceId != space.id) {
                            syncedSpaceId = space.id
                            viewModelScope.launch { repository.syncSubcollectionMembers(space) }
                        }
                    }
                    .asUiStateFlow("Failed to load couple space")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeMessages(spaceId)
                .map { list -> list.sortedBy { it.createdAt ?: Timestamp(0, 0) } }
                .asUiStateFlow("Failed to load messages")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val plansState: StateFlow<UiState<List<SharedPlan>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observePlans(spaceId)
                .map { list ->
                    list.sortedWith(
                        compareBy<SharedPlan> { it.completed }
                            .thenBy { it.scheduledDate }
                    )
                }
                .asUiStateFlow("Failed to load plans")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val notesState: StateFlow<UiState<List<SharedNote>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeNotes(spaceId)
                .map { list ->
                    list.sortedWith(
                        compareByDescending<SharedNote> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .asUiStateFlow("Failed to load notes")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val memoriesState: StateFlow<UiState<List<SharedMemory>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeMemories(spaceId)
                .map { list ->
                    list.sortedByDescending { it.dateLabel.ifBlank { "0000-00-00" } }
                }
                .asUiStateFlow("Failed to load memories")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val anniversariesState: StateFlow<UiState<List<AnniversaryItem>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeAnniversaries(spaceId)
                .map { list -> list.sortedBy { it.dateIso } }
                .asUiStateFlow("Failed to load anniversaries")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val activitiesState: StateFlow<UiState<List<CoupleActivity>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeActivities(spaceId)
                .map { list ->
                    list.sortedWith(
                        compareBy<CoupleActivity> { it.completed }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .asUiStateFlow("Failed to load activities")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<SpaceNotification>>> = activeSpaceIdFlow
        .flatMapLatest { spaceId ->
            if (spaceId == null) flowOf(UiState.Success(emptyList()))
            else repository.observeNotifications(spaceId)
                .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
                .asUiStateFlow("Failed to load notifications")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    fun clearFeedback() {
        _feedback.value = null
    }

    fun showFeedback(message: String) {
        _feedback.value = message
    }

    fun createSpace(displayName: String, spaceName: String, startDateIso: String) {
        runAction("Space created! Share your invite code with your partner.") {
            repository.createCoupleSpace(displayName, spaceName, startDateIso).map { }
        }
    }

    fun joinSpace(inviteCode: String, displayName: String) {
        runAction("Joined your partner's space!") {
            repository.joinSpaceByInviteCode(inviteCode, displayName).map { }
        }
    }

    fun leaveCurrentSpace(space: CoupleSpace) {
        runAction("Left the shared space.") {
            repository.leaveSpace(space)
        }
    }

    fun updateProfile(
        displayName: String? = null,
        photoBase64: String? = null,
        notificationsEnabled: Boolean? = null,
        spaceId: String? = null
    ) {
        runAction("Profile saved") {
            repository.updateUserProfile(displayName, photoBase64, notificationsEnabled, spaceId)
        }
    }

    fun updateSpaceDetails(spaceId: String, spaceName: String, relationshipStartDate: String) {
        runAction("Relationship details updated") {
            repository.updateSpaceSettings(spaceId, spaceName, relationshipStartDate)
        }
    }

    fun updateMood(space: CoupleSpace, mood: String) {
        runAction("Mood updated to $mood") {
            repository.updateMood(space, mood)
        }
    }

    fun sendNudge(space: CoupleSpace, nudgeText: String) {
        runAction("Sent \"$nudgeText\"") {
            repository.sendQuickNudge(space, nudgeText)
        }
    }

    fun updateLocation(space: CoupleSpace, targetUid: String, label: String, lat: Double, lng: Double) {
        runAction("Location saved") {
            repository.updateHomeLocation(space, targetUid, label, lat, lng)
        }
    }

    fun updateWatchTogether(
        space: CoupleSpace,
        title: String,
        mediaNote: String,
        playing: Boolean,
        elapsedSeconds: Long,
        reaction: String
    ) {
        runAction(null) {
            repository.updateWatchTogether(space, title, mediaNote, playing, elapsedSeconds, reaction)
        }
    }

    fun sendMessage(space: CoupleSpace, text: String, imageBase64: String? = null, replyTo: ChatMessage? = null) {
        runAction(null) {
            repository.sendMessage(space, text, imageBase64, replyTo)
        }
    }

    fun toggleReaction(spaceId: String, message: ChatMessage, emoji: String) {
        runAction(null) {
            repository.toggleMessageReaction(spaceId, message, emoji)
        }
    }

    fun deleteMessage(spaceId: String, messageId: String) {
        runAction("Message deleted") {
            repository.deleteMessage(spaceId, messageId)
        }
    }

    fun addPlan(
        space: CoupleSpace,
        title: String,
        description: String,
        scheduledDate: String,
        scheduledTime: String,
        location: String,
        category: String
    ) {
        runAction("Plan added") {
            repository.addPlan(space, title, description, scheduledDate, scheduledTime, location, category)
        }
    }

    fun togglePlan(spaceId: String, plan: SharedPlan) {
        runAction(null) {
            repository.togglePlanCompleted(spaceId, plan)
        }
    }

    fun deletePlan(spaceId: String, planId: String) {
        runAction("Plan removed") {
            repository.deletePlan(spaceId, planId)
        }
    }

    fun saveNote(
        space: CoupleSpace,
        existingNoteId: String?,
        title: String,
        content: String,
        tint: String,
        pinned: Boolean
    ) {
        runAction(if (existingNoteId == null) "Note saved" else "Note updated") {
            repository.saveNote(space, existingNoteId, title, content, tint, pinned)
        }
    }

    fun toggleNotePinned(spaceId: String, note: SharedNote) {
        runAction(null) {
            repository.toggleNotePinned(spaceId, note)
        }
    }

    fun deleteNote(spaceId: String, noteId: String) {
        runAction("Note deleted") {
            repository.deleteNote(spaceId, noteId)
        }
    }

    fun addMemory(
        space: CoupleSpace,
        title: String,
        story: String,
        dateLabel: String,
        location: String,
        imageBase64: String?
    ) {
        runAction("Memory saved") {
            repository.addMemory(space, title, story, dateLabel, location, imageBase64)
        }
    }

    fun toggleMemoryFavorite(spaceId: String, memory: SharedMemory) {
        runAction(null) {
            repository.toggleMemoryFavorite(spaceId, memory)
        }
    }

    fun deleteMemory(spaceId: String, memoryId: String) {
        runAction("Memory removed") {
            repository.deleteMemory(spaceId, memoryId)
        }
    }

    fun addAnniversary(space: CoupleSpace, title: String, dateIso: String, recurrence: String, note: String) {
        runAction("Milestone added") {
            repository.addAnniversary(space, title, dateIso, recurrence, note)
        }
    }

    fun deleteAnniversary(spaceId: String, id: String) {
        runAction("Milestone removed") {
            repository.deleteAnniversary(spaceId, id)
        }
    }

    fun addActivity(space: CoupleSpace, title: String, category: String) {
        runAction("Activity added") {
            repository.addActivity(space, title, category)
        }
    }

    fun toggleActivity(spaceId: String, activity: CoupleActivity) {
        runAction(null) {
            repository.toggleActivityCompleted(spaceId, activity)
        }
    }

    fun deleteActivity(spaceId: String, id: String) {
        runAction("Activity removed") {
            repository.deleteActivity(spaceId, id)
        }
    }

    fun markAllNotificationsRead(spaceId: String, items: List<SpaceNotification>) {
        runAction("All caught up") {
            repository.markNotificationsRead(spaceId, items)
        }
    }

    private fun runAction(successMessage: String?, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _busy.value = true
            val result = block()
            _busy.value = false
            result.onSuccess {
                if (successMessage != null) _feedback.value = successMessage
            }.onFailure { err ->
                _feedback.value = friendlyErrorMessage(err, "Something went wrong. Please try again.")
            }
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackError: String): StateFlow<UiState<T>> =
        asUiStateFlow(fallbackError)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), UiState.Loading)

    private fun <T> Flow<T>.asUiStateFlow(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(friendlyErrorMessage(rootError, fallbackError)))
            }

    private companion object {
        const val TAG = "OurlyViewModel"
        const val STOP_TIMEOUT = 5000L
    }
}
