package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ClubEvent
import com.example.data.model.ClubMember
import com.example.data.model.EventRegistration
import com.example.data.model.MemberRequest
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MemberMonogramAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronDeep
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageDeep
import com.example.ui.theme.SageTeal
import com.example.ui.viewmodel.UiState

@Composable
fun AdminScreen(
    requestsState: UiState<List<MemberRequest>>,
    eventsState: UiState<List<ClubEvent>>,
    allRegistrationsState: UiState<List<EventRegistration>>,
    membersState: UiState<List<ClubMember>>,
    isActionInProgress: Boolean,
    onReviewRequest: (MemberRequest, Boolean, String) -> Unit,
    onToggleCheckIn: (EventRegistration) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Member Requests, 1 = Event Registrations

    val requests = (requestsState as? UiState.Success)?.data ?: emptyList()
    val pendingRequests = remember(requests) { requests.filter { it.status == "pending" } }
    val reviewedRequests = remember(requests) { requests.filter { it.status != "pending" } }
    val events = (eventsState as? UiState.Success)?.data ?: emptyList()
    val upcomingEvents = remember(events) { events.filter { it.status == "upcoming" } }
    val registrations = (allRegistrationsState as? UiState.Success)?.data ?: emptyList()
    val members = (membersState as? UiState.Success)?.data ?: emptyList()

    val totalUpcomingRsvps = remember(upcomingEvents) { upcomingEvents.sumOf { it.registeredCount } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                    Column {
                        Text("Admin Operations", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Approve member applications & track event check-ins",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminKpiCard(
                    label = "Pending Requests",
                    value = pendingRequests.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    label = "Upcoming RSVPs",
                    value = totalUpcomingRsvps.toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    label = "Directory Size",
                    value = members.size.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_section_toggle")
            ) {
                listOf(
                    "Requests (${pendingRequests.size})",
                    "Registrations (${upcomingEvents.size})"
                ).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedSection == index,
                        onClick = { selectedSection = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2)
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (selectedSection == 0) {
            when (requestsState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.height(220.dp)) { LoadingStateView("Loading applications...") }
                }
                is UiState.Error -> item {
                    EmptyOrErrorCard(
                        icon = Icons.Default.ErrorOutline,
                        title = "Cannot load requests",
                        subtitle = requestsState.message,
                        isError = true
                    )
                }
                is UiState.Success -> {
                    if (pendingRequests.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Default.HowToReg,
                                title = "All caught up!",
                                subtitle = "No pending membership applications right now."
                            )
                        }
                    } else {
                        items(pendingRequests, key = { it.id }) { req ->
                            PendingRequestCard(
                                request = req,
                                isActionInProgress = isActionInProgress,
                                onApprove = { note -> onReviewRequest(req, true, note) },
                                onDecline = { note -> onReviewRequest(req, false, note) }
                            )
                        }
                    }

                    if (reviewedRequests.isNotEmpty()) {
                        item {
                            Text(
                                text = "Recently Reviewed",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(reviewedRequests, key = { "rev_${it.id}" }) { req ->
                            ReviewedRequestRow(request = req)
                        }
                    }
                }
            }
        } else {
            when (eventsState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.height(220.dp)) { LoadingStateView("Loading event trackers...") }
                }
                is UiState.Error -> item {
                    EmptyOrErrorCard(
                        icon = Icons.Default.ErrorOutline,
                        title = "Cannot load events",
                        subtitle = eventsState.message,
                        isError = true
                    )
                }
                is UiState.Success -> {
                    if (upcomingEvents.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Default.EventAvailable,
                                title = "No upcoming events",
                                subtitle = "Create a cultural event in the Events tab to track registrations."
                            )
                        }
                    } else {
                        items(upcomingEvents, key = { it.id }) { event ->
                            val eventRegs = registrations.filter { it.eventId == event.id }
                            EventRegistrationTrackerCard(
                                event = event,
                                eventRegistrations = eventRegs,
                                onToggleCheckIn = onToggleCheckIn
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PendingRequestCard(
    request: MemberRequest,
    isActionInProgress: Boolean,
    onApprove: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_request_card_${request.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberMonogramAvatar(name = request.applicantName, circle = request.circle, size = 46.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = request.applicantName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = request.applicantEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = request.circle,
                    containerColor = SaffronContainer,
                    contentColor = SaffronDeep
                )
            }

            Text(
                text = "Specialty: ${request.specialty}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = request.motivation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Reviewer note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onDecline(note) },
                    enabled = !isActionInProgress,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("decline_request_${request.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Decline")
                }
                Button(
                    onClick = { onApprove(note) },
                    enabled = !isActionInProgress,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_request_${request.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approve")
                }
            }
        }
    }
}

@Composable
private fun ReviewedRequestRow(request: MemberRequest) {
    val approved = request.status == "approved"
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(request.applicantName, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${request.circle} · ${request.specialty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                label = if (approved) "Approved" else "Declined",
                containerColor = if (approved) SageContainer else MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                contentColor = if (approved) SageDeep else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun EventRegistrationTrackerCard(
    event: ClubEvent,
    eventRegistrations: List<EventRegistration>,
    onToggleCheckIn: (EventRegistration) -> Unit
) {
    val fillRatio = if (event.capacity > 0) {
        (event.registeredCount.toFloat() / event.capacity.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val checkedInCount = eventRegistrations.count { it.status == "checked_in" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_event_tracker_${event.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = event.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${event.dateLabel} · ${event.spotName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = "${event.registeredCount}/${event.capacity}",
                    containerColor = SageContainer,
                    contentColor = SageDeep
                )
            }

            LinearProgressIndicator(
                progress = { fillRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = SageTeal
            )

            if (eventRegistrations.isEmpty()) {
                Text(
                    text = "Live member RSVPs via app will appear here for check-in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Registered Attendees ($checkedInCount/${eventRegistrations.size} checked in)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                eventRegistrations.forEach { reg ->
                    val isCheckedIn = reg.status == "checked_in"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${reg.attendeeName} (${reg.guestCount} seat${if (reg.guestCount > 1) "s" else ""})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = reg.attendeeEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onToggleCheckIn(reg) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.HowToReg, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCheckedIn) "Checked In" else "Check In",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}
