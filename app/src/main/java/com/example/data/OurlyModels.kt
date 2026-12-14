package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoBase64: String = "",
    val activeSpaceId: String = "",
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartnerLocation(
    val label: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class WatchTogetherState(
    val title: String = "",
    val mediaNote: String = "",
    val playing: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val updatedBy: String = "",
    val reaction: String = ""
)

@Keep
@IgnoreExtraProperties
data class CoupleSpace(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val inviteCode: String = "",
    val spaceName: String = "Our Space",
    val relationshipStartDate: String = todayIsoDate(),
    val streakCount: Long = 0L,
    val lastCheckInDate: String = "",
    val memberNames: Map<String, String> = emptyMap(),
    val memberAvatars: Map<String, String> = emptyMap(),
    val memberMoods: Map<String, String> = emptyMap(),
    val memberLocations: Map<String, Map<String, Any>> = emptyMap(),
    val watchTogether: Map<String, Any> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun partnerUidFor(myUid: String): String? = memberUids.firstOrNull { it != myUid }

    fun myName(myUid: String): String = memberNames[myUid]?.takeIf { it.isNotBlank() } ?: "You"

    fun partnerName(myUid: String): String {
        val partnerUid = partnerUidFor(myUid)
        return partnerUid?.let { memberNames[it] }?.takeIf { it.isNotBlank() } ?: "Your Partner"
    }

    fun locationFor(uid: String?): PartnerLocation? {
        if (uid.isNullOrBlank()) return null
        val raw = memberLocations[uid] ?: return null
        val lat = (raw["lat"] as? Number)?.toDouble() ?: return null
        val lng = (raw["lng"] as? Number)?.toDouble() ?: return null
        val label = (raw["label"] as? String).orEmpty()
        return PartnerLocation(label = label, lat = lat, lng = lng)
    }

    fun watchState(): WatchTogetherState {
        if (watchTogether.isEmpty()) return WatchTogetherState()
        return WatchTogetherState(
            title = (watchTogether["title"] as? String).orEmpty(),
            mediaNote = (watchTogether["mediaNote"] as? String).orEmpty(),
            playing = (watchTogether["playing"] as? Boolean) ?: false,
            elapsedSeconds = (watchTogether["elapsedSeconds"] as? Number)?.toLong() ?: 0L,
            updatedBy = (watchTogether["updatedBy"] as? String).orEmpty(),
            reaction = (watchTogether["reaction"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val imageBase64: String = "",
    val replyToId: String = "",
    val replyToPreview: String = "",
    val replyToSender: String = "",
    val reactions: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedPlan(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val description: String = "",
    val scheduledDate: String = todayIsoDate(),
    val scheduledTime: String = "",
    val location: String = "",
    val category: String = "date",
    val completed: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedNote(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val content: String = "",
    val tint: String = "blush",
    val pinned: Boolean = false,
    val authorUid: String = "",
    val authorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedMemory(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val story: String = "",
    val dateLabel: String = todayIsoDate(),
    val location: String = "",
    val imageBase64: String = "",
    val favorite: Boolean = false,
    val authorUid: String = "",
    val authorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnniversaryItem(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val dateIso: String = todayIsoDate(),
    val recurrence: String = "yearly",
    val note: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoupleActivity(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "watch",
    val completed: Boolean = false,
    val suggestedBy: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpaceNotification(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = "nudge",
    val title: String = "",
    val body: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- RELATIONSHIP DATE, DISTANCE & MEDIA UTILITIES ---

fun todayIsoDate(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date())
}

fun greetingForTimeOfDay(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

data class DaysTogetherSummary(
    val totalDays: Long,
    val subtitle: String
)

fun computeDaysTogether(startDateIso: String): DaysTogetherSummary {
    val parsed = parseIsoDate(startDateIso) ?: return DaysTogetherSummary(0L, "Set your date")
    val nowCal = startOfDay(Calendar.getInstance())
    val startCal = startOfDay(parsed)
    val diffMillis = (nowCal.timeInMillis - startCal.timeInMillis).coerceAtLeast(0L)
    val totalDays = diffMillis / (24L * 60L * 60L * 1000L)
    val years = totalDays / 365
    val months = (totalDays % 365) / 30
    val subtitle = when {
        years > 0 && months > 0 -> "${years}y ${months}m together"
        years > 0 -> "$years ${if (years == 1L) "year" else "years"} together"
        months > 0 -> "$months ${if (months == 1L) "month" else "months"} together"
        totalDays == 0L -> "Started today"
        else -> "$totalDays ${if (totalDays == 1L) "day" else "days"} in"
    }
    return DaysTogetherSummary(totalDays = totalDays, subtitle = subtitle)
}

data class UpcomingMilestone(
    val title: String,
    val nextDateIso: String,
    val daysAway: Long
)

fun computeNextMilestone(
    startDateIso: String,
    anniversaries: List<AnniversaryItem>
): UpcomingMilestone {
    val candidates = mutableListOf<UpcomingMilestone>()
    val today = startOfDay(Calendar.getInstance())
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    // Always include Monthsary derived from relationshipStartDate if no explicit monthly milestone exists
    val startParsed = parseIsoDate(startDateIso)
    if (startParsed != null) {
        val nextMonthly = nextOccurrence(startParsed, "monthly", today)
        if (nextMonthly != null) {
            val days = daysBetween(today, nextMonthly)
            candidates.add(UpcomingMilestone("Monthsary", sdf.format(nextMonthly.time), days))
        }
        val nextYearly = nextOccurrence(startParsed, "yearly", today)
        if (nextYearly != null) {
            val days = daysBetween(today, nextYearly)
            candidates.add(UpcomingMilestone("Anniversary", sdf.format(nextYearly.time), days))
        }
    }

    for (item in anniversaries) {
        val parsed = parseIsoDate(item.dateIso) ?: continue
        val next = nextOccurrence(parsed, item.recurrence, today) ?: continue
        val days = daysBetween(today, next)
        candidates.add(UpcomingMilestone(item.title, sdf.format(next.time), days))
    }

    return candidates.minByOrNull { it.daysAway }
        ?: UpcomingMilestone("Add Milestone", todayIsoDate(), 0L)
}

fun nextOccurrenceDays(dateIso: String, recurrence: String): Long? {
    val parsed = parseIsoDate(dateIso) ?: return null
    val today = startOfDay(Calendar.getInstance())
    val next = nextOccurrence(parsed, recurrence, today) ?: return null
    return daysBetween(today, next)
}

private fun nextOccurrence(origin: Calendar, recurrence: String, today: Calendar): Calendar? {
    val target = startOfDay(origin.clone() as Calendar)
    return when (recurrence) {
        "monthly" -> {
            val dayOfMonth = origin.get(Calendar.DAY_OF_MONTH)
            val candidate = startOfDay(today.clone() as Calendar)
            val maxDay = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
            candidate.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceAtMost(maxDay))
            if (candidate.timeInMillis < today.timeInMillis) {
                candidate.add(Calendar.MONTH, 1)
                val nextMax = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
                candidate.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceAtMost(nextMax))
            }
            candidate
        }
        "yearly" -> {
            val candidate = startOfDay(today.clone() as Calendar)
            candidate.set(Calendar.MONTH, origin.get(Calendar.MONTH))
            val maxDay = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
            candidate.set(Calendar.DAY_OF_MONTH, origin.get(Calendar.DAY_OF_MONTH).coerceAtMost(maxDay))
            if (candidate.timeInMillis < today.timeInMillis) {
                candidate.add(Calendar.YEAR, 1)
            }
            candidate
        }
        else -> if (target.timeInMillis >= today.timeInMillis) target else null
    }
}

private fun parseIsoDate(iso: String): Calendar? {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val date = sdf.parse(iso.trim()) ?: return null
        Calendar.getInstance().apply { time = date }
    } catch (_: Exception) {
        null
    }
}

private fun startOfDay(cal: Calendar): Calendar {
    return (cal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}

private fun daysBetween(start: Calendar, end: Calendar): Long {
    val diff = (end.timeInMillis - start.timeInMillis).coerceAtLeast(0L)
    return diff / (24L * 60L * 60L * 1000L)
}

fun haversineKm(a: PartnerLocation, b: PartnerLocation): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
    return 2 * earthRadiusKm * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun formatShortTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Just now"
    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
    return sdf.format(date)
}

fun formatShortDate(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Today"
    val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
    return sdf.format(date)
}

fun encodeBitmapToCompactBase64(original: Bitmap, maxDim: Int = 640): String? {
    return try {
        val scale = minOf(
            maxDim.toFloat() / original.width.coerceAtLeast(1),
            maxDim.toFloat() / original.height.coerceAtLeast(1),
            1f
        )
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, targetW, targetH, true)
        } else {
            original
        }
        val out = ByteArrayOutputStream()
        var quality = 78
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        while (out.size() > 190_000 && quality > 35) {
            out.reset()
            quality -= 12
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (base64.length <= 300_000) base64 else null
    } catch (_: Exception) {
        null
    }
}

fun encodeUriToCompactBase64(context: Context, uri: Uri, maxDim: Int = 640): String? {
    return try {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        val original = stream.use { BitmapFactory.decodeStream(it) } ?: return null
        encodeBitmapToCompactBase64(original, maxDim)
    } catch (_: Exception) {
        null
    }
}

fun decodeBase64ToBitmap(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}
