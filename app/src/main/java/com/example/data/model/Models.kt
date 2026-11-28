package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class MemberRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val applicantName: String = "",
    val applicantEmail: String = "",
    val circle: String = "Music & Dance",
    val specialty: String = "",
    val motivation: String = "",
    val status: String = "pending",
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClubMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val circle: String = "Music & Dance",
    val roleTitle: String = "Member",
    val specialty: String = "",
    val bio: String = "",
    val cityArea: String = "",
    val visibility: String = "club",
    val status: String = "active",
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClubSpot(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "Pavilion",
    val address: String = "",
    val description: String = "",
    val meetingSchedule: String = "",
    val latitude: Double = 37.7749,
    val longitude: Double = -122.4194,
    val capacity: Long = 40L,
    val amenities: List<String> = emptyList(),
    val visibility: String = "club",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClubEvent(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "Music & Dance",
    val description: String = "",
    val spotId: String = "",
    val spotName: String = "",
    val hostName: String = "",
    val eventDateMillis: Long = 0L,
    val dateLabel: String = "",
    val capacity: Long = 30L,
    val registeredCount: Long = 0L,
    val status: String = "upcoming",
    val visibility: String = "club",
    val coverKey: String = "folk_night",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EventRegistration(
    @DocumentId val id: String = "",
    val eventId: String = "",
    val eventTitle: String = "",
    val userId: String = "",
    val attendeeName: String = "",
    val attendeeEmail: String = "",
    val guestCount: Long = 1L,
    val status: String = "registered",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GalleryItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val caption: String = "",
    val mediaType: String = "photo",
    val mediaKey: String = "",
    val mediaUrl: String = "",
    val eventTitle: String = "",
    val activityDate: String = "",
    val photographerName: String = "",
    val durationLabel: String = "",
    val visibility: String = "club",
    val uploadedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object ClubCircles {
    val all = listOf(
        "Music & Dance",
        "Crafts & Arts",
        "Culinary",
        "Literature",
        "Leadership"
    )
}
