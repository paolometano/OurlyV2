package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AnniversaryItem
import com.example.data.CoupleSpace
import com.example.data.PartnerLocation
import com.example.data.UiState
import com.example.data.computeDaysTogether
import com.example.data.haversineKm
import com.example.data.nextOccurrenceDays
import com.example.data.todayIsoDate
import com.example.ui.components.EditorialCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.GeodesicMapCanvas
import com.example.ui.components.LoadingSection
import com.example.ui.components.OurlyEmptyState
import com.example.ui.components.OurlySubScreenTopBar
import com.example.ui.components.PartnerAvatar
import com.google.android.gms.location.LocationServices
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnniversariesScreen(
    space: CoupleSpace,
    anniversariesState: UiState<List<AnniversaryItem>>,
    onAddAnniversary: (title: String, dateIso: String, recurrence: String, note: String) -> Unit,
    onDeleteAnniversary: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showAddSheet by remember { mutableStateOf(false) }
    val daysSummary = computeDaysTogether(space.relationshipStartDate)

    Scaffold(
        topBar = { OurlySubScreenTopBar(title = "Anniversaries", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("anniversary_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add milestone")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Together since ${space.relationshipStartDate}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${String.format(Locale.US, "%,d", daysSummary.totalDays)} days",
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = daysSummary.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                when (anniversariesState) {
                    is UiState.Loading -> item { LoadingSection() }
                    is UiState.Error -> item { ErrorStateBanner(anniversariesState.message) }
                    is UiState.Success -> {
                        if (anniversariesState.data.isEmpty()) {
                            item {
                                OurlyEmptyState(
                                    title = "Celebrate your milestones",
                                    subtitle = "Add your anniversary, first trip, or monthly celebrations to keep countdowns right on Home.",
                                    icon = Icons.Rounded.Celebration,
                                    actionLabel = "Add Milestone",
                                    onAction = { showAddSheet = true }
                                )
                            }
                        } else {
                            items(anniversariesState.data, key = { it.id }) { item ->
                                val daysAway = nextOccurrenceDays(item.dateIso, item.recurrence)
                                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = item.recurrence.replaceFirstChar { it.uppercase() },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = item.dateIso,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (item.note.isNotBlank()) {
                                                Text(
                                                    text = item.note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = when (daysAway) {
                                                    null -> "Passed"
                                                    0L -> "Today"
                                                    1L -> "1 day"
                                                    else -> "$daysAway days"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            IconButton(
                                                onClick = { onDeleteAnniversary(item.id) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete milestone",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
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
    }

    if (showAddSheet) {
        var title by remember { mutableStateOf("") }
        var dateIso by remember { mutableStateOf(todayIsoDate()) }
        var recurrence by remember { mutableStateOf("yearly") }
        var note by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New Milestone", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Milestone name") },
                    placeholder = { Text("e.g., First Coffee Date") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("monthly" to "Monthly", "yearly" to "Yearly", "once" to "One-time").forEach { (key, label) ->
                        FilterChip(
                            selected = recurrence == key,
                            onClick = { recurrence = key },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(400) },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAddAnniversary(title, dateIso, recurrence, note)
                        showAddSheet = false
                    },
                    enabled = title.isNotBlank() && dateIso.length >= 8,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text("Save Milestone")
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLocationsScreen(
    space: CoupleSpace,
    currentUserId: String,
    onUpdateLocation: (targetUid: String, label: String, lat: Double, lng: Double) -> Unit,
    onInfoFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val myName = space.myName(currentUserId)
    val partnerUid = space.partnerUidFor(currentUserId)
    val partnerName = space.partnerName(currentUserId)
    val myLoc = space.locationFor(currentUserId)
    val partnerLoc = space.locationFor(partnerUid)

    var editingUid by remember { mutableStateOf<String?>(null) }
    var editingHeading by remember { mutableStateOf("Your Home") }
    var editingInitial by remember { mutableStateOf<PartnerLocation?>(null) }

    @SuppressLint("MissingPermission")
    fun captureGpsLocation() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    onUpdateLocation(
                        currentUserId,
                        myLoc?.label?.ifBlank { "My Home" } ?: "My Home",
                        loc.latitude,
                        loc.longitude
                    )
                } else {
                    onInfoFeedback("GPS location unavailable right now. You can enter coordinates manually.")
                }
            }
            .addOnFailureListener {
                onInfoFeedback("Could not read GPS location. Try entering coordinates manually.")
            }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) captureGpsLocation()
        else onInfoFeedback("Location permission was denied. You can still set your home pin manually.")
    }

    Scaffold(
        topBar = { OurlySubScreenTopBar(title = "Home Locations", onBack = onBack) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        GeodesicMapCanvas(
                            myLocation = myLoc,
                            partnerLocation = partnerLoc,
                            modifier = Modifier.height(220.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        if (myLoc != null && partnerLoc != null) {
                            val km = haversineKm(myLoc, partnerLoc)
                            val miles = km * 0.621371
                            Text(
                                text = String.format(Locale.US, "%.1f km apart", km),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f miles between your two homes", miles),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Pin both homes",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "Set your coordinates or capture GPS below to see your live distance arc.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Your Home Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PartnerAvatar(
                                name = myName,
                                photoBase64 = space.memberAvatars[currentUserId],
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Your Home", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = myLoc?.let {
                                        "${it.label.ifBlank { "Home" }} · ${String.format(Locale.US, "%.4f, %.4f", it.lat, it.lng)}"
                                    } ?: "Not pinned yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) captureGpsLocation()
                                    else locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("location_gps_button")
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Use GPS")
                            }
                            OutlinedButton(
                                onClick = {
                                    editingUid = currentUserId
                                    editingHeading = "Edit Your Home"
                                    editingInitial = myLoc
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("location_edit_mine_button")
                            ) {
                                Icon(Icons.Rounded.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Edit Pin")
                            }
                        }
                    }
                }

                // Partner's Home Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                PartnerAvatar(
                                    name = partnerName,
                                    photoBase64 = partnerUid?.let { space.memberAvatars[it] },
                                    size = 44.dp
                                )
                                Column {
                                    Text("$partnerName's Home", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = partnerLoc?.let {
                                            "${it.label.ifBlank { "Partner Home" }} · ${String.format(Locale.US, "%.4f, %.4f", it.lat, it.lng)}"
                                        } ?: if (partnerUid == null) "Invite your partner to link their home" else "Not pinned yet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (partnerUid != null) {
                                OutlinedButton(
                                    onClick = {
                                        editingUid = partnerUid
                                        editingHeading = "Edit $partnerName's Home"
                                        editingInitial = partnerLoc
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Edit")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingUid != null) {
        var label by remember(editingUid) { mutableStateOf(editingInitial?.label.orEmpty().ifBlank { "Home" }) }
        var latText by remember(editingUid) { mutableStateOf(editingInitial?.lat?.toString() ?: "") }
        var lngText by remember(editingUid) { mutableStateOf(editingInitial?.lng?.toString() ?: "") }

        ModalBottomSheet(
            onDismissRequest = { editingUid = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(editingHeading, style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(60) },
                    label = { Text("City or place name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it.take(15) },
                        label = { Text("Latitude") },
                        placeholder = { Text("10.7327") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it.take(15) },
                        label = { Text("Longitude") },
                        placeholder = { Text("123.1165") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                val parsedLat = latText.trim().toDoubleOrNull()
                val parsedLng = lngText.trim().toDoubleOrNull()
                val valid = parsedLat != null && parsedLng != null && parsedLat in -90.0..90.0 && parsedLng in -180.0..180.0
                Button(
                    onClick = {
                        if (valid) {
                            onUpdateLocation(editingUid!!, label, parsedLat!!, parsedLng!!)
                            editingUid = null
                        }
                    },
                    enabled = valid,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text("Save Location Pin")
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
