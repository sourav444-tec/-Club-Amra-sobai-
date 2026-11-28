package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ClubCircles
import com.example.data.model.ClubMember
import com.example.data.model.MemberRequest
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MemberMonogramAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronDeep
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageDeep
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    membersState: UiState<List<ClubMember>>,
    myRequestState: UiState<MemberRequest?>,
    currentUserId: String,
    currentUserName: String,
    isAdmin: Boolean,
    isActionInProgress: Boolean,
    onSubmitJoinRequest: (
        name: String,
        circle: String,
        specialty: String,
        motivation: String,
        onComplete: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCircle by remember { mutableStateOf("All") }
    var selectedMember by remember { mutableStateOf<ClubMember?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }

    val myRequest = (myRequestState as? UiState.Success)?.data
    val isUserInDirectory = remember(membersState, currentUserId) {
        (membersState as? UiState.Success)?.data?.any { it.userId == currentUserId } == true
    }

    when (membersState) {
        is UiState.Loading -> LoadingStateView("Loading member directory...")
        is UiState.Error -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyOrErrorCard(
                icon = Icons.Default.ErrorOutline,
                title = "Directory unavailable",
                subtitle = membersState.message,
                isError = true
            )
        }
        is UiState.Success -> {
            val filteredMembers = remember(membersState.data, searchQuery, selectedCircle) {
                val query = searchQuery.trim().lowercase()
                membersState.data.filter { member ->
                    val circleOk = selectedCircle == "All" || member.circle == selectedCircle
                    val queryOk = query.isEmpty() ||
                        member.displayName.lowercase().contains(query) ||
                        member.specialty.lowercase().contains(query) ||
                        member.circle.lowercase().contains(query) ||
                        member.cityArea.lowercase().contains(query)
                    circleOk && queryOk
                }
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    MembershipStatusBanner(
                        isAdmin = isAdmin,
                        isApprovedMember = isUserInDirectory,
                        myRequest = myRequest,
                        totalMembers = membersState.data.size,
                        onApplyClick = { showJoinDialog = true }
                    )
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search artisans, musicians, circles...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search directory") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("directory_search_input")
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("All") + ClubCircles.all) { circle ->
                            FilterChip(
                                selected = selectedCircle == circle,
                                onClick = { selectedCircle = circle },
                                label = { Text(circle) }
                            )
                        }
                    }
                }

                if (filteredMembers.isEmpty()) {
                    item {
                        EmptyOrErrorCard(
                            icon = Icons.Default.Groups,
                            title = "No matching members",
                            subtitle = "Adjust your search or circle filter to discover club artists and organizers."
                        )
                    }
                } else {
                    items(filteredMembers, key = { it.id }) { member ->
                        MemberCard(
                            member = member,
                            onClick = { selectedMember = member }
                        )
                    }
                }
            }
        }
    }

    selectedMember?.let { member ->
        ModalBottomSheet(onDismissRequest = { selectedMember = null }) {
            MemberDetailSheet(member = member)
        }
    }

    if (showJoinDialog) {
        JoinClubDialog(
            initialName = myRequest?.applicantName ?: currentUserName,
            initialCircle = myRequest?.circle ?: "Crafts & Arts",
            initialSpecialty = myRequest?.specialty ?: "",
            initialMotivation = myRequest?.motivation ?: "",
            isSubmitting = isActionInProgress,
            onDismiss = { showJoinDialog = false },
            onSubmit = { name, circle, specialty, motivation ->
                onSubmitJoinRequest(name, circle, specialty, motivation) {
                    showJoinDialog = false
                }
            }
        )
    }
}

@Composable
private fun MembershipStatusBanner(
    isAdmin: Boolean,
    isApprovedMember: Boolean,
    myRequest: MemberRequest?,
    totalMembers: Int,
    onApplyClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Club Member Directory",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "$totalMembers active members across ${ClubCircles.all.size} cultural circles",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    isAdmin -> StatusPill(
                        label = "Club Admin",
                        containerColor = SaffronContainer,
                        contentColor = SaffronDeep
                    )
                    isApprovedMember || myRequest?.status == "approved" -> StatusPill(
                        label = "Approved Member",
                        containerColor = SageContainer,
                        contentColor = SageDeep
                    )
                    myRequest?.status == "pending" -> StatusPill(
                        label = "Pending Review",
                        containerColor = SaffronContainer,
                        contentColor = SaffronDeep
                    )
                    myRequest?.status == "declined" -> StatusPill(
                        label = "Declined",
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        contentColor = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (!isAdmin && !isApprovedMember) {
                when (myRequest?.status) {
                    "pending" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.HourglassTop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Your application for ${myRequest.circle} is awaiting admin approval.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    "declined" -> {
                        Text(
                            text = myRequest.adminNote?.takeIf { it.isNotBlank() }
                                ?: "Your previous request was declined. You can update and resubmit below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(
                            onClick = onApplyClick,
                            modifier = Modifier.testTag("resubmit_membership_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update & Resubmit Request")
                        }
                    }
                    null -> {
                        Button(
                            onClick = onApplyClick,
                            modifier = Modifier.testTag("apply_membership_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Request Club Membership")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberCard(
    member: ClubMember,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("member_card_${member.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MemberMonogramAvatar(name = member.displayName, circle = member.circle, size = 52.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (member.roleTitle != "Member") {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = member.roleTitle,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = "${member.roleTitle} · ${member.circle}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = member.specialty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (member.cityArea.isNotBlank()) {
                StatusPill(
                    label = member.cityArea,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MemberDetailSheet(member: ClubMember) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MemberMonogramAvatar(name = member.displayName, circle = member.circle, size = 64.dp)
            Column {
                Text(text = member.displayName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${member.roleTitle} · ${member.circle}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Specialty: ${member.specialty}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        if (member.cityArea.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Neighborhood: ${member.cityArea}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            text = member.bio.ifBlank { "Active cultural club contributor." },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun JoinClubDialog(
    initialName: String,
    initialCircle: String,
    initialSpecialty: String,
    initialMotivation: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, circle: String, specialty: String, motivation: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var circle by remember { mutableStateOf(initialCircle) }
    var specialty by remember { mutableStateOf(initialSpecialty) }
    var motivation by remember { mutableStateOf(initialMotivation) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join MosaicClub") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Cultural Circle", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ClubCircles.all.filter { it != "Leadership" }) { c ->
                        FilterChip(
                            selected = circle == c,
                            onClick = { circle = c },
                            label = { Text(c) }
                        )
                    }
                }
                OutlinedTextField(
                    value = specialty,
                    onValueChange = { specialty = it },
                    label = { Text("Craft, Instrument, or Interest") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = motivation,
                    onValueChange = { motivation = it },
                    label = { Text("Tell us why you'd like to join") },
                    minLines = 3,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name, circle, specialty, motivation) },
                enabled = !isSubmitting && name.trim().length >= 2 && specialty.trim().length >= 2 && motivation.trim().length >= 5
            ) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
