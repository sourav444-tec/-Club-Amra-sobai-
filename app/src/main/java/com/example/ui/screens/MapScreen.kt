package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.ClubEvent
import com.example.data.model.ClubSpot
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDistanceLabel
import com.example.ui.components.haversineDistanceKm
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageDeep
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UserCoordinates
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapScreen(
    spotsState: UiState<List<ClubSpot>>,
    eventsState: UiState<List<ClubEvent>>,
    focusedSpotId: String?,
    userLocation: UserCoordinates?,
    isAdmin: Boolean,
    isActionInProgress: Boolean,
    onUpdateUserLocation: (Double, Double) -> Unit,
    onClearFocusedSpot: () -> Unit,
    onCreateSpot: (
        name: String,
        category: String,
        address: String,
        description: String,
        schedule: String,
        lat: Double,
        lng: Double,
        capacity: Long,
        amenities: List<String>,
        onComplete: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedSpotId by remember(focusedSpotId) { mutableStateOf(focusedSpotId) }
    var showAddSpotDialog by remember { mutableStateOf(false) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val fusedLocationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentLocation() {
        if (!hasLocationPermission) return
        val cts = CancellationTokenSource()
        fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                onUpdateUserLocation(loc.latitude, loc.longitude)
            }
        }
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    onUpdateUserLocation(loc.latitude, loc.longitude)
                }
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            fetchCurrentLocation()
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            fetchCurrentLocation()
        }
    }

    // Configure OSMDroid tile cache in app cache directory (no external storage permissions needed)
    remember(context) {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
    }

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(13.2)
            controller.setCenter(GeoPoint(37.7815, -122.4158))
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    when (spotsState) {
        is UiState.Loading -> LoadingStateView("Loading club meeting spots...")
        is UiState.Error -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyOrErrorCard(
                icon = Icons.Default.ErrorOutline,
                title = "Map unavailable",
                subtitle = spotsState.message,
                isError = true
            )
        }
        is UiState.Success -> {
            val spots = remember(spotsState.data, userLocation) {
                if (userLocation != null) {
                    spotsState.data.sortedBy {
                        haversineDistanceKm(
                            userLocation.latitude,
                            userLocation.longitude,
                            it.latitude,
                            it.longitude
                        )
                    }
                } else {
                    spotsState.data
                }
            }
            val selectedSpot = spots.find { it.id == selectedSpotId } ?: spots.firstOrNull()
            val allEvents = (eventsState as? UiState.Success)?.data ?: emptyList()

            LaunchedEffect(spots, selectedSpot?.id, userLocation) {
                mapView.overlays.clear()
                spots.forEach { spot ->
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(spot.latitude, spot.longitude)
                        title = spot.name
                        snippet = spot.meetingSchedule
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ ->
                            selectedSpotId = spot.id
                            mapView.controller.animateTo(GeoPoint(spot.latitude, spot.longitude))
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                }
                if (userLocation != null) {
                    val userMarker = Marker(mapView).apply {
                        position = GeoPoint(userLocation.latitude, userLocation.longitude)
                        title = "You are here"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    mapView.overlays.add(userMarker)
                }
                if (focusedSpotId != null && selectedSpot != null) {
                    mapView.controller.setZoom(15.0)
                    mapView.controller.animateTo(GeoPoint(selectedSpot.latitude, selectedSpot.longitude))
                    onClearFocusedSpot()
                }
                mapView.invalidate()
            }

            Column(modifier = modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    AndroidView(
                        factory = { mapView },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("interactive_club_map")
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${spots.size} Club Meeting Spots",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                if (hasLocationPermission) {
                                    fetchCurrentLocation()
                                    userLocation?.let { loc ->
                                        mapView.controller.setZoom(14.5)
                                        mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude))
                                    }
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("my_location_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Center on my location")
                        }

                        if (isAdmin) {
                            FloatingActionButton(
                                onClick = { showAddSpotDialog = true },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("add_spot_fab")
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = "Add meeting spot")
                            }
                        }
                    }
                }

                if (!hasLocationPermission) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Enable location to see distance to each venue",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }

                if (spots.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyOrErrorCard(
                            icon = Icons.Default.Place,
                            title = "No meeting spots added",
                            subtitle = "Club organizers can add studios, courtyards, and meeting venues here."
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(spots, key = { it.id }) { spot ->
                            val isSelected = selectedSpot?.id == spot.id
                            val distanceLabel = userLocation?.let { loc ->
                                formatDistanceLabel(
                                    haversineDistanceKm(loc.latitude, loc.longitude, spot.latitude, spot.longitude)
                                )
                            }
                            val spotUpcomingCount = allEvents.count { it.spotId == spot.id && it.status == "upcoming" }

                            Card(
                                modifier = Modifier
                                    .width(305.dp)
                                    .clickable {
                                        selectedSpotId = spot.id
                                        mapView.controller.setZoom(15.0)
                                        mapView.controller.animateTo(GeoPoint(spot.latitude, spot.longitude))
                                    }
                                    .testTag("spot_card_${spot.id}"),
                                shape = MaterialTheme.shapes.large,
                                border = if (isSelected) {
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(
                                            label = spot.category,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        if (distanceLabel != null) {
                                            StatusPill(
                                                label = distanceLabel,
                                                containerColor = SageContainer,
                                                contentColor = SageDeep
                                            )
                                        }
                                    }

                                    Text(
                                        text = spot.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = spot.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = spot.meetingSchedule,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (spot.amenities.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            spot.amenities.take(3).forEach { amenity ->
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    shape = MaterialTheme.shapes.small
                                                ) {
                                                    Text(
                                                        text = amenity,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$spotUpcomingCount upcoming · Cap ${spot.capacity}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val encodedName = Uri.encode(spot.name)
                                                val uri = Uri.parse("geo:${spot.latitude},${spot.longitude}?q=${spot.latitude},${spot.longitude}($encodedName)")
                                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                                if (intent.resolveActivity(context.packageManager) != null) {
                                                    context.startActivity(intent)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Directions", style = MaterialTheme.typography.labelMedium)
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

    if (showAddSpotDialog) {
        AddSpotDialog(
            isSubmitting = isActionInProgress,
            onDismiss = { showAddSpotDialog = false },
            onSubmit = { name, cat, address, desc, schedule, lat, lng, cap, amenities ->
                onCreateSpot(name, cat, address, desc, schedule, lat, lng, cap, amenities) {
                    showAddSpotDialog = false
                }
            }
        )
    }
}

@Composable
private fun AddSpotDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        category: String,
        address: String,
        description: String,
        schedule: String,
        lat: Double,
        lng: Double,
        capacity: Long,
        amenities: List<String>
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Studio") }
    var address by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("Fri · 5:30 PM – 8:00 PM") }
    var description by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf("37.7790") }
    var lngText by remember { mutableStateOf("-122.4290") }
    var capText by remember { mutableStateOf("35") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Club Meeting Spot") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Venue Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Pavilion", "Studio", "Amphitheater", "Lounge")) { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c) }
                        )
                    }
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address / Landmark") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = schedule,
                    onValueChange = { schedule = it },
                    label = { Text("Meeting Schedule") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = capText,
                    onValueChange = { capText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Capacity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Space Details") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.toDoubleOrNull() ?: 37.7790
                    val lng = lngText.toDoubleOrNull() ?: -122.4290
                    val cap = capText.toLongOrNull()?.coerceIn(1L, 5000L) ?: 35L
                    onSubmit(name, category, address, description, schedule, lat, lng, cap, listOf("Accessible", "Club Gear"))
                },
                enabled = !isSubmitting && name.trim().length >= 2 && address.trim().length >= 3
            ) {
                Text("Save Spot")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
