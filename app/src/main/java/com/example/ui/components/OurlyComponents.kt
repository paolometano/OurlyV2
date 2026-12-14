package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PartnerLocation
import com.example.data.decodeBase64ToBitmap
import com.example.ui.theme.LocalOurlyColors
import kotlin.math.abs

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalOurlyColors.current.subtleBorder,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = if (onClick != null) {
        modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = cardModifier,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun PartnerAvatar(
    name: String,
    photoBase64: String?,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    borderColor: Color = MaterialTheme.colorScheme.surface,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(photoBase64) {
        photoBase64?.let { decodeBase64ToBitmap(it) }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initials = name.trim()
                .split(" ")
                .filter { it.isNotBlank() }
                .take(1)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { "?" }
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun OverlappingCoupleAvatars(
    myName: String,
    myAvatar: String?,
    partnerName: String,
    partnerAvatar: String?,
    avatarSize: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val ringColor = MaterialTheme.colorScheme.primaryContainer
    Box(
        modifier = modifier.width(avatarSize * 1.65f),
        contentAlignment = Alignment.CenterStart
    ) {
        PartnerAvatar(
            name = myName,
            photoBase64 = myAvatar,
            size = avatarSize,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            borderColor = ringColor
        )
        PartnerAvatar(
            name = partnerName,
            photoBase64 = partnerAvatar,
            size = avatarSize,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            borderColor = ringColor,
            modifier = Modifier.offset(x = avatarSize * 0.62f)
        )
    }
}

@Composable
fun GeodesicMapCanvas(
    myLocation: PartnerLocation?,
    partnerLocation: PartnerLocation?,
    modifier: Modifier = Modifier
) {
    val ext = LocalOurlyColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(ext.mapWater, ext.mapLand)
                )
            )
            .border(1.dp, ext.subtleBorder, RoundedCornerShape(18.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft editorial cartographic grid lines
            val cols = 6
            val rows = 4
            for (i in 1 until cols) {
                val x = w * i / cols
                drawLine(
                    color = ext.mapGrid.copy(alpha = 0.55f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (j in 1 until rows) {
                val y = h * j / rows
                drawLine(
                    color = ext.mapGrid.copy(alpha = 0.55f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Organic stylized landmass contours matching warm linen/espresso palette
            val leftContour = Path().apply {
                moveTo(0f, h * 0.25f)
                cubicTo(w * 0.22f, h * 0.14f, w * 0.34f, h * 0.52f, w * 0.24f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(leftContour, color = ext.mapLand.copy(alpha = 0.85f))

            val rightContour = Path().apply {
                moveTo(w, h * 0.18f)
                cubicTo(w * 0.72f, h * 0.22f, w * 0.62f, h * 0.68f, w * 0.82f, h)
                lineTo(w, h)
                close()
            }
            drawPath(rightContour, color = ext.mapLand.copy(alpha = 0.9f))

            // Compute normalized relative positions from real lat/lng (or graceful default spots)
            val (p1, p2) = if (myLocation != null && partnerLocation != null) {
                val minLat = minOf(myLocation.lat, partnerLocation.lat)
                val maxLat = maxOf(myLocation.lat, partnerLocation.lat)
                val minLng = minOf(myLocation.lng, partnerLocation.lng)
                val maxLng = maxOf(myLocation.lng, partnerLocation.lng)
                val latSpan = (maxLat - minLat).coerceAtLeast(0.01)
                val lngSpan = (maxLng - minLng).coerceAtLeast(0.01)

                fun project(loc: PartnerLocation): Offset {
                    val nx = if (abs(maxLng - minLng) < 0.0001) 0.38f
                    else (0.22f + 0.56f * ((loc.lng - minLng) / lngSpan).toFloat())
                    val ny = if (abs(maxLat - minLat) < 0.0001) 0.52f
                    else (0.76f - 0.52f * ((loc.lat - minLat) / latSpan).toFloat())
                    return Offset(w * nx, h * ny)
                }
                project(myLocation) to project(partnerLocation)
            } else {
                Offset(w * 0.28f, h * 0.58f) to Offset(w * 0.72f, h * 0.36f)
            }

            // Curved geodesic connecting arc
            val midX = (p1.x + p2.x) / 2f
            val midY = minOf(p1.y, p2.y) - h * 0.18f
            val arcPath = Path().apply {
                moveTo(p1.x, p1.y)
                quadraticTo(midX, midY.coerceAtLeast(16.dp.toPx()), p2.x, p2.y)
            }
            drawPath(
                path = arcPath,
                color = primary.copy(alpha = 0.75f),
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
            )

            // Draw Your Home pin
            drawCircle(color = primary.copy(alpha = 0.2f), radius = 16.dp.toPx(), center = p1)
            drawCircle(color = primary, radius = 7.dp.toPx(), center = p1)
            drawCircle(color = onPrimary, radius = 2.8.dp.toPx(), center = p1)

            // Draw Partner's Home pin
            drawCircle(color = secondary.copy(alpha = 0.24f), radius = 16.dp.toPx(), center = p2)
            drawCircle(color = secondary, radius = 7.dp.toPx(), center = p2)
            drawCircle(color = onPrimary, radius = 2.8.dp.toPx(), center = p2)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OurlySubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("subscreen_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

@Composable
fun OurlyEmptyState(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    @DrawableRes illustrationRes: Int? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    EditorialCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (illustrationRes != null) {
                Image(
                    painter = painterResource(id = illustrationRes),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(18.dp))
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("empty_state_action_button")
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun LoadingSection(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.5.dp
        )
    }
}

@Composable
fun ErrorStateBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    EditorialCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
