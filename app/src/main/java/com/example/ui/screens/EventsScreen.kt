package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ClubCircles
import com.example.data.model.ClubEvent
import com.example.data.model.ClubSpot
import com.example.data.model.EventRegistration
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.resolveClubDrawable
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageDeep
import com.example.ui.theme.SageTeal
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    eventsState: UiState<List<ClubEvent>>,
    spotsState: UiState<List<ClubSpot>>,
    registrationsState: UiState<List<EventRegistration>>,
    isAdmin: Boolean,
    isActionInProgress: Boolean,
    onRegister: (ClubEvent, Long) -> Unit,
    onCancelRegistration: (ClubEvent) -> Unit,
    onOpenSpotOnMap: (String) -> Unit,
    onCreateEvent: (
        title: String,
        category: String,
        description: String,
        spot: ClubSpot,
        dateLabel: String,
        daysFromNow: Int,
        capacity: Long,
        coverKey: String,
        onComplete: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Upcoming, 1 = Past
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedEvent by remember { mutableStateOf<ClubEvent?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val registrationsByEventId = remember(registrationsState) {
        when (registrationsState) {
            is UiState.Success -> registrationsState.data.associateBy { it.eventId }
            else -> emptyMap()
        }
    }
    val spots = remember(spotsState) {
        (spotsState as? UiState.Success)?.data ?: emptyList()
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (eventsState) {
            is UiState.Loading -> LoadingStateView("Loading cultural gatherings...")
            is UiState.Error -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyOrErrorCard(
                    icon = Icons.Default.ErrorOutline,
                    title = "Unable to load events",
                    subtitle = eventsState.message,
                    isError = true
                )
            }
            is UiState.Success -> {
                val filteredEvents = remember(eventsState.data, selectedTab, selectedCategory) {
                    eventsState.data.filter { event ->
                        val tabMatches = if (selectedTab == 0) {
                            event.status == "upcoming"
                        } else {
                            event.status != "upcoming"
                        }
                        val categoryMatches = selectedCategory == "All" || event.category == selectedCategory
                        tabMatches && categoryMatches
                    }
                }
                val categories = listOf("All") + ClubCircles.all.filter { it != "Leadership" } + "Festival"

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        HeroSeasonBanner(
                            upcomingCount = eventsState.data.count { it.status == "upcoming" },
                            myRsvpCount = registrationsByEventId.size
                        )
                    }

                    item {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("events_status_toggle")
                        ) {
                            listOf("Upcoming", "Past Activities").forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2)
                                ) {
                                    Text(label)
                                }
                            }
                        }
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories) { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = { selectedCategory = category },
                                    label = { Text(category) }
                                )
                            }
                        }
                    }

                    if (filteredEvents.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Default.Event,
                                title = "No events in this view",
                                subtitle = "Try another category filter or check back soon for new cultural gatherings."
                            )
                        }
                    } else {
                        items(filteredEvents, key = { it.id }) { event ->
                            val registration = registrationsByEventId[event.id]
                            EventCard(
                                event = event,
                                isRegistered = registration != null,
                                isActionInProgress = isActionInProgress,
                                onCardClick = { selectedEvent = event },
                                onRsvpClick = { onRegister(event, 1L) },
                                onCancelClick = { onCancelRegistration(event) },
                                onSpotClick = { onOpenSpotOnMap(event.spotId) }
                            )
                        }
                    }
                }
            }
        }

        if (isAdmin && spots.isNotEmpty()) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("create_event_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create new cultural event")
            }
        }
    }

    selectedEvent?.let { event ->
        val reg = registrationsByEventId[event.id]
        ModalBottomSheet(onDismissRequest = { selectedEvent = null }) {
            EventDetailSheet(
                event = event,
                registration = reg,
                isActionInProgress = isActionInProgress,
                onRegister = { guests ->
                    onRegister(event, guests)
                    selectedEvent = null
                },
                onCancel = {
                    onCancelRegistration(event)
                    selectedEvent = null
                },
                onOpenMap = {
                    val spotId = event.spotId
                    selectedEvent = null
                    onOpenSpotOnMap(spotId)
                }
            )
        }
    }

    if (showCreateDialog && spots.isNotEmpty()) {
        CreateEventDialog(
            spots = spots,
            isSubmitting = isActionInProgress,
            onDismiss = { showCreateDialog = false },
            onSubmit = { title, cat, desc, spot, dateLabel, days, cap, coverKey ->
                onCreateEvent(title, cat, desc, spot, dateLabel, days, cap, coverKey) {
                    showCreateDialog = false
                }
            }
        )
    }
}

