package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CoupleSpace
import com.example.data.PartnerLocation
import com.example.data.computeDaysTogether
import com.example.data.haversineKm
import com.example.ui.components.PartnerAvatar
import com.example.ui.theme.LocalOurlyColors
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class MapVisualStyle {
    COASTAL_ATLAS,
    WARM_EDITORIAL
}

@SuppressLint("MissingPermission")
@Composable
fun LiveMapHomeScreen(
    space: CoupleSpace,
    currentUserId: String,
    unreadNotificationCount: Int,
    onUpdateLiveLocation: (targetUid: String, label: String, lat: Double, lng: Double) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAnniversaries: () -> Unit,
    onOpenSaveSpot: () -> Unit,
    onOpenQuickSnap: () -> Unit,
    onInfoFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalOurlyColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = isSystemInDarkTheme() || MaterialTheme.colorScheme.background.red < 0.3f

    val myName = space.myName(currentUserId)
    val myAvatar = space.memberAvatars[currentUserId]
    val partnerUid = space.partnerUidFor(currentUserId)
    val partnerName = space.partnerName(currentUserId)
    val partnerAvatar = partnerUid?.let { space.memberAvatars[it] }

    val savedMyLoc = space.locationFor(currentUserId)
    val partnerLoc = space.locationFor(partnerUid)
    val daysSummary = remember(space.relationshipStartDate) {
        computeDaysTogether(space.relationshipStartDate)
    }

    var mapStyle by rememberSaveable { mutableStateOf(MapVisualStyle.COASTAL_ATLAS) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var liveMyLoc by remember(savedMyLoc) { mutableStateOf(savedMyLoc) }
    var lastSyncedLoc by remember { mutableStateOf(savedMyLoc) }
    var isTrackingLive by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (!granted) {
            onInfoFeedback("Location permission denied. Enable it anytime to show your live location.")
        }
    }

    // Live FusedLocationProviderClient updates while permission is granted
    DisposableEffect(hasLocationPermission, currentUserId, space.id) {
        if (!hasLocationPermission) {
            isTrackingLive = false
            onDispose { }
        } else {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
                .setMinUpdateIntervalMillis(5_000L)
                .setMinUpdateDistanceMeters(15f)
                .build()

            fun handleFix(lat: Double, lng: Double) {
                val label = savedMyLoc?.label?.takeIf { it.isNotBlank() } ?: "Live Location"
                val nextLoc = PartnerLocation(label = label, lat = lat, lng = lng)
                liveMyLoc = nextLoc
                isTrackingLive = true
                val prev = lastSyncedLoc
                val movedEnough = prev == null || haversineKm(prev, nextLoc) >= 0.03
                if (movedEnough) {
                    lastSyncedLoc = nextLoc
                    onUpdateLiveLocation(currentUserId, label, lat, lng)
                }
            }

            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) handleFix(loc.latitude, loc.longitude)
            }

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    handleFix(loc.latitude, loc.longitude)
                }
            }

            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            onDispose {
                fusedClient.removeLocationUpdates(callback)
                isTrackingLive = false
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_pin_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.70f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    val displayedMyLoc = liveMyLoc ?: savedMyLoc

    // Theme-aware map palette supporting both Coastal Atlas (photo reference) & Warm Editorial
    val waterColor = when (mapStyle) {
        MapVisualStyle.COASTAL_ATLAS -> if (isDark) Color(0xFF1D3442) else Color(0xFF93D8EC)
        MapVisualStyle.WARM_EDITORIAL -> ext.mapWater
    }
    val waterShallow = when (mapStyle) {
        MapVisualStyle.COASTAL_ATLAS -> if (isDark) Color(0xFF233E4D) else Color(0xFFA7E2F2)
        MapVisualStyle.WARM_EDITORIAL -> ext.mapWater.copy(alpha = 0.85f)
    }
    val landColor = when (mapStyle) {
        MapVisualStyle.COASTAL_ATLAS -> if (isDark) Color(0xFF2B4339) else Color(0xFFC8EBD1)
        MapVisualStyle.WARM_EDITORIAL -> ext.mapLand
    }
    val landCoastBorder = when (mapStyle) {
        MapVisualStyle.COASTAL_ATLAS -> if (isDark) Color(0xFF3E5E51) else Color(0xFF9AD0AE)
        MapVisualStyle.WARM_EDITORIAL -> ext.mapGrid
    }
    val roadColor = when (mapStyle) {
        MapVisualStyle.COASTAL_ATLAS -> if (isDark) Color(0xFF446357) else Color(0xFFEFF8F1)
        MapVisualStyle.WARM_EDITORIAL -> ext.mapGrid.copy(alpha = 0.65f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(waterShallow, waterColor, waterShallow)
                )
            )
            .testTag("live_map_home_screen")
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val (myFrac, partnerFrac) = remember(displayedMyLoc, partnerLoc) {
            if (displayedMyLoc != null && partnerLoc != null) {
                val minLat = minOf(displayedMyLoc.lat, partnerLoc.lat)
                val maxLat = maxOf(displayedMyLoc.lat, partnerLoc.lat)
                val minLng = minOf(displayedMyLoc.lng, partnerLoc.lng)
                val maxLng = maxOf(displayedMyLoc.lng, partnerLoc.lng)
                val latSpan = (maxLat - minLat).coerceAtLeast(0.005)
                val lngSpan = (maxLng - minLng).coerceAtLeast(0.005)

                fun project(loc: PartnerLocation): Offset {
                    val nx = if (abs(maxLng - minLng) < 0.0001) 0.42f
                    else (0.28f + 0.44f * ((loc.lng - minLng) / lngSpan).toFloat())
                    val ny = if (abs(maxLat - minLat) < 0.0001) 0.50f
                    else (0.68f - 0.32f * ((loc.lat - minLat) / latSpan).toFloat())
                    return Offset(nx, ny)
                }
                project(displayedMyLoc) to project(partnerLoc)
            } else {
                Offset(0.50f, 0.50f) to null
            }
        }

        val myCenter = Offset(widthPx * myFrac.x, heightPx * myFrac.y)
        val partnerCenter = partnerFrac?.let { Offset(widthPx * it.x, heightPx * it.y) }
        val arcMidPoint = if (partnerCenter != null) {
            Offset(
                x = (myCenter.x + partnerCenter.x) / 2f,
                y = ((myCenter.y + partnerCenter.y) / 2f) - 24f
            )
        } else null

        // 1. Full-Bleed Stylized Cartographic Map Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Organic island & coastline silhouettes inspired by the reference map
            val northWestIsland = Path().apply {
                moveTo(w * 0.08f, h * 0.25f)
                cubicTo(w * 0.26f, h * 0.16f, w * 0.48f, h * 0.24f, w * 0.42f, h * 0.39f)
                cubicTo(w * 0.35f, h * 0.48f, w * 0.16f, h * 0.46f, w * 0.10f, h * 0.36f)
                close()
            }
            drawPath(northWestIsland, color = landColor)
            drawPath(northWestIsland, color = landCoastBorder, style = Stroke(width = 1.4.dp.toPx()))

            val centralIsland = Path().apply {
                moveTo(w * 0.26f, h * 0.40f)
                cubicTo(w * 0.44f, h * 0.34f, w * 0.56f, h * 0.48f, w * 0.48f, h * 0.62f)
                cubicTo(w * 0.38f, h * 0.67f, w * 0.25f, h * 0.56f, w * 0.26f, h * 0.40f)
                close()
            }
            drawPath(centralIsland, color = landColor)
            drawPath(centralIsland, color = landCoastBorder, style = Stroke(width = 1.4.dp.toPx()))

            val eastIsland = Path().apply {
                moveTo(w * 0.68f, h * 0.20f)
                cubicTo(w * 0.88f, h * 0.14f, w * 1.04f, h * 0.28f, w * 0.96f, h * 0.46f)
                cubicTo(w * 0.84f, h * 0.52f, w * 0.68f, h * 0.42f, w * 0.68f, h * 0.20f)
                close()
            }
            drawPath(eastIsland, color = landColor)
            drawPath(eastIsland, color = landCoastBorder, style = Stroke(width = 1.4.dp.toPx()))

            val southIsland = Path().apply {
                moveTo(w * 0.40f, h * 0.66f)
                cubicTo(w * 0.68f, h * 0.58f, w * 0.98f, h * 0.62f, w, h * 0.82f)
                lineTo(w, h)
                lineTo(w * 0.24f, h)
                cubicTo(w * 0.22f, h * 0.84f, w * 0.30f, h * 0.72f, w * 0.40f, h * 0.66f)
                close()
            }
            drawPath(southIsland, color = landColor)
            drawPath(southIsland, color = landCoastBorder, style = Stroke(width = 1.4.dp.toPx()))

            // Subtle highway/topography strokes on land
            val roadPath1 = Path().apply {
                moveTo(w * 0.18f, h * 0.32f)
                quadraticTo(w * 0.32f, h * 0.34f, w * 0.40f, h * 0.52f)
            }
            drawPath(roadPath1, color = roadColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

            val roadPath2 = Path().apply {
                moveTo(w * 0.48f, h * 0.76f)
                quadraticTo(w * 0.70f, h * 0.70f, w * 0.90f, h * 0.86f)
            }
            drawPath(roadPath2, color = roadColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

            // Soft concentric radar rings around user's pin
            drawCircle(
                color = primary.copy(alpha = 0.14f),
                radius = 96.dp.toPx(),
                center = myCenter,
                style = Stroke(width = 1.dp.toPx())
            )

            // Dashed connecting line between user and partner (matching reference)
            if (partnerCenter != null) {
                val ctrlX = (myCenter.x + partnerCenter.x) / 2f
                val ctrlY = ((myCenter.y + partnerCenter.y) / 2f) - 48.dp.toPx()
                val arc = Path().apply {
                    moveTo(myCenter.x, myCenter.y)
                    quadraticTo(ctrlX, ctrlY, partnerCenter.x, partnerCenter.y)
                }
                drawPath(
                    path = arc,
                    color = primary.copy(alpha = 0.82f),
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 14f), 0f)
                    )
                )
            }

            // Live pulsing halo around the user's live profile-picture pin
            if (isTrackingLive || displayedMyLoc != null) {
                drawCircle(
                    color = primary.copy(alpha = pulseAlpha),
                    radius = 38.dp.toPx() * pulseScale,
                    center = myCenter
                )
                drawCircle(
                    color = primary.copy(alpha = 0.18f),
                    radius = 34.dp.toPx(),
                    center = myCenter
                )
            }
        }

        // 2. Centered Distance Pill along the connecting line (when both pins exist)
        if (arcMidPoint != null && displayedMyLoc != null && partnerLoc != null) {
            val km = haversineKm(displayedMyLoc, partnerLoc)
            Surface(
                shape = RoundedCornerShape(50),
                color = primary,
                shadowElevation = 4.dp,
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(
                            x = arcMidPoint.x.roundToInt() - placeable.width / 2,
                            y = arcMidPoint.y.roundToInt() - placeable.height / 2
                        )
                    }
                }
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f km", km),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // 3. Partner Profile Picture Pin (when partner location exists)
        if (partnerCenter != null && partnerLoc != null) {
            ReferenceAvatarPin(
                name = partnerName,
                photoBase64 = partnerAvatar,
                ringColor = MaterialTheme.colorScheme.surface,
                accentColor = secondary,
                topCaption = partnerLoc.label.ifBlank { partnerName },
                gpsBadgeText = null,
                isLiveDot = false,
                centerPx = partnerCenter,
                isPrimaryUser = false,
                onBadgeClick = onOpenSaveSpot
            )
        }

        // 4. User's Live Profile Picture Pin (centered on live GPS location)
        ReferenceAvatarPin(
            name = myName,
            photoBase64 = myAvatar,
            ringColor = MaterialTheme.colorScheme.surface,
            accentColor = primary,
            topCaption = displayedMyLoc?.label?.takeIf { it.isNotBlank() && it != "Live Location" },
            gpsBadgeText = if (isTrackingLive) "GPS" else if (displayedMyLoc != null) "Pinned" else "GPS off",
            isLiveDot = isTrackingLive,
            centerPx = myCenter,
            isPrimaryUser = true,
            onBadgeClick = onOpenSaveSpot
        )

        // 5. Floating "Save spot? >" pill (inspired by photo reference)
        if (displayedMyLoc != null) {
            Surface(
                onClick = onOpenSaveSpot,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, bottom = 22.dp)
                    .testTag("live_map_save_spot_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = displayedMyLoc.label.ifBlank { "Current spot" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Save spot?",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Save spot",
                        tint = primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else if (!hasLocationPermission) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, end = 88.dp, bottom = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable live pin",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Show your avatar live",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        modifier = Modifier.testTag("live_map_enable_gps_button")
                    ) {
                        Text("Allow")
                    }
                }
            }
        }

        // 6. Top Floating Reference Chrome: Settings | "Together for X days" | Notifications
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Top-Left Settings Button
            Surface(
                onClick = onOpenSettings,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_top_settings_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Top-Center "Together for X days" Ribbon Pill (exact reference centerpiece)
            Box(contentAlignment = Alignment.TopCenter) {
                Surface(
                    onClick = onOpenAnniversaries,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(2.dp, primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("map_together_days_pill")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Together for",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%,d", daysSummary.totalDays),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (daysSummary.totalDays == 1L) "day" else "days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 1.dp)
                            )
                        }
                    }
                }
                // Delicate rose heart crest at top of the pill
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            // Top-Right Notifications Button
            Surface(
                onClick = onOpenNotifications,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, ext.subtleBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_top_notifications_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationCount > 0) {
                                Badge(containerColor = primary) {
                                    Text(unreadNotificationCount.coerceAtMost(9).toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = "Notifications",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 7. Bottom-Right Vertical Control Stack (Quick Snap Camera + GPS Recenter + Map Layers)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Snap Camera FAB (fast send to chat / save to memories)
            FloatingActionButton(
                onClick = onOpenQuickSnap,
                containerColor = primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                modifier = Modifier
                    .size(56.dp)
                    .testTag("live_map_quick_snap_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoCamera,
                    contentDescription = "Quick Snap Camera",
                    modifier = Modifier.size(26.dp)
                )
            }

            // Live GPS Recenter Button
            SmallFloatingActionButton(
                onClick = {
                    if (!hasLocationPermission) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                        fusedClient.lastLocation
                            .addOnSuccessListener { loc ->
                                if (loc != null) {
                                    val label = savedMyLoc?.label?.takeIf { it.isNotBlank() } ?: "Live Location"
                                    val nextLoc = PartnerLocation(label = label, lat = loc.latitude, lng = loc.longitude)
                                    liveMyLoc = nextLoc
                                    lastSyncedLoc = nextLoc
                                    isTrackingLive = true
                                    onUpdateLiveLocation(currentUserId, label, loc.latitude, loc.longitude)
                                    onInfoFeedback("Live location updated")
                                } else {
                                    onInfoFeedback("Waiting for GPS signal…")
                                }
                            }
                            .addOnFailureListener {
                                onInfoFeedback("Could not fetch GPS location right now.")
                            }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = CircleShape,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("live_map_recenter_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "Refresh live location",
                    modifier = Modifier.size(22.dp)
                )
            }

            // Map Visual Style / Layers Toggle Button (matches reference bottom-right layers icon)
            SmallFloatingActionButton(
                onClick = {
                    mapStyle = if (mapStyle == MapVisualStyle.COASTAL_ATLAS) {
                        MapVisualStyle.WARM_EDITORIAL
                    } else {
                        MapVisualStyle.COASTAL_ATLAS
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = primary,
                shape = CircleShape,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("live_map_layers_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "Switch map style",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ReferenceAvatarPin(
    name: String,
    photoBase64: String?,
    ringColor: Color,
    accentColor: Color,
    topCaption: String?,
    gpsBadgeText: String?,
    isLiveDot: Boolean,
    centerPx: Offset,
    isPrimaryUser: Boolean,
    onBadgeClick: () -> Unit
) {
    val avatarSize = if (isPrimaryUser) 60.dp else 54.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val badgeHeightPx = if (gpsBadgeText != null) 28.dp.roundToPx() else 0
                layout(placeable.width, placeable.height) {
                    // Place so the pin tip (just above the optional GPS pill) lands directly on centerPx
                    placeable.placeRelative(
                        x = centerPx.x.roundToInt() - placeable.width / 2,
                        y = centerPx.y.roundToInt() - (placeable.height - badgeHeightPx)
                    )
                }
            }
            .testTag(if (isPrimaryUser) "map_pin_user_avatar" else "map_pin_partner_avatar")
    ) {
        if (!topCaption.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text = topCaption,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Crisp circular avatar framed in white/surface border (matches photo reference)
        Box(
            modifier = Modifier
                .shadow(elevation = 8.dp, shape = CircleShape)
                .size(avatarSize + 8.dp)
                .clip(CircleShape)
                .background(ringColor),
            contentAlignment = Alignment.Center
        ) {
            PartnerAvatar(
                name = name,
                photoBase64 = photoBase64,
                size = avatarSize,
                borderColor = ringColor
            )
        }

        // Clean pin pointer touching exact map coordinate
        Canvas(modifier = Modifier.size(width = 16.dp, height = 9.dp)) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(path = path, color = ringColor)
        }

        // Compact "● GPS >" dark status badge underneath user's pin (matching photo reference)
        if (gpsBadgeText != null) {
            Spacer(Modifier.height(4.dp))
            Surface(
                onClick = onBadgeClick,
                shape = RoundedCornerShape(50),
                color = Color(0xD91E1B1A),
                shadowElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isLiveDot) Color(0xFF53D769) else accentColor)
                    )
                    Text(
                        text = gpsBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
