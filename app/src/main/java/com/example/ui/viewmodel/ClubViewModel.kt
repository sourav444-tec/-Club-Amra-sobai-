package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ClubEvent
import com.example.data.model.ClubMember
import com.example.data.model.ClubSpot
import com.example.data.model.EventRegistration
import com.example.data.model.GalleryItem
import com.example.data.model.MemberRequest
import com.example.data.repository.ClubRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class UserCoordinates(
    val latitude: Double,
    val longitude: Double
)

@OptIn(ExperimentalCoroutinesApi::class)
class ClubViewModel(
    private val repository: ClubRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(
        currentUserEmail.equals(ClubRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
    )
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isActionInProgress = MutableStateFlow(false)
    val isActionInProgress: StateFlow<Boolean> = _isActionInProgress.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _focusedSpotId = MutableStateFlow<String?>(null)
    val focusedSpotId: StateFlow<String?> = _focusedSpotId.asStateFlow()

    private val _userLocation = MutableStateFlow<UserCoordinates?>(null)
    val userLocation: StateFlow<UserCoordinates?> = _userLocation.asStateFlow()

    init {
        viewModelScope.launch {
            val admin = repository.checkIsAdmin(currentUserId, currentUserEmail)
            _isAdmin.value = admin
            if (admin) {
                repository.seedInitialClubDataIfNeeded(
                    adminUid = currentUserId,
                    adminName = currentUserName,
                    adminEmail = currentUserEmail
                )
            }
        }
    }

    val membersState: StateFlow<UiState<List<ClubMember>>> =
        repository.observeMembers().toUiState("members")

    val spotsState: StateFlow<UiState<List<ClubSpot>>> =
        repository.observeClubSpots().toUiState("club spots")

    val eventsState: StateFlow<UiState<List<ClubEvent>>> =
        repository.observeEvents().toUiState("events")

    val galleryState: StateFlow<UiState<List<GalleryItem>>> =
        repository.observeGalleryItems().toUiState("gallery")

    val myRegistrationsState: StateFlow<UiState<List<EventRegistration>>> =
        repository.observeMyRegistrations(currentUserId).toUiState("registrations")

    val myMemberRequestState: StateFlow<UiState<MemberRequest?>> =
        repository.observeMyMemberRequest(currentUserId).toUiState("membership request")

    val adminMemberRequestsState: StateFlow<UiState<List<MemberRequest>>> =
        isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllMemberRequestsForAdmin()
            } else {
                flowOf(emptyList())
            }
        }.toUiState("member requests")

    val adminAllRegistrationsState: StateFlow<UiState<List<EventRegistration>>> =
        isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllRegistrationsForAdmin()
            } else {
                flowOf(emptyList())
            }
        }.toUiState("event registrations")

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun setFocusedSpot(spotId: String?) {
        _focusedSpotId.value = spotId
    }

    fun updateUserLocation(latitude: Double, longitude: Double) {
        _userLocation.value = UserCoordinates(latitude, longitude)
    }

    fun submitMemberRequest(
        applicantName: String,
        circle: String,
        specialty: String,
        motivation: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.submitMemberRequest(
                applicantName = applicantName,
                applicantEmail = currentUserEmail.ifBlank { "member@mosaicclub.org" },
                circle = circle,
                specialty = specialty,
                motivation = motivation
            )
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Membership request submitted for admin review.")
                    onComplete()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not submit request.")
                }
            )
        }
    }

    fun reviewMemberRequest(
        request: MemberRequest,
        approve: Boolean,
        adminNote: String = ""
    ) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.reviewMemberRequest(request, approve, adminNote)
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    val verb = if (approve) "approved and added to directory" else "declined"
                    _snackbarMessages.tryEmit("${request.applicantName} $verb.")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to update request.")
                }
            )
        }
    }

    fun registerForEvent(event: ClubEvent, guestCount: Long = 1L) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.registerForEvent(
                event = event,
                attendeeName = currentUserName,
                attendeeEmail = currentUserEmail,
                guestCount = guestCount
            )
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Spot reserved for ${event.title}!")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Registration failed.")
                }
            )
        }
    }

    fun cancelRegistration(event: ClubEvent) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.cancelEventRegistration(event.id)
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Registration cancelled for ${event.title}.")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not cancel registration.")
                }
            )
        }
    }

    fun toggleAttendeeCheckIn(registration: EventRegistration) {
        viewModelScope.launch {
            val result = repository.toggleAttendeeCheckIn(registration)
            result.fold(
                onSuccess = {
                    val msg = if (registration.status == "checked_in") {
                        "${registration.attendeeName} marked registered"
                    } else {
                        "${registration.attendeeName} checked in"
                    }
                    _snackbarMessages.tryEmit(msg)
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Check-in update failed.")
                }
            )
        }
    }

    fun createEvent(
        title: String,
        category: String,
        description: String,
        spot: ClubSpot,
        dateLabel: String,
        daysFromNow: Int,
        capacity: Long,
        coverKey: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val eventMillis = System.currentTimeMillis() + daysFromNow.coerceAtLeast(1) * 86_400_000L
            val result = repository.createEvent(
                title = title,
                category = category,
                description = description,
                spot = spot,
                hostName = currentUserName.ifBlank { "Club Organizer" },
                dateLabel = dateLabel,
                eventDateMillis = eventMillis,
                capacity = capacity,
                coverKey = coverKey
            )
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Event \"$title\" published!")
                    onComplete()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not create event.")
                }
            )
        }
    }

    fun createClubSpot(
        name: String,
        category: String,
        address: String,
        description: String,
        meetingSchedule: String,
        latitude: Double,
        longitude: Double,
        capacity: Long,
        amenities: List<String>,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.createClubSpot(
                name = name,
                category = category,
                address = address,
                description = description,
                meetingSchedule = meetingSchedule,
                latitude = latitude,
                longitude = longitude,
                capacity = capacity,
                amenities = amenities
            )
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Meeting spot \"$name\" added to map!")
                    onComplete()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not add meeting spot.")
                }
            )
        }
    }

    fun shareGalleryItem(
        title: String,
        caption: String,
        mediaType: String,
        mediaKey: String,
        mediaUrl: String,
        eventTitle: String,
        activityDate: String,
        durationLabel: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isActionInProgress.value = true
            val result = repository.shareGalleryItem(
                title = title,
                caption = caption,
                mediaType = mediaType,
                mediaKey = mediaKey,
                mediaUrl = mediaUrl,
                eventTitle = eventTitle,
                activityDate = activityDate,
                photographerName = currentUserName.ifBlank { "Club Member" },
                durationLabel = durationLabel
            )
            _isActionInProgress.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Added to club activity gallery!")
                    onComplete()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to share item.")
                }
            )
        }
    }

    fun deleteGalleryItem(item: GalleryItem) {
        viewModelScope.launch {
            val result = repository.deleteGalleryItem(item.id)
            result.fold(
                onSuccess = { _snackbarMessages.tryEmit("Removed from gallery.") },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not delete item.")
                }
            )
        }
    }

    private companion object {
        const val TAG = "ClubViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
