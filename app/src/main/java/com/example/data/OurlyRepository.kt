package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class OurlyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentUserDefaultName(): String =
        auth.currentUser?.displayName?.trim()?.take(60)?.takeIf { it.isNotBlank() } ?: "Partner"

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user observation." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                Result.success(existing ?: UserProfile(id = uid, userId = uid, displayName = currentUserDefaultName()))
            } else {
                val name = currentUserDefaultName()
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to name,
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(UserProfile(id = uid, userId = uid, displayName = name, notificationsEnabled = true))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String? = null,
        photoBase64: String? = null,
        notificationsEnabled: Boolean? = null,
        spaceId: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.let { updates["displayName"] = it }
            photoBase64?.take(320_000)?.let { updates["photoBase64"] = it }
            notificationsEnabled?.let { updates["notificationsEnabled"] = it }
            ref.update(updates).await()

            if (!spaceId.isNullOrBlank()) {
                val spaceUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                displayName?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.let { spaceUpdates["memberNames.$uid"] = it }
                photoBase64?.take(320_000)?.let { spaceUpdates["memberAvatars.$uid"] = it }
                if (spaceUpdates.size > 1) {
                    db.collection("spaces").document(spaceId).update(spaceUpdates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- COUPLE SPACE & INVITE CODES ---

    fun observeSpace(spaceId: String): Flow<CoupleSpace?> = flow {
        val uid = requireUserId()
        require(spaceId.isNotBlank()) { "Space ID must not be blank" }
        val path = "spaces/$spaceId"
        emitAll(
            db.collection("spaces").document(spaceId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CoupleSpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun createCoupleSpace(
        displayName: String,
        spaceName: String,
        relationshipStartDate: String
    ): Result<String> {
        var path = "spaces"
        return try {
            val uid = requireUserId()
            val cleanDisplayName = displayName.trim().take(60).ifBlank { currentUserDefaultName() }
            val cleanSpaceName = spaceName.trim().take(80).ifBlank { "Our Space" }
            val cleanStartDate = relationshipStartDate.trim().take(30).ifBlank { todayIsoDate() }
            val code = generateInviteCode()
            val spaceRef = db.collection("spaces").document()
            path = spaceRef.path

            val spacePayload = mapOf(
                "creatorUid" to uid,
                "memberUids" to listOf(uid),
                "inviteCode" to code,
                "spaceName" to cleanSpaceName,
                "relationshipStartDate" to cleanStartDate,
                "streakCount" to 1L,
                "lastCheckInDate" to todayIsoDate(),
                "memberNames" to mapOf(uid to cleanDisplayName),
                "memberAvatars" to emptyMap<String, String>(),
                "memberMoods" to mapOf(uid to "Warm"),
                "memberLocations" to emptyMap<String, Any>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            spaceRef.set(spacePayload).await()

            val inviteRef = db.collection("inviteCodes").document(code)
            path = inviteRef.path
            inviteRef.set(
                mapOf(
                    "spaceId" to spaceRef.id,
                    "creatorUid" to uid,
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "displayName" to cleanDisplayName,
                        "activeSpaceId" to spaceRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanDisplayName,
                        "activeSpaceId" to spaceRef.id,
                        "notificationsEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Seed one initial Monthsary milestone matching the chosen relationship start date
            val annivRef = spaceRef.collection("anniversaries").document()
            annivRef.set(
                mapOf(
                    "memberUids" to listOf(uid),
                    "title" to "Monthsary",
                    "dateIso" to cleanStartDate,
                    "recurrence" to "monthly",
                    "note" to "Celebrating another month together",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(spaceRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinSpaceByInviteCode(rawCode: String, displayName: String): Result<String> {
        var path = "inviteCodes"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase()
            require(code.matches(Regex("^[A-Z0-9]{6}$"))) {
                "Please enter a valid 6-character invite code."
            }
            val cleanDisplayName = displayName.trim().take(60).ifBlank { currentUserDefaultName() }

            val inviteRef = db.collection("inviteCodes").document(code)
            path = inviteRef.path
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No space found for code $code."))
            }
            val spaceId = inviteSnap.getString("spaceId")
                ?: return Result.failure(IllegalStateException("Invite code is invalid."))
            val status = inviteSnap.getString("status") ?: "open"
            if (status != "open") {
                return Result.failure(IllegalStateException("This invite code has already been claimed."))
            }

            val spaceRef = db.collection("spaces").document(spaceId)
            path = spaceRef.path
            spaceRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "memberNames.$uid" to cleanDisplayName,
                    "memberMoods.$uid" to "Connected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            inviteRef.update(mapOf("status" to "claimed")).await()

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "displayName" to cleanDisplayName,
                        "activeSpaceId" to spaceId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanDisplayName,
                        "activeSpaceId" to spaceId,
                        "notificationsEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(spaceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveSpace(space: CoupleSpace): Result<Unit> {
        var path = "spaces/${space.id}"
        return try {
            val uid = requireUserId()
            val spaceRef = db.collection("spaces").document(space.id)
            if (space.memberUids.size == 2 && uid in space.memberUids) {
                spaceRef.update(
                    mapOf(
                        "memberUids" to space.memberUids.filter { it != uid },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "activeSpaceId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncSubcollectionMembers(space: CoupleSpace) {
        if (space.memberUids.size != 2) return
        val uid = auth.currentUser?.uid ?: return
        if (uid !in space.memberUids) return
        val subCollections = listOf("messages", "plans", "notes", "memories", "anniversaries", "activities", "notifications")
        for (col in subCollections) {
            try {
                val snap = db.collection("spaces").document(space.id).collection(col)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    val existingUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if (existingUids.size == 1) {
                        val updatePayload = if (col == "notifications") {
                            mapOf("memberUids" to space.memberUids)
                        } else {
                            mapOf(
                                "memberUids" to space.memberUids,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        }
                        doc.reference.update(updatePayload).await()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Non-fatal background sync
            }
        }
    }

    suspend fun updateSpaceSettings(
        spaceId: String,
        spaceName: String,
        relationshipStartDate: String
    ): Result<Unit> {
        val path = "spaces/$spaceId"
        return try {
            requireUserId()
            val cleanName = spaceName.trim().take(80)
            val cleanDate = relationshipStartDate.trim().take(30)
            require(cleanName.isNotBlank()) { "Space name cannot be empty." }
            require(cleanDate.length >= 8) { "Please use YYYY-MM-DD format." }
            db.collection("spaces").document(spaceId).update(
                mapOf(
                    "spaceName" to cleanName,
                    "relationshipStartDate" to cleanDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMood(space: CoupleSpace, mood: String): Result<Unit> {
        val path = "spaces/${space.id}"
        return try {
            val uid = requireUserId()
            val cleanMood = mood.trim().take(40)
            require(cleanMood.isNotBlank()) { "Mood cannot be blank." }
            val today = todayIsoDate()
            val shouldBumpStreak = space.lastCheckInDate != today
            val updates = mutableMapOf<String, Any>(
                "memberMoods.$uid" to cleanMood,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (shouldBumpStreak) {
                updates["streakCount"] = space.streakCount + 1L
                updates["lastCheckInDate"] = today
            }
            db.collection("spaces").document(space.id).update(updates).await()
            postNotification(
                space = space,
                type = "mood",
                title = "${space.myName(uid)} checked in",
                body = "Feeling $cleanMood right now"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendQuickNudge(space: CoupleSpace, nudgeText: String): Result<Unit> {
        val path = "spaces/${space.id}"
        return try {
            val uid = requireUserId()
            val today = todayIsoDate()
            if (space.lastCheckInDate != today) {
                db.collection("spaces").document(space.id).update(
                    mapOf(
                        "streakCount" to (space.streakCount + 1L),
                        "lastCheckInDate" to today,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            postNotification(
                space = space,
                type = "nudge",
                title = "Warm nudge from ${space.myName(uid)}",
                body = nudgeText.take(200)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateHomeLocation(
        space: CoupleSpace,
        targetUid: String,
        label: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        val path = "spaces/${space.id}"
        return try {
            requireUserId()
            require(lat in -90.0..90.0 && lng in -180.0..180.0) { "Invalid coordinates." }
            val cleanLabel = label.trim().take(60).ifBlank { "Home" }
            db.collection("spaces").document(space.id).update(
                mapOf(
                    "memberLocations.$targetUid" to mapOf(
                        "label" to cleanLabel,
                        "lat" to lat,
                        "lng" to lng
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWatchTogether(
        space: CoupleSpace,
        title: String,
        mediaNote: String,
        playing: Boolean,
        elapsedSeconds: Long,
        reaction: String
    ): Result<Unit> {
        val path = "spaces/${space.id}"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            db.collection("spaces").document(space.id).update(
                mapOf(
                    "watchTogether" to mapOf(
                        "title" to cleanTitle,
                        "mediaNote" to mediaNote.trim().take(200),
                        "playing" to playing,
                        "elapsedSeconds" to elapsedSeconds.coerceAtLeast(0L),
                        "updatedBy" to space.myName(uid),
                        "reaction" to reaction.take(20)
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (cleanTitle.isNotBlank() && playing) {
                postNotification(
                    space = space,
                    type = "watch",
                    title = "Watch Together started",
                    body = "${space.myName(uid)} pressed play on \"$cleanTitle\""
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CHAT MESSAGES ---

    fun observeMessages(spaceId: String): Flow<List<ChatMessage>> =
        observeSubcollection(spaceId, "messages", ChatMessage::class.java)

    suspend fun sendMessage(
        space: CoupleSpace,
        text: String,
        imageBase64: String? = null,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        var path = "spaces/${space.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(2000)
            val cleanImg = imageBase64?.takeIf { it.isNotBlank() }?.take(320_000)
            require(cleanText.isNotBlank() || cleanImg != null) { "Message cannot be empty." }

            val docRef = db.collection("spaces").document(space.id).collection("messages").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "memberUids" to space.memberUids,
                "senderUid" to uid,
                "senderName" to space.myName(uid),
                "text" to cleanText,
                "imageBase64" to cleanImg,
                "replyToId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyToPreview" to replyTo?.let {
                    it.text.ifBlank { "Photo attachment" }.take(180)
                },
                "replyToSender" to replyTo?.senderName?.takeIf { it.isNotBlank() }?.take(60),
                "reactions" to emptyMap<String, String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(spaceId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val path = "spaces/$spaceId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val nextReactions = message.reactions.toMutableMap()
            if (nextReactions[uid] == emoji) {
                nextReactions.remove(uid)
            } else {
                nextReactions[uid] = emoji
            }
            db.collection("spaces").document(spaceId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to nextReactions,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(spaceId: String, messageId: String): Result<Unit> {
        val path = "spaces/$spaceId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("messages").document(messageId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PLANS ---

    fun observePlans(spaceId: String): Flow<List<SharedPlan>> =
        observeSubcollection(spaceId, "plans", SharedPlan::class.java)

    suspend fun addPlan(
        space: CoupleSpace,
        title: String,
        description: String,
        scheduledDate: String,
        scheduledTime: String,
        location: String,
        category: String
    ): Result<Unit> {
        var path = "spaces/${space.id}/plans"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Please enter a plan title." }
            val safeCategory = if (category in setOf("date", "trip", "errand", "milestone")) category else "date"
            val docRef = db.collection("spaces").document(space.id).collection("plans").document()
            path = docRef.path
            val payload = mapOf(
                "memberUids" to space.memberUids,
                "title" to cleanTitle,
                "description" to description.trim().take(600).takeIf { it.isNotBlank() },
                "scheduledDate" to scheduledDate.trim().take(40).ifBlank { todayIsoDate() },
                "scheduledTime" to scheduledTime.trim().take(30).takeIf { it.isNotBlank() },
                "location" to location.trim().take(120).takeIf { it.isNotBlank() },
                "category" to safeCategory,
                "completed" to false,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            postNotification(space, "plan", "New plan added", "${space.myName(uid)} added \"$cleanTitle\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePlanCompleted(spaceId: String, plan: SharedPlan): Result<Unit> {
        val path = "spaces/$spaceId/plans/${plan.id}"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("plans").document(plan.id)
                .update(
                    mapOf(
                        "completed" to !plan.completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlan(spaceId: String, planId: String): Result<Unit> =
        deleteSubcollectionDoc(spaceId, "plans", planId)

    // --- NOTES ---

    fun observeNotes(spaceId: String): Flow<List<SharedNote>> =
        observeSubcollection(spaceId, "notes", SharedNote::class.java)

    suspend fun saveNote(
        space: CoupleSpace,
        existingNoteId: String?,
        title: String,
        content: String,
        tint: String,
        pinned: Boolean
    ): Result<Unit> {
        var path = "spaces/${space.id}/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(4000)
            require(cleanTitle.isNotBlank() && cleanContent.isNotBlank()) {
                "Note title and message are required."
            }
            val safeTint = if (tint in setOf("blush", "sand", "sage", "cream")) tint else "blush"
            val colRef = db.collection("spaces").document(space.id).collection("notes")
            if (existingNoteId.isNullOrBlank()) {
                val docRef = colRef.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "memberUids" to space.memberUids,
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "tint" to safeTint,
                        "pinned" to pinned,
                        "authorUid" to uid,
                        "authorName" to space.myName(uid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                postNotification(space, "note", "New shared note", "${space.myName(uid)} wrote \"$cleanTitle\"")
            } else {
                val docRef = colRef.document(existingNoteId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "tint" to safeTint,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleNotePinned(spaceId: String, note: SharedNote): Result<Unit> {
        val path = "spaces/$spaceId/notes/${note.id}"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("notes").document(note.id)
                .update(
                    mapOf(
                        "pinned" to !note.pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(spaceId: String, noteId: String): Result<Unit> =
        deleteSubcollectionDoc(spaceId, "notes", noteId)

    // --- MEMORIES ---

    fun observeMemories(spaceId: String): Flow<List<SharedMemory>> =
        observeSubcollection(spaceId, "memories", SharedMemory::class.java)

    suspend fun addMemory(
        space: CoupleSpace,
        title: String,
        story: String,
        dateLabel: String,
        location: String,
        imageBase64: String?
    ): Result<Unit> {
        var path = "spaces/${space.id}/memories"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Please add a memory title." }
            val docRef = db.collection("spaces").document(space.id).collection("memories").document()
            path = docRef.path
            val payload = mapOf(
                "memberUids" to space.memberUids,
                "title" to cleanTitle,
                "story" to story.trim().take(2000),
                "dateLabel" to dateLabel.trim().take(40).ifBlank { todayIsoDate() },
                "location" to location.trim().take(120).takeIf { it.isNotBlank() },
                "imageBase64" to imageBase64?.takeIf { it.isNotBlank() }?.take(320_000),
                "favorite" to false,
                "authorUid" to uid,
                "authorName" to space.myName(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            postNotification(space, "memory", "New memory captured", "${space.myName(uid)} saved \"$cleanTitle\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemoryFavorite(spaceId: String, memory: SharedMemory): Result<Unit> {
        val path = "spaces/$spaceId/memories/${memory.id}"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("memories").document(memory.id)
                .update(
                    mapOf(
                        "favorite" to !memory.favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(spaceId: String, memoryId: String): Result<Unit> =
        deleteSubcollectionDoc(spaceId, "memories", memoryId)

    // --- ANNIVERSARIES ---

    fun observeAnniversaries(spaceId: String): Flow<List<AnniversaryItem>> =
        observeSubcollection(spaceId, "anniversaries", AnniversaryItem::class.java)

    suspend fun addAnniversary(
        space: CoupleSpace,
        title: String,
        dateIso: String,
        recurrence: String,
        note: String
    ): Result<Unit> {
        var path = "spaces/${space.id}/anniversaries"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanDate = dateIso.trim().take(30)
            require(cleanTitle.isNotBlank()) { "Please enter a milestone title." }
            require(cleanDate.length >= 8) { "Please enter a valid date (YYYY-MM-DD)." }
            val safeRec = if (recurrence in setOf("yearly", "monthly", "once")) recurrence else "yearly"
            val docRef = db.collection("spaces").document(space.id).collection("anniversaries").document()
            path = docRef.path
            val payload = mapOf(
                "memberUids" to space.memberUids,
                "title" to cleanTitle,
                "dateIso" to cleanDate,
                "recurrence" to safeRec,
                "note" to note.trim().take(400).takeIf { it.isNotBlank() },
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            postNotification(space, "milestone", "New milestone added", "$cleanTitle on $cleanDate")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnniversary(spaceId: String, id: String): Result<Unit> =
        deleteSubcollectionDoc(spaceId, "anniversaries", id)

    // --- COUPLE ACTIVITIES ---

    fun observeActivities(spaceId: String): Flow<List<CoupleActivity>> =
        observeSubcollection(spaceId, "activities", CoupleActivity::class.java)

    suspend fun addActivity(
        space: CoupleSpace,
        title: String,
        category: String
    ): Result<Unit> {
        var path = "spaces/${space.id}/activities"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Please enter an activity idea." }
            val safeCategory = if (category in setOf("watch", "cozy", "outdoors", "food", "play")) category else "cozy"
            val docRef = db.collection("spaces").document(space.id).collection("activities").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "memberUids" to space.memberUids,
                    "title" to cleanTitle,
                    "category" to safeCategory,
                    "completed" to false,
                    "suggestedBy" to space.myName(uid),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleActivityCompleted(spaceId: String, activity: CoupleActivity): Result<Unit> {
        val path = "spaces/$spaceId/activities/${activity.id}"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection("activities").document(activity.id)
                .update(
                    mapOf(
                        "completed" to !activity.completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteActivity(spaceId: String, id: String): Result<Unit> =
        deleteSubcollectionDoc(spaceId, "activities", id)

    // --- NOTIFICATIONS ---

    fun observeNotifications(spaceId: String): Flow<List<SpaceNotification>> =
        observeSubcollection(spaceId, "notifications", SpaceNotification::class.java)

    suspend fun markNotificationsRead(spaceId: String, items: List<SpaceNotification>): Result<Unit> {
        var path = "spaces/$spaceId/notifications"
        return try {
            val uid = requireUserId()
            val unread = items.filter { uid !in it.readByUids }
            for (item in unread) {
                path = "spaces/$spaceId/notifications/${item.id}"
                db.collection("spaces").document(spaceId)
                    .collection("notifications").document(item.id)
                    .update("readByUids", FieldValue.arrayUnion(uid))
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun postNotification(
        space: CoupleSpace,
        type: String,
        title: String,
        body: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val docRef = db.collection("spaces").document(space.id)
                .collection("notifications").document()
            docRef.set(
                mapOf(
                    "memberUids" to space.memberUids,
                    "type" to type,
                    "title" to title.take(100),
                    "body" to body.take(240),
                    "actorUid" to uid,
                    "actorName" to space.myName(uid),
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "spaces/${space.id}/notifications")
        }
    }

    // --- GENERIC HELPERS ---

    private fun <T : Any> observeSubcollection(
        spaceId: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        require(spaceId.isNotBlank()) { "Space ID must not be blank" }
        val path = "spaces/$spaceId/$subcollection"
        emitAll(
            db.collection("spaces").document(spaceId).collection(subcollection)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    private suspend fun deleteSubcollectionDoc(
        spaceId: String,
        subcollection: String,
        docId: String
    ): Result<Unit> {
        val path = "spaces/$spaceId/$subcollection/$docId"
        return try {
            requireUserId()
            db.collection("spaces").document(spaceId)
                .collection(subcollection).document(docId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, op, path)
        }
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
    }
}
