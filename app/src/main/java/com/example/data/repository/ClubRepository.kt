package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ClubEvent
import com.example.data.model.ClubMember
import com.example.data.model.ClubSpot
import com.example.data.model.EventRegistration
import com.example.data.model.GalleryItem
import com.example.data.model.MemberRequest
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ClubRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "souravsanyal58231@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun checkIsAdmin(userId: String, email: String?): Boolean {
        if (userId.isBlank()) return false
        if (email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) return true
        return try {
            val doc = db.collection("admins").document(userId).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/$userId")
            false
        }
    }

    fun observeMembers(): Flow<List<ClubMember>> =
        db.collection("members")
            .whereEqualTo("visibility", "club")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ClubMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.displayName.lowercase() }
            }
            .catch { error ->
                logStreamErrorIfActive(error, "members")
                throw error
            }

    fun observeClubSpots(): Flow<List<ClubSpot>> =
        db.collection("club_spots")
            .whereEqualTo("visibility", "club")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ClubSpot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logStreamErrorIfActive(error, "club_spots")
                throw error
            }

    fun observeEvents(): Flow<List<ClubEvent>> =
        db.collection("events")
            .whereEqualTo("visibility", "club")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ClubEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.eventDateMillis }
            }
            .catch { error ->
                logStreamErrorIfActive(error, "events")
                throw error
            }

    fun observeGalleryItems(): Flow<List<GalleryItem>> =
        db.collection("gallery_items")
            .whereEqualTo("visibility", "club")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GalleryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logStreamErrorIfActive(error, "gallery_items")
                throw error
            }

    fun observeMyRegistrations(userId: String): Flow<List<EventRegistration>> =
        db.collection("event_registrations")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(EventRegistration::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(error, "event_registrations")
                throw error
            }

    fun observeAllRegistrationsForAdmin(): Flow<List<EventRegistration>> = flow {
        val uid = requireUserId()
        db.collection("event_registrations")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(EventRegistration::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (auth.currentUser?.uid == uid) {
                    logStreamErrorIfActive(error, "event_registrations")
                }
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMyMemberRequest(userId: String): Flow<MemberRequest?> =
        db.collection("member_requests")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MemberRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
            }
            .catch { error ->
                logStreamErrorIfActive(error, "member_requests/$userId")
                throw error
            }

    fun observeAllMemberRequestsForAdmin(): Flow<List<MemberRequest>> = flow {
        val uid = requireUserId()
        db.collection("member_requests")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MemberRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (auth.currentUser?.uid == uid) {
                    logStreamErrorIfActive(error, "member_requests")
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun submitMemberRequest(
        applicantName: String,
        applicantEmail: String,
        circle: String,
        specialty: String,
        motivation: String
    ): Result<Unit> {
        var docPath = "member_requests"
        return try {
            val uid = requireUserId()
            val cleanName = applicantName.trim().take(80)
            val cleanEmail = applicantEmail.trim().take(120)
            val cleanCircle = circle.trim().take(50)
            val cleanSpecialty = specialty.trim().take(100)
            val cleanMotivation = motivation.trim().take(400)
            require(cleanName.length >= 2) { "Please enter your name (at least 2 characters)." }
            require(cleanEmail.length >= 3) { "Valid email is required." }
            require(cleanSpecialty.length >= 2) { "Please share your cultural craft or interest." }
            require(cleanMotivation.length >= 5) { "Please write a brief note about why you'd like to join." }

            val docRef = db.collection("member_requests").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists() && existing.getString("status") == "declined") {
                docRef.update(
                    mapOf(
                        "applicantName" to cleanName,
                        "circle" to cleanCircle,
                        "specialty" to cleanSpecialty,
                        "motivation" to cleanMotivation,
                        "status" to "pending",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "applicantName" to cleanName,
                        "applicantEmail" to cleanEmail,
                        "circle" to cleanCircle,
                        "specialty" to cleanSpecialty,
                        "motivation" to cleanMotivation,
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reviewMemberRequest(
        request: MemberRequest,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val docPath = "member_requests/${request.id}"
        return try {
            requireUserId()
            require(request.id.isNotBlank()) { "Request ID cannot be blank." }
            val cleanNote = adminNote.trim().take(250)
            val reqRef = db.collection("member_requests").document(request.id)
            val memberRef = db.collection("members").document(request.userId)
            val existingMember = if (approve) memberRef.get().await().exists() else false

            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to if (approve) "approved" else "declined",
                    "adminNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (approve) {
                if (existingMember) {
                    batch.update(
                        memberRef,
                        mapOf(
                            "displayName" to request.applicantName.take(80),
                            "circle" to request.circle.take(50),
                            "specialty" to request.specialty.take(100),
                            "bio" to request.motivation.take(400),
                            "status" to "active",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        memberRef,
                        mapOf(
                            "userId" to request.userId,
                            "displayName" to request.applicantName.take(80),
                            "circle" to request.circle.take(50),
                            "roleTitle" to "Member",
                            "specialty" to request.specialty.take(100),
                            "bio" to request.motivation.take(400),
                            "cityArea" to "Community Member",
                            "visibility" to "club",
                            "status" to "active",
                            "joinedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun registerForEvent(
        event: ClubEvent,
        attendeeName: String,
        attendeeEmail: String,
        guestCount: Long = 1L
    ): Result<Unit> {
        var docPath = "event_registrations"
        return try {
            val uid = requireUserId()
            require(event.id.isNotBlank()) { "Event ID missing." }
            require(event.status == "upcoming") { "Registrations are only open for upcoming events." }
            require(event.registeredCount < event.capacity) { "This event has reached full capacity." }

            val regId = "${event.id}_$uid"
            val regRef = db.collection("event_registrations").document(regId)
            docPath = regRef.path
            val existingReg = regRef.get().await()
            if (existingReg.exists()) {
                return Result.success(Unit)
            }

            val eventRef = db.collection("events").document(event.id)
            val cleanName = attendeeName.ifBlank { "Club Member" }.trim().take(80)
            val cleanEmail = attendeeEmail.ifBlank { "member@mosaicclub.org" }.trim().take(120)
            val boundedGuests = guestCount.coerceIn(1L, 5L)

            val batch = db.batch()
            batch.set(
                regRef,
                mapOf(
                    "eventId" to event.id,
                    "eventTitle" to event.title.take(100),
                    "userId" to uid,
                    "attendeeName" to cleanName,
                    "attendeeEmail" to cleanEmail,
                    "guestCount" to boundedGuests,
                    "status" to "registered",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                eventRef,
                mapOf(
                    "registeredCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelEventRegistration(eventId: String): Result<Unit> {
        var docPath = "event_registrations"
        return try {
            val uid = requireUserId()
            val regId = "${eventId}_$uid"
            val regRef = db.collection("event_registrations").document(regId)
            docPath = regRef.path
            val existingReg = regRef.get().await()
            if (!existingReg.exists()) {
                return Result.success(Unit)
            }
            val eventRef = db.collection("events").document(eventId)
            val batch = db.batch()
            batch.delete(regRef)
            batch.update(
                eventRef,
                mapOf(
                    "registeredCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAttendeeCheckIn(registration: EventRegistration): Result<Unit> {
        val docPath = "event_registrations/${registration.id}"
        return try {
            requireUserId()
            val nextStatus = if (registration.status == "checked_in") "registered" else "checked_in"
            db.collection("event_registrations").document(registration.id)
                .update(
                    mapOf(
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createEvent(
        title: String,
        category: String,
        description: String,
        spot: ClubSpot,
        hostName: String,
        dateLabel: String,
        eventDateMillis: Long,
        capacity: Long,
        coverKey: String
    ): Result<Unit> {
        val id = "evt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docPath = "events/$id"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanDesc = description.trim().take(800)
            require(cleanTitle.length >= 2) { "Event title must be at least 2 characters." }
            require(cleanDesc.length >= 5) { "Please provide a brief event description." }
            require(spot.id.isNotBlank()) { "Please select a valid meeting spot." }

            db.collection("events").document(id)
                .set(
                    mapOf(
                        "title" to cleanTitle,
                        "category" to category.trim().take(40),
                        "description" to cleanDesc,
                        "spotId" to spot.id,
                        "spotName" to spot.name.take(80),
                        "hostName" to hostName.ifBlank { "Club Organizer" }.trim().take(80),
                        "eventDateMillis" to eventDateMillis,
                        "dateLabel" to dateLabel.trim().take(60),
                        "capacity" to capacity.coerceIn(1L, 5000L),
                        "registeredCount" to 0L,
                        "status" to "upcoming",
                        "visibility" to "club",
                        "coverKey" to coverKey.take(80),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createClubSpot(
        name: String,
        category: String,
        address: String,
        description: String,
        meetingSchedule: String,
        latitude: Double,
        longitude: Double,
        capacity: Long,
        amenities: List<String>
    ): Result<Unit> {
        val id = "spot_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docPath = "club_spots/$id"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanAddress = address.trim().take(150)
            require(cleanName.length >= 2) { "Spot name must be at least 2 characters." }
            require(cleanAddress.length >= 3) { "Address must be at least 3 characters." }

            db.collection("club_spots").document(id)
                .set(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.trim().take(40),
                        "address" to cleanAddress,
                        "description" to description.trim().take(400),
                        "meetingSchedule" to meetingSchedule.ifBlank { "Weekly Club Meetups" }.trim().take(100),
                        "latitude" to latitude.coerceIn(-89.9, 89.9),
                        "longitude" to longitude.coerceIn(-179.9, 179.9),
                        "capacity" to capacity.coerceIn(1L, 5000L),
                        "amenities" to amenities.take(10),
                        "visibility" to "club",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun shareGalleryItem(
        title: String,
        caption: String,
        mediaType: String,
        mediaKey: String,
        mediaUrl: String,
        eventTitle: String,
        activityDate: String,
        photographerName: String,
        durationLabel: String
    ): Result<Unit> {
        val id = "gal_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docPath = "gallery_items/$id"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.length >= 2) { "Title must be at least 2 characters." }
            val safeType = if (mediaType == "video") "video" else "photo"

            db.collection("gallery_items").document(id)
                .set(
                    mapOf(
                        "title" to cleanTitle,
                        "caption" to caption.trim().take(300),
                        "mediaType" to safeType,
                        "mediaKey" to mediaKey.take(80),
                        "mediaUrl" to mediaUrl.trim().take(500),
                        "eventTitle" to eventTitle.ifBlank { "MosaicClub Gathering" }.trim().take(100),
                        "activityDate" to activityDate.ifBlank { "Nov 2026" }.trim().take(40),
                        "photographerName" to photographerName.ifBlank { "Club Member" }.trim().take(80),
                        "durationLabel" to if (safeType == "video") durationLabel.ifBlank { "0:30" }.take(20) else "",
                        "visibility" to "club",
                        "uploadedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGalleryItem(itemId: String): Result<Unit> {
        val docPath = "gallery_items/$itemId"
        return try {
            requireUserId()
            db.collection("gallery_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedInitialClubDataIfNeeded(
        adminUid: String,
        adminName: String,
        adminEmail: String
    ) {
        try {
            val spotsSnapshot = db.collection("club_spots")
                .whereEqualTo("visibility", "club")
                .limit(1)
                .get()
                .await()
            if (!spotsSnapshot.isEmpty) return

            val nowMillis = System.currentTimeMillis()
            val dayMs = 86_400_000L

            // 1. Ensure admin doc + meeting spots exist first (events rule checks spot existence)
            val spotsBatch = db.batch()
            spotsBatch.set(
                db.collection("admins").document(adminUid),
                mapOf(
                    "userId" to adminUid,
                    "email" to adminEmail.ifBlank { BOOTSTRAP_ADMIN_EMAIL }.take(120),
                    "displayName" to adminName.ifBlank { "Club Admin" }.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val spots = listOf(
                "spot_lotus_courtyard" to mapOf(
                    "name" to "Lotus Courtyard Pavilion",
                    "category" to "Pavilion",
                    "address" to "350 Golden Gate Ave, Civic Cultural Plaza",
                    "description" to "Sunlit terracotta-arched courtyard where our music ensembles, evening poetry salons, and seasonal festivals gather.",
                    "meetingSchedule" to "Thu & Sat · 6:00 PM – 9:00 PM",
                    "latitude" to 37.7815,
                    "longitude" to -122.4158,
                    "capacity" to 80L,
                    "amenities" to listOf("Acoustic Stage", "Lantern Canopy", "Tea Samovar", "Step-Free Access"),
                    "visibility" to "club",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "spot_indigo_studio" to mapOf(
                    "name" to "Indigo Craft & Clay Studio",
                    "category" to "Studio",
                    "address" to "742 Valencia St, Mission Artisan Loft",
                    "description" to "Shared workshop equipped with wooden block-printing presses, natural dye vats, pottery wheels, and linen looms.",
                    "meetingSchedule" to "Wed & Sun · 2:00 PM – 5:30 PM",
                    "latitude" to 37.7611,
                    "longitude" to -122.4216,
                    "capacity" to 28L,
                    "amenities" to listOf("Pottery Wheels", "Indigo Vats", "Carving Tools", "Work Aprons"),
                    "visibility" to "club",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "spot_heritage_amphitheater" to mapOf(
                    "name" to "Presidio Heritage Amphitheater",
                    "category" to "Amphitheater",
                    "address" to "103 Montgomery St, Main Post Lawn",
                    "description" to "Open-air stone amphitheater framed by eucalyptus groves for folk dance rehearsals and heritage concerts.",
                    "meetingSchedule" to "Sun · 10:30 AM – 1:30 PM",
                    "latitude" to 37.8005,
                    "longitude" to -122.4585,
                    "capacity" to 120L,
                    "amenities" to listOf("Stone Seating", "PA Hookup", "Picnic Lawn"),
                    "visibility" to "club",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "spot_saffron_lounge" to mapOf(
                    "name" to "Saffron Tea & Book Salon",
                    "category" to "Lounge",
                    "address" to "518 Columbus Ave, North Beach",
                    "description" to "Intimate cultural reading room and culinary tasting table for multilingual literature circles and tea ceremonies.",
                    "meetingSchedule" to "Tue · 7:00 PM – 9:00 PM",
                    "latitude" to 37.8001,
                    "longitude" to -122.4092,
                    "capacity" to 24L,
                    "amenities" to listOf("Library Shelves", "Brass Tea Bar", "Quiet Acoustics"),
                    "visibility" to "club",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            spots.forEach { (id, data) ->
                spotsBatch.set(db.collection("club_spots").document(id), data)
            }
            spotsBatch.commit().await()

            // 2. Seed events, members, pending member requests, and past activity gallery
            val contentBatch = db.batch()

            val events = listOf(
                "evt_folk_oud" to mapOf(
                    "title" to "Winter Solstice Folk & Oud Night",
                    "category" to "Music & Dance",
                    "description" to "An intimate lantern-lit acoustic evening celebrating Anatolian, Persian, and South Asian folk melodies with open community storytelling.",
                    "spotId" to "spot_lotus_courtyard",
                    "spotName" to "Lotus Courtyard Pavilion",
                    "hostName" to "Rohan Deshmukh",
                    "eventDateMillis" to (nowMillis + 5 * dayMs),
                    "dateLabel" to "Sat, Dec 5 · 6:30 PM",
                    "capacity" to 50L,
                    "registeredCount" to 14L,
                    "status" to "upcoming",
                    "visibility" to "club",
                    "coverKey" to "folk_night",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "evt_indigo_print" to mapOf(
                    "title" to "Natural Indigo & Woodblock Workshop",
                    "category" to "Crafts & Arts",
                    "description" to "Learn hand-carved botanical block printing using fermented natural indigo vats on organic linen runners and scarves.",
                    "spotId" to "spot_indigo_studio",
                    "spotName" to "Indigo Craft & Clay Studio",
                    "hostName" to "Meera Krishnan",
                    "eventDateMillis" to (nowMillis + 9 * dayMs),
                    "dateLabel" to "Wed, Dec 9 · 3:00 PM",
                    "capacity" to 24L,
                    "registeredCount" to 18L,
                    "status" to "upcoming",
                    "visibility" to "club",
                    "coverKey" to "craft_workshop",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "evt_heritage_feast" to mapOf(
                    "title" to "Grand World Heritage Potluck Feast",
                    "category" to "Culinary",
                    "description" to "Bring a dish rooted in your family heritage, share the story behind the recipe, and enjoy spiced mint tea together.",
                    "spotId" to "spot_lotus_courtyard",
                    "spotName" to "Lotus Courtyard Pavilion",
                    "hostName" to "Leila Mansouri",
                    "eventDateMillis" to (nowMillis + 14 * dayMs),
                    "dateLabel" to "Sun, Dec 14 · 1:00 PM",
                    "capacity" to 70L,
                    "registeredCount" to 32L,
                    "status" to "upcoming",
                    "visibility" to "club",
                    "coverKey" to "heritage_feast",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "evt_poetry_tea" to mapOf(
                    "title" to "Translated Voices & Calligraphy Salon",
                    "category" to "Literature",
                    "description" to "Bilingual poetry readings paired with reed-pen calligraphy demonstrations and cardamom black tea.",
                    "spotId" to "spot_saffron_lounge",
                    "spotName" to "Saffron Tea & Book Salon",
                    "hostName" to "Tariq Al-Jamil",
                    "eventDateMillis" to (nowMillis + 19 * dayMs),
                    "dateLabel" to "Tue, Dec 19 · 7:00 PM",
                    "capacity" to 22L,
                    "registeredCount" to 9L,
                    "status" to "upcoming",
                    "visibility" to "club",
                    "coverKey" to "hero_courtyard",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "evt_autumn_lantern" to mapOf(
                    "title" to "Autumn Harvest Lantern Festival",
                    "category" to "Festival",
                    "description" to "Our annual twilight celebration featuring acoustic ensembles, clay lantern painting, and communal harvest dishes.",
                    "spotId" to "spot_heritage_amphitheater",
                    "spotName" to "Presidio Heritage Amphitheater",
                    "hostName" to adminName.ifBlank { "Club Organizer" }.take(80),
                    "eventDateMillis" to (nowMillis - 12 * dayMs),
                    "dateLabel" to "Nov 14, 2026 · Completed",
                    "capacity" to 90L,
                    "registeredCount" to 84L,
                    "status" to "completed",
                    "visibility" to "club",
                    "coverKey" to "folk_night",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            events.forEach { (id, data) ->
                contentBatch.set(db.collection("events").document(id), data)
            }

            val members = listOf(
                adminUid to mapOf(
                    "userId" to adminUid,
                    "displayName" to adminName.ifBlank { "Club Director" }.take(80),
                    "circle" to "Leadership",
                    "roleTitle" to "Club President",
                    "specialty" to "Cultural Programming & Archive",
                    "bio" to "Coordinating MosaicClub's seasonal festivals, artisan circles, and neighborhood cultural spaces.",
                    "cityArea" to "Civic Plaza",
                    "visibility" to "club",
                    "status" to "active",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "member_meera" to mapOf(
                    "userId" to "member_meera",
                    "displayName" to "Meera Krishnan",
                    "circle" to "Crafts & Arts",
                    "roleTitle" to "Circle Lead",
                    "specialty" to "Kalamkari & Indigo Block Printing",
                    "bio" to "Textile artist preserving hand-carved wooden block patterns and botanical indigo dyeing.",
                    "cityArea" to "Mission District",
                    "visibility" to "club",
                    "status" to "active",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "member_rohan" to mapOf(
                    "userId" to "member_rohan",
                    "displayName" to "Rohan Deshmukh",
                    "circle" to "Music & Dance",
                    "roleTitle" to "Ensemble Lead",
                    "specialty" to "Tabla, Oud & Acoustic Folk",
                    "bio" to "Percussionist bringing together cross-cultural acoustic musicians for monthly courtyard jams.",
                    "cityArea" to "Lower Haight",
                    "visibility" to "club",
                    "status" to "active",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "member_leila" to mapOf(
                    "userId" to "member_leila",
                    "displayName" to "Leila Mansouri",
                    "circle" to "Culinary",
                    "roleTitle" to "Feast Curator",
                    "specialty" to "Heritage Baking & Tea Ceremonies",
                    "bio" to "Collecting heirloom family recipes and hosting MosaicClub's seasonal potlucks.",
                    "cityArea" to "Inner Sunset",
                    "visibility" to "club",
                    "status" to "active",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "member_tariq" to mapOf(
                    "userId" to "member_tariq",
                    "displayName" to "Tariq Al-Jamil",
                    "circle" to "Literature",
                    "roleTitle" to "Salon Host",
                    "specialty" to "Translated Poetry & Reed Calligraphy",
                    "bio" to "Poet and calligrapher curating our bilingual reading nights at Saffron Tea Salon.",
                    "cityArea" to "North Beach",
                    "visibility" to "club",
                    "status" to "active",
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            members.forEach { (id, data) ->
                contentBatch.set(db.collection("members").document(id), data)
            }

            val pendingRequests = listOf(
                "req_amara" to mapOf(
                    "userId" to "req_amara",
                    "applicantName" to "Amara Okafor",
                    "applicantEmail" to "amara.okafor@example.org",
                    "circle" to "Crafts & Arts",
                    "specialty" to "Adire Tie-Dye & Ceramics",
                    "motivation" to "I would love to co-host a West African indigo resist-dyeing afternoon at the Indigo Studio.",
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "req_kenji" to mapOf(
                    "userId" to "req_kenji",
                    "applicantName" to "Kenji Takahashi",
                    "applicantEmail" to "kenji.t@example.org",
                    "circle" to "Music & Dance",
                    "specialty" to "Shamisen & Taiko Rhythm",
                    "motivation" to "Looking to collaborate with folk string players for the Winter Solstice concert.",
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "req_sofia" to mapOf(
                    "userId" to "req_sofia",
                    "applicantName" to "Sofia Mendoza",
                    "applicantEmail" to "sofia.mendoza@example.org",
                    "circle" to "Culinary",
                    "specialty" to "Heirloom Tamales & Cacao Drinks",
                    "motivation" to "Excited to share Oaxacan culinary traditions and join the heritage feast team.",
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            pendingRequests.forEach { (id, data) ->
                contentBatch.set(db.collection("member_requests").document(id), data)
            }

            val galleryItems = listOf(
                "gal_folk_stage" to mapOf(
                    "title" to "Lanterns & Acoustic Strings",
                    "caption" to "Full-house acoustic set under warm paper lanterns at Lotus Courtyard Pavilion.",
                    "mediaType" to "photo",
                    "mediaKey" to "folk_night",
                    "mediaUrl" to "",
                    "eventTitle" to "Autumn Harvest Lantern Festival",
                    "activityDate" to "Nov 14, 2026",
                    "photographerName" to "Rohan Deshmukh",
                    "durationLabel" to "",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "gal_indigo_table" to mapOf(
                    "title" to "First Press on Raw Linen",
                    "caption" to "Members stamping carved botanical motifs dipped in fermented natural indigo.",
                    "mediaType" to "photo",
                    "mediaKey" to "craft_workshop",
                    "mediaUrl" to "",
                    "eventTitle" to "October Textile Printing Lab",
                    "activityDate" to "Oct 26, 2026",
                    "photographerName" to "Meera Krishnan",
                    "durationLabel" to "",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "gal_feast_table" to mapOf(
                    "title" to "Harvest Table & Brass Kettle",
                    "caption" to "Twenty-four handmade dishes brought by members across six culinary traditions.",
                    "mediaType" to "photo",
                    "mediaKey" to "heritage_feast",
                    "mediaUrl" to "",
                    "eventTitle" to "Mid-Autumn Heritage Potluck",
                    "activityDate" to "Oct 12, 2026",
                    "photographerName" to "Leila Mansouri",
                    "durationLabel" to "",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "gal_courtyard_tea" to mapOf(
                    "title" to "Afternoon Tea & Tapestries",
                    "caption" to "Sunday afternoon open courtyard jam with woven kilims and mint tea.",
                    "mediaType" to "photo",
                    "mediaKey" to "hero_courtyard",
                    "mediaUrl" to "",
                    "eventTitle" to "Civic Courtyard Open House",
                    "activityDate" to "Sep 28, 2026",
                    "photographerName" to "Tariq Al-Jamil",
                    "durationLabel" to "",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "gal_video_festival" to mapOf(
                    "title" to "Festival Highlight Reel",
                    "caption" to "Recap clip from our twilight outdoor cultural showcase and lantern procession.",
                    "mediaType" to "video",
                    "mediaKey" to "folk_night",
                    "mediaUrl" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                    "eventTitle" to "Autumn Harvest Lantern Festival",
                    "activityDate" to "Nov 14, 2026",
                    "photographerName" to "Mosaic Media Crew",
                    "durationLabel" to "0:15",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "gal_video_craft" to mapOf(
                    "title" to "Behind the Scenes: Artisan Studio",
                    "caption" to "Short reel capturing studio preparations, ceramic glazing, and acoustic soundcheck.",
                    "mediaType" to "video",
                    "mediaKey" to "craft_workshop",
                    "mediaUrl" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
                    "eventTitle" to "October Textile Printing Lab",
                    "activityDate" to "Oct 26, 2026",
                    "photographerName" to "Meera Krishnan",
                    "durationLabel" to "0:15",
                    "visibility" to "club",
                    "uploadedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            galleryItems.forEach { (id, data) ->
                contentBatch.set(db.collection("gallery_items").document(id), data)
            }

            contentBatch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "seed_initial_club_data")
        }
    }

    private fun logStreamErrorIfActive(error: Throwable, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }
}
