package com.roboexpo.navigator.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roboexpo.navigator.R
import com.roboexpo.navigator.ui.theme.DishaSetuBrand
import com.roboexpo.navigator.ui.theme.DishaSetuTokens

/**
 * Renders the optional low-opacity campus photo behind non-map surfaces with a soft scrim
 * so foreground cards and text keep crisp contrast.
 */
@Composable
fun CampusBackdropContainer(
    modifier: Modifier = Modifier,
    enabled: Boolean = DishaSetuBrand.ENABLE_CAMPUS_BACKGROUND,
    @DrawableRes backgroundDrawableRes: Int? = DishaSetuBrand.campusBackgroundDrawableRes,
    content: @Composable BoxScope.() -> Unit,
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        if (enabled && backgroundDrawableRes != null) {
            Image(
                painter = painterResource(backgroundDrawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = DishaSetuBrand.CAMPUS_BACKGROUND_ALPHA,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                backgroundColor.copy(alpha = 0.72f),
                                backgroundColor.copy(alpha = 0.90f),
                                backgroundColor.copy(alpha = 0.97f),
                            ),
                        ),
                    ),
            )
        }
        content()
    }
}

/**
 * Geometric DishaSetu emblem combining a lotus-inspired compass needle ("Disha")
 * with an arched bridge span ("Setu").
 */
@Composable
fun DishaSetuEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    primaryColor: Color = DishaSetuBrand.LaunchEmblemForeground,
    accentColor: Color = DishaSetuBrand.LaunchGoldAccent,
    coreColor: Color = DishaSetuBrand.LaunchBackgroundBlue,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f

        // Subtle lotus-petal geometry framing the directional compass.
        val topPetal = Path().apply {
            moveTo(cx, h * 0.14f)
            cubicTo(cx + w * 0.12f, h * 0.25f, cx + w * 0.14f, h * 0.36f, cx, h * 0.48f)
            cubicTo(cx - w * 0.14f, h * 0.36f, cx - w * 0.12f, h * 0.25f, cx, h * 0.14f)
            close()
        }
        drawPath(topPetal, primaryColor.copy(alpha = 0.18f))

        val leftPetal = Path().apply {
            moveTo(w * 0.22f, h * 0.40f)
            cubicTo(w * 0.34f, h * 0.32f, w * 0.43f, h * 0.36f, cx, h * 0.48f)
            cubicTo(w * 0.36f, h * 0.51f, w * 0.28f, h * 0.48f, w * 0.22f, h * 0.40f)
            close()
        }
        drawPath(leftPetal, primaryColor.copy(alpha = 0.14f))

        val rightPetal = Path().apply {
            moveTo(w * 0.78f, h * 0.40f)
            cubicTo(w * 0.66f, h * 0.32f, w * 0.57f, h * 0.36f, cx, h * 0.48f)
            cubicTo(w * 0.64f, h * 0.51f, w * 0.72f, h * 0.48f, w * 0.78f, h * 0.40f)
            close()
        }
        drawPath(rightPetal, primaryColor.copy(alpha = 0.14f))

        // Compass needle (Disha).
        val upperNeedle = Path().apply {
            moveTo(cx, h * 0.12f)
            lineTo(cx + w * 0.11f, h * 0.42f)
            lineTo(cx, h * 0.50f)
            lineTo(cx - w * 0.11f, h * 0.42f)
            close()
        }
        drawPath(upperNeedle, primaryColor)

        val lowerNeedle = Path().apply {
            moveTo(cx, h * 0.50f)
            lineTo(cx + w * 0.11f, h * 0.42f)
            lineTo(cx, h * 0.60f)
            lineTo(cx - w * 0.11f, h * 0.42f)
            close()
        }
        drawPath(lowerNeedle, primaryColor.copy(alpha = 0.78f))

        // Bridge span arches (Setu).
        val primarySpan = Path().apply {
            moveTo(w * 0.14f, h * 0.75f)
            quadraticTo(cx, h * 0.51f, w * 0.86f, h * 0.75f)
        }
        drawPath(
            path = primarySpan,
            color = accentColor,
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Round),
        )

        val secondarySpan = Path().apply {
            moveTo(w * 0.24f, h * 0.82f)
            quadraticTo(cx, h * 0.66f, w * 0.76f, h * 0.82f)
        }
        drawPath(
            path = secondarySpan,
            color = primaryColor.copy(alpha = 0.65f),
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round),
        )

        // Waypoint anchor at compass hub.
        val hubCenter = Offset(cx, h * 0.41f)
        drawCircle(color = coreColor, radius = w * 0.055f, center = hubCenter)
        drawCircle(color = accentColor, radius = w * 0.032f, center = hubCenter)
    }
}

/** Standard DishaSetu top bar with accessible back navigation and optional subtitle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DishaSetuTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backContentDescription: String = stringResource(R.string.navigate_back),
    containerColor: Color = Color.Transparent,
) {
    TopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(DishaSetuTokens.spacing.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = backContentDescription,
                )
            }
        },
    )
}

/** Elevated surface card with consistent DishaSetu border, corners, and padding. */
@Composable
fun DishaSetuSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(DishaSetuTokens.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
            content = content,
        )
    }
}

enum class NoticeTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

/** Readable contextual notice banner for permissions, scan throttling, sensor status, or errors. */
@Composable
fun InlineNoticeBanner(
    text: String,
    tone: NoticeTone,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
) {
    val extended = DishaSetuTokens.colors
    val (container, content, resolvedIcon) = when (tone) {
        NoticeTone.INFO -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            iconRes ?: R.drawable.ic_info,
        )
        NoticeTone.SUCCESS -> Triple(
            extended.successContainer,
            extended.onSuccessContainer,
            iconRes ?: R.drawable.ic_check_circle,
        )
        NoticeTone.WARNING -> Triple(
            extended.warningContainer,
            extended.onWarningContainer,
            iconRes ?: R.drawable.ic_warning,
        )
        NoticeTone.ERROR -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            iconRes ?: R.drawable.ic_warning,
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = DishaSetuTokens.spacing.md,
                vertical = DishaSetuTokens.spacing.sm,
            ),
            horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(resolvedIcon),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = content,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Compact status pill for active positioning mode or venue metadata. */
@Composable
fun StatusPill(
    label: String,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}