@Composable
private fun HeroSeasonBanner(upcomingCount: Int, myRsvpCount: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(MaterialTheme.shapes.large)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_cultural_club),
            contentDescription = "MosaicClub seasonal showcase",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            DeepIndigo.copy(alpha = 0.92f),
                            DeepIndigo.copy(alpha = 0.45f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPill(
                label = "WINTER HERITAGE SEASON",
                containerColor = SaffronGold,
                contentColor = DeepIndigo
            )
            Column {
                Text(
                    text = "Gatherings & Workshops",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$upcomingCount upcoming events · $myRsvpCount reserved by you",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }
    }
}

@Composable
private fun EventCard(
    event: ClubEvent,
    isRegistered: Boolean,
    isActionInProgress: Boolean,
    onCardClick: () -> Unit,
    onRsvpClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSpotClick: () -> Unit
) {
    val fillRatio = if (event.capacity > 0) {
        (event.registeredCount.toFloat() / event.capacity.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isFull = event.registeredCount >= event.capacity

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick)
            .testTag("event_card_${event.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Image(
                    painter = painterResource(id = resolveClubDrawable(event.coverKey)),
                    contentDescription = event.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    StatusPill(
                        label = event.category,
                        containerColor = DeepIndigo.copy(alpha = 0.88f),
                        contentColor = Color.White
                    )
                    if (isRegistered) {
                        StatusPill(
                            label = "Registered",
                            containerColor = SageContainer,
                            contentColor = SageDeep
                        )
                    }
                }
                Text(
                    text = event.dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSpotClick)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "View meeting spot on map",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = event.spotName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${event.registeredCount} / ${event.capacity} spots filled",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Host: ${event.hostName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { fillRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isFull) MaterialTheme.colorScheme.error else SageTeal
                    )
                }

                if (event.status == "upcoming") {
                    Spacer(modifier = Modifier.height(4.dp))
                    if (isRegistered) {
                        OutlinedButton(
                            onClick = onCancelClick,
                            enabled = !isActionInProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cancel_rsvp_${event.id}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Registered · Cancel Seat")
                        }
                    } else {
                        Button(
                            onClick = onRsvpClick,
                            enabled = !isActionInProgress && !isFull,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rsvp_button_${event.id}")
                        ) {
                            Text(if (isFull) "Event Full" else "Register for Event")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventDetailSheet(
    event: ClubEvent,
    registration: EventRegistration?,
    isActionInProgress: Boolean,
    onRegister: (Long) -> Unit,
    onCancel: () -> Unit,
    onOpenMap: () -> Unit
) {
    var guestCount by remember { mutableIntStateOf(1) }
    val isFull = event.registeredCount >= event.capacity

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = event.title, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text = event.dateLabel, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                text = "Hosted by ${event.hostName} · ${event.registeredCount}/${event.capacity} registered",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Text(
            text = event.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedButton(
            onClick = onOpenMap,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Locate ${event.spotName} on Map")
        }

        if (event.status == "upcoming") {
            if (registration != null) {
                Surface(
                    color = SageContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "You are registered (${registration.guestCount} seat${if (registration.guestCount > 1) "s" else ""}). Status: ${registration.status}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SageDeep,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isActionInProgress,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Registration")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Party size:", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..3).forEach { count ->
                            FilterChip(
                                selected = guestCount == count,
                                onClick = { guestCount = count },
                                label = { Text("$count") }
                            )
                        }
                    }
                }
                Button(
                    onClick = { onRegister(guestCount.toLong()) },
                    enabled = !isActionInProgress && !isFull,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isFull) "Capacity Reached" else "Confirm Registration")
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CreateEventDialog(
    spots: List<ClubSpot>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        category: String,
        description: String,
        spot: ClubSpot,
        dateLabel: String,
        daysFromNow: Int,
        capacity: Long,
        coverKey: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Music & Dance") }
    var description by remember { mutableStateOf("") }
    var selectedSpot by remember { mutableStateOf(spots.first()) }
    var dateLabel by remember { mutableStateOf("Sat, Dec 26 · 6:00 PM") }
    var capacityText by remember { mutableStateOf("40") }

    val coverKey = when (category) {
        "Crafts & Arts" -> "craft_workshop"
        "Culinary" -> "heritage_feast"
        "Music & Dance", "Festival" -> "folk_night"
        else -> "hero_courtyard"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish Cultural Event") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Music & Dance", "Crafts & Arts", "Culinary", "Literature", "Festival")) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                Text("Meeting Spot", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(spots) { spot ->
                        FilterChip(
                            selected = selectedSpot.id == spot.id,
                            onClick = { selectedSpot = spot },
                            label = { Text(spot.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it },
                    label = { Text("Date & Time Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = capacityText,
                    onValueChange = { capacityText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Max Capacity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cap = capacityText.toLongOrNull()?.coerceIn(1L, 5000L) ?: 30L
                    onSubmit(title, category, description, selectedSpot, dateLabel, 10, cap, coverKey)
                },
                enabled = !isSubmitting && title.trim().length >= 2 && description.trim().length >= 5
            ) {
                Text("Publish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
