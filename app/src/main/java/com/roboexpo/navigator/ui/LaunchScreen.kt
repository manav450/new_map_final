package com.roboexpo.navigator.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roboexpo.navigator.ui.components.DishaSetuEmblem
import com.roboexpo.navigator.ui.theme.DishaSetuBrand
import kotlinx.coroutines.delay

/**
 * Brief branded opening screen displayed before transitioning to the DishaSetu home screen.
 * Temporary emblem text, artwork, colors, and timing are configured in [DishaSetuBrand].
 */
@Composable
fun LaunchScreen(onFinished: () -> Unit) {
    val entranceProgress = remember { Animatable(0f) }
    val emblemTitle = stringResource(DishaSetuBrand.launchEmblemTextRes)
    val emblemSubtitle = stringResource(DishaSetuBrand.launchEmblemSubtitleRes)
    val appName = stringResource(DishaSetuBrand.appNameRes)
    val launchDescription = "$emblemTitle. $appName"

    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = EMBLEM_ENTRANCE_DURATION_MS,
                easing = FastOutSlowInEasing,
            ),
        )
        delay(DishaSetuBrand.LAUNCH_HOLD_DURATION_MS)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DishaSetuBrand.LaunchBackgroundBlue,
                        DishaSetuBrand.LaunchBackgroundDeepBlue,
                    ),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            )
            .systemBarsPadding()
            .padding(32.dp)
            .semantics { contentDescription = launchDescription },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val scale = INITIAL_EMBLEM_SCALE + (1f - INITIAL_EMBLEM_SCALE) * entranceProgress.value
                scaleX = scale
                scaleY = scale
                alpha = entranceProgress.value
            },
        ) {
            DishaSetuEmblem(size = 112.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                text = emblemTitle,
                color = DishaSetuBrand.LaunchEmblemForeground,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = emblemSubtitle,
                color = DishaSetuBrand.LaunchEmblemForeground.copy(alpha = 0.82f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val EMBLEM_ENTRANCE_DURATION_MS = 360
private const val INITIAL_EMBLEM_SCALE = 0.93f
