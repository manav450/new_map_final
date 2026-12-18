package com.roboexpo.navigator.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roboexpo.navigator.R
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.settings.PositioningMode
import com.roboexpo.navigator.domain.pathfinding.PathResult
import com.roboexpo.navigator.domain.positioning.PositionEstimate
import com.roboexpo.navigator.domain.positioning.WifiScanException
import com.roboexpo.navigator.domain.route.DistanceFormatter
import com.roboexpo.navigator.domain.route.Maneuver
import com.roboexpo.navigator.domain.route.RouteGuidance
import com.roboexpo.navigator.ui.HomeUiState
import com.roboexpo.navigator.ui.HomeViewModel
import com.roboexpo.navigator.ui.WifiCorrectionStatus
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.DishaSetuTopBar
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.components.StatusPill
import com.roboexpo.navigator.ui.theme.DishaSetuTokens
import com.roboexpo.navigator.ui.title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Displays the calibrated floorplan, route, position marker, and turn-by-turn route sheet. */
@Composable
fun RouteMapScreen(
    onBack: () -> Unit,
    onChangeDestination: () -> Unit,
    onRescanQr: () -> Unit,
    onDone: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.startMotionTracking()
                Lifecycle.Event.ON_STOP -> viewModel.stopMotionTracking()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.startMotionTracking()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopMotionTracking()
        }
    }

    val wifiPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.toTypedArray()
    }
    var wifiPermissionDenied by rememberSaveable { mutableStateOf(false) }
    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val allGranted = results.values.all { it }
        wifiPermissionDenied = !allGranted
        if (allGranted) {
            viewModel.checkWifiPosition()
        }
    }
    LaunchedEffect(state.settings.positioningMode) {
        if (state.settings.positioningMode.allowsAutomaticWifiUpdates) {
            val missingPermission = wifiPermissions.any { permission ->
                ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
            }
            if (missingPermission) wifiPermissionLauncher.launch(wifiPermissions)
        }
    }

    val backgroundState by floorplanState()
    val graph = state.graph
    val route = state.route
    val guidance = state.routeGuidance
    val destination = state.selectedDestinationId?.let { id -> graph?.nodes?.get(id) }
    val currentPositionId = state.currentPositionNodeId ?: state.selectedStartId
    val arrived = isArrivedAtDestination(destination, state.positionEstimate, currentPositionId)

    val useMetricUnits = state.settings.useMetricUnits
    val activeStep = guidance?.steps?.getOrNull(state.routeStepIndex) ?: guidance?.steps?.firstOrNull()
    val spokenText = when {
        route == null || guidance == null -> ""
        arrived && destination != null -> stringResource(R.string.arrival_confirmation, destination.name)
        activeStep != null -> DistanceFormatter.formatStepInstruction(activeStep, useMetricUnits)
        else -> ""
    }
    val utteranceKey = if (route != null && guidance != null) {
        "${route.nodeIds.joinToString("-")}|${state.routeStepIndex}|$arrived|$useMetricUnits"
    } else {
        ""
    }
    val voiceStatus = rememberRouteVoiceStatus(
        voiceEnabled = state.settings.voiceEnabled && route != null && guidance != null,
        utteranceKey = utteranceKey,
        spokenText = spokenText,
    )

    when {
        state.isLoading -> MapLoadingScreen()
        graph == null -> MapErrorScreen(
            message = state.loadError ?: stringResource(R.string.map_data_unavailable),
            onBack = onBack,
        )
        route == null || guidance == null -> MapErrorScreen(
            message = state.routeError ?: stringResource(R.string.map_route_unavailable),
            onBack = onBack,
        )
        backgroundState is FloorplanState.Loading -> MapLoadingScreen()
        backgroundState is FloorplanState.Failed -> MapErrorScreen(
            message = (backgroundState as FloorplanState.Failed).message,
            onBack = onBack,
        )
        backgroundState is FloorplanState.Ready -> RouteMapContent(
            state = state,
            graph = graph,
            route = route,
            guidance = guidance,
            floorplan = (backgroundState as FloorplanState.Ready).let { images ->
                if (state.settings.showDebugNodes) images.images.original else images.images.visitor
            },
            arrived = arrived,
            voiceStatus = voiceStatus,
            wifiPermissionDenied = wifiPermissionDenied,
            onCheckWifi = {
                val hasPermissions = wifiPermissions.all { permission ->
                    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                }
                if (hasPermissions) {
                    wifiPermissionDenied = false
                    viewModel.checkWifiPosition()
                } else {
                    wifiPermissionLauncher.launch(wifiPermissions)
                }
            },
            onBack = onBack,
            onChangeDestination = onChangeDestination,
            onRescanQr = onRescanQr,
            onDone = onDone,
        )
    }
}

private fun isArrivedAtDestination(
    target: com.roboexpo.navigator.data.model.VenueNode?,
    positionEstimate: PositionEstimate?,
    currentPositionId: String?,
): Boolean {
    target ?: return false
    return positionEstimate?.let { estimate ->
        estimate.snap.nodeId == target.id ||
            (
                estimate.confidence >= ARRIVAL_MIN_CONFIDENCE &&
                    hypot(target.xMetres - estimate.xMetres, target.yMetres - estimate.yMetres) <=
                    ARRIVAL_RADIUS_METRES
            )
    } ?: (currentPositionId == target.id)
}

@Composable
private fun floorplanState(): State<FloorplanState> {
    val context = LocalContext.current
    return produceState<FloorplanState>(initialValue = FloorplanState.Loading) {
        value = try {
            val images = withContext(Dispatchers.IO) {
                val bitmap = context.assets.open(FLOORPLAN_ASSET).use { input ->
                    BitmapFactory.decodeStream(input)
                        ?: throw IOException("The bundled floorplan image could not be decoded.")
                }
                FloorplanImages(
                    original = bitmap.asImageBitmap(),
                    visitor = removeBlueDeveloperGraph(bitmap).asImageBitmap(),
                )
            }
            FloorplanState.Ready(images)
        } catch (error: IOException) {
            FloorplanState.Failed(error.message ?: context.getString(R.string.map_floorplan_unavailable))
        }
    }
}

/** Hides the developer graph and applies a restrained display palette without changing geometry. */
private fun removeBlueDeveloperGraph(source: Bitmap): Bitmap {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    pixels.indices.forEach { index ->
        val color = pixels[index]
        val red = (color shr RED_CHANNEL_SHIFT) and COLOR_CHANNEL_MASK
        val green = (color shr GREEN_CHANNEL_SHIFT) and COLOR_CHANNEL_MASK
        val blue = color and COLOR_CHANNEL_MASK
        pixels[index] = when {
            isDeveloperGraphBlue(red, green, blue) -> OPAQUE_WHITE
            isMutedRoomInk(red, green, blue) -> MUTED_ROOM_INK
            isMagentaWall(red, green, blue) -> MUTED_WALL_PLUM
            isRedWall(red, green, blue) -> MUTED_WALL_CORAL
            isOrangeWall(red, green, blue) -> MUTED_WALL_AMBER
            isGreenPlanDetail(red, green, blue) -> MUTED_PLAN_SAGE
            else -> color
        }
    }
    return source.copy(Bitmap.Config.ARGB_8888, true).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
    }
}

private fun isDeveloperGraphBlue(red: Int, green: Int, blue: Int): Boolean =
    blue > DEVELOPER_BLUE_MINIMUM && blue > red + DEVELOPER_BLUE_COLOR_MARGIN &&
        green > red + DEVELOPER_BLUE_COLOR_MARGIN && blue > green + DEVELOPER_BLUE_COLOR_MARGIN

private fun isMutedRoomInk(red: Int, green: Int, blue: Int): Boolean =
    red < ROOM_INK_MAXIMUM && green < ROOM_INK_MAXIMUM && blue < ROOM_INK_MAXIMUM

private fun isMagentaWall(red: Int, green: Int, blue: Int): Boolean =
    red > WALL_COLOR_MINIMUM && blue > WALL_COLOR_MINIMUM &&
        green * MAGENTA_SUPPRESSION_FACTOR < red && green * MAGENTA_SUPPRESSION_FACTOR < blue

private fun isRedWall(red: Int, green: Int, blue: Int): Boolean =
    red > WALL_COLOR_MINIMUM && red > green * PRIMARY_WALL_DOMINANCE && red > blue * PRIMARY_WALL_DOMINANCE

private fun isOrangeWall(red: Int, green: Int, blue: Int): Boolean =
    red > ORANGE_RED_MINIMUM && green > ORANGE_GREEN_MINIMUM && red > green + ORANGE_COLOR_MARGIN &&
        green > blue + ORANGE_COLOR_MARGIN

private fun isGreenPlanDetail(red: Int, green: Int, blue: Int): Boolean =
    green > GREEN_DETAIL_MINIMUM && green > red + GREEN_COLOR_MARGIN && green > blue + GREEN_COLOR_MARGIN

@Composable
private fun RouteMapContent(
    state: HomeUiState,
    graph: VenueGraph,
    route: PathResult,
    guidance: RouteGuidance,
    floorplan: ImageBitmap,
    arrived: Boolean,
    voiceStatus: VoiceGuidanceStatus,
    wifiPermissionDenied: Boolean,
    onCheckWifi: () -> Unit,
    onBack: () -> Unit,
    onChangeDestination: () -> Unit,
    onRescanQr: () -> Unit,
    onDone: () -> Unit,
) {
    var zoom by rememberSaveable { mutableFloatStateOf(DEFAULT_MAP_ZOOM) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val showDebugNodes = state.settings.showDebugNodes
    var routeRevealTarget by remember(route.nodeIds) { mutableFloatStateOf(0f) }
    val routeReveal by animateFloatAsState(
        targetValue = routeRevealTarget,
        animationSpec = tween(ROUTE_REVEAL_DURATION_MS),
        label = "routeReveal",
    )
    LaunchedEffect(route.nodeIds) {
        routeRevealTarget = COMPLETE_ROUTE_REVEAL
    }
    val destination = state.selectedDestinationId?.let(graph.nodes::get)
    val currentPositionId = state.currentPositionNodeId ?: state.selectedStartId
    val currentPosition = currentPositionId?.let(graph.nodes::get)
    val positionEstimate = state.positionEstimate
    val motionNotice = if (state.settings.positioningMode.allowsMotionUpdates) {
        when (val availability = state.motionSensorAvailability) {
            null -> null
            else -> when {
                !availability.headingSensorAvailable -> stringResource(R.string.motion_heading_unavailable)
                !availability.stepSensorAvailable && !availability.accelerometerFallbackAvailable ->
                    stringResource(R.string.motion_step_sensor_unavailable)
                availability.accelerometerFallbackAvailable ->
                    stringResource(R.string.motion_accelerometer_fallback)
                else -> null
            }
        }
    } else {
        null
    }
    val wifiNotice = when {
        wifiPermissionDenied -> NoticeTone.WARNING to stringResource(R.string.wifi_error_permission)
        else -> state.wifiCorrectionStatus?.toNoticeBanner()
    }
    val ttsNotice = if (state.settings.voiceEnabled && voiceStatus == VoiceGuidanceStatus.UNAVAILABLE) {
        stringResource(R.string.map_tts_unavailable)
    } else {
        null
    }
    val arrivalScale by animateFloatAsState(
        targetValue = if (arrived) ARRIVAL_CARD_SCALE else NORMAL_CARD_SCALE,
        animationSpec = tween(ARRIVAL_ANIMATION_DURATION_MS),
        label = "arrivalScale",
    )
    val infiniteTransition = rememberInfiniteTransition(label = "positionPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = MIN_PULSE_PROGRESS,
        targetValue = MAX_PULSE_PROGRESS,
        animationSpec = infiniteRepeatable(
            animation = tween(PULSE_DURATION_MS),
            repeatMode = RepeatMode.Restart,
        ),
        label = "positionPulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DishaSetuTokens.colors.mapBackdrop),
    ) {
        FloorplanCanvas(
            floorplan = floorplan,
            graph = graph,
            route = route,
            currentPositionId = currentPosition?.id,
            positionEstimate = positionEstimate,
            destinationId = destination?.id,
            zoom = zoom,
            pan = pan,
            routeReveal = routeReveal,
            pulse = pulse,
            showDebugNodes = showDebugNodes,
            onTransform = { centroid, panChange, zoomChange, canvasSize ->
                val nextZoom = (zoom * zoomChange).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                val zoomRatio = nextZoom / zoom
                val centroidFromCenter = Offset(
                    x = centroid.x - canvasSize.width / MAP_CENTER_DIVISOR,
                    y = centroid.y - canvasSize.height / MAP_CENTER_DIVISOR,
                )
                pan = Offset(
                    x = centroidFromCenter.x * (1f - zoomRatio) + pan.x * zoomRatio + panChange.x,
                    y = centroidFromCenter.y * (1f - zoomRatio) + pan.y * zoomRatio + panChange.y,
                )
                zoom = nextZoom
            },
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = FLOATING_SURFACE_ALPHA),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.navigate_back),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = destination?.name.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    if (arrived) {
                                        R.string.arrived_at_destination
                                    } else {
                                        R.string.map_guidance_hint
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = FLOATING_SURFACE_ALPHA),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    TextButton(
                        onClick = {
                            zoom = DEFAULT_MAP_ZOOM
                            pan = Offset.Zero
                        },
                        modifier = Modifier.heightIn(min = MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_compass_recenter),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.recenter_map))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                MapLegendPill()
                Surface(
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = FLOATING_SURFACE_ALPHA),
                    shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column {
                        IconButton(
                            onClick = { zoom = (zoom * ZOOM_BUTTON_STEP).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM) },
                            enabled = zoom < MAX_MAP_ZOOM,
                            modifier = Modifier.size(MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_zoom_in),
                                contentDescription = stringResource(R.string.map_zoom_in),
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.width(36.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        IconButton(
                            onClick = {
                                val nextZoom = (zoom / ZOOM_BUTTON_STEP).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                                zoom = nextZoom
                                if (nextZoom <= MIN_MAP_ZOOM) pan = Offset.Zero
                            },
                            enabled = zoom > MIN_MAP_ZOOM,
                            modifier = Modifier.size(MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_zoom_out),
                                contentDescription = stringResource(R.string.map_zoom_out),
                            )
                        }
                    }
                }
            }
        }

        RouteInstructionSheet(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            destinationName = destination?.name.orEmpty(),
            route = route,
            guidance = guidance,
            activeStepIndex = state.routeStepIndex,
            useMetricUnits = state.settings.useMetricUnits,
            positioningMode = state.settings.positioningMode,
            wifiChecking = state.wifiChecking,
            wifiNotice = wifiNotice,
            motionNotice = motionNotice,
            ttsNotice = ttsNotice,
            arrived = arrived,
            expanded = expanded,
            arrivalScale = arrivalScale,
            onToggleExpanded = { expanded = !expanded },
            onCheckWifi = onCheckWifi,
            onChangeDestination = onChangeDestination,
            onRescanQr = onRescanQr,
            onDone = onDone,
        )
    }
}

@Composable
private fun MapLegendPill() {
    val mapColors = DishaSetuTokens.colors
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = FLOATING_SURFACE_ALPHA),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(color = mapColors.positionMarker, label = stringResource(R.string.map_legend_you))
            LegendItem(color = mapColors.routeLine, label = stringResource(R.string.map_legend_route))
            LegendItem(color = mapColors.destinationMarker, label = stringResource(R.string.map_legend_destination))
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun WifiCorrectionStatus.toNoticeBanner(): Pair<NoticeTone, String> = when (this) {
    is WifiCorrectionStatus.Applied ->
        NoticeTone.SUCCESS to stringResource(R.string.map_wifi_applied, confidencePercent)
    WifiCorrectionStatus.NoFingerprintsSaved -> NoticeTone.WARNING to stringResource(R.string.map_wifi_no_fingerprints)
    WifiCorrectionStatus.ScanThrottled -> NoticeTone.WARNING to stringResource(R.string.map_wifi_throttled)
    WifiCorrectionStatus.NoMatchingAccessPoints -> NoticeTone.INFO to stringResource(R.string.map_wifi_no_match)
    is WifiCorrectionStatus.LowConfidence ->
        NoticeTone.INFO to stringResource(R.string.map_wifi_low_confidence, confidencePercent)
    WifiCorrectionStatus.StorageError -> NoticeTone.ERROR to stringResource(R.string.map_wifi_storage_error)
    is WifiCorrectionStatus.ScanError -> NoticeTone.WARNING to when (reason) {
        WifiScanException.Reason.PERMISSION_REQUIRED -> stringResource(R.string.wifi_error_permission)
        WifiScanException.Reason.WIFI_DISABLED -> stringResource(R.string.wifi_error_wifi_disabled)
        WifiScanException.Reason.LOCATION_DISABLED -> stringResource(R.string.wifi_error_location_disabled)
        WifiScanException.Reason.NO_ACCESS_POINTS -> stringResource(R.string.wifi_error_no_access_points)
        WifiScanException.Reason.SCAN_TIMEOUT -> stringResource(R.string.wifi_error_scan_timeout)
        WifiScanException.Reason.SCAN_FAILED -> stringResource(R.string.wifi_error_scan_failed)
    }
}

@Composable
private fun FloorplanCanvas(
    floorplan: ImageBitmap,
    graph: VenueGraph,
    route: PathResult,
    currentPositionId: String?,
    positionEstimate: PositionEstimate?,
    destinationId: String?,
    zoom: Float,
    pan: Offset,
    routeReveal: Float,
    pulse: Float,
    showDebugNodes: Boolean,
    onTransform: (Offset, Offset, Float, Size) -> Unit,
) {
    val mapColors = DishaSetuTokens.colors
    val positionColor = mapColors.positionMarker
    val routeColor = mapColors.routeLine
    val routeHaloColor = mapColors.routeHalo
    val destinationColor = mapColors.destinationMarker
    val backdropColor = mapColors.mapBackdrop
    val mapDescription = stringResource(R.string.map_canvas_description)
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = mapDescription }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panChange, zoomChange, _ ->
                    onTransform(centroid, panChange, zoomChange, Size(size.width.toFloat(), size.height.toFloat()))
                }
            },
    ) {
        drawRect(backdropColor)
        val imageWidth = floorplan.width.toFloat()
        val imageHeight = floorplan.height.toFloat()
        val baseScale = min(size.width / imageWidth, size.height / imageHeight)
        val baseWidth = imageWidth * baseScale
        val baseHeight = imageHeight * baseScale
        val imageOrigin = Offset(
            (size.width - baseWidth) / MAP_CENTER_DIVISOR,
            (size.height - baseHeight) / MAP_CENTER_DIVISOR,
        )
        val center = Offset(size.width / MAP_CENTER_DIVISOR, size.height / MAP_CENTER_DIVISOR)

        fun transformPoint(point: Offset): Offset {
            val basePoint = imageOrigin + point * baseScale
            return Offset(
                x = center.x + pan.x + (basePoint.x - center.x) * zoom,
                y = center.y + pan.y + (basePoint.y - center.y) * zoom,
            )
        }

        val renderedOrigin = transformPoint(Offset.Zero)
        drawImage(
            image = floorplan,
            dstOffset = IntOffset(renderedOrigin.x.roundToInt(), renderedOrigin.y.roundToInt()),
            dstSize = IntSize(
                width = (baseWidth * zoom).roundToInt().coerceAtLeast(MIN_IMAGE_DIMENSION_PX),
                height = (baseHeight * zoom).roundToInt().coerceAtLeast(MIN_IMAGE_DIMENSION_PX),
            ),
        )

        fun nodePoint(nodeId: String): Offset? {
            val node = graph.nodes[nodeId] ?: return null
            val pixel = MapCalibration.toPixel(node.xMetres, node.yMetres, floorplan.width, floorplan.height)
            return transformPoint(pixel)
        }

        if (showDebugNodes) {
            graph.nodes.values.forEach { node ->
                nodePoint(node.id)?.let { point ->
                    drawCircle(
                        color = Color.Black.copy(alpha = DEBUG_NODE_ALPHA),
                        radius = DEBUG_NODE_RADIUS_DP.dp.toPx(),
                        center = point,
                    )
                }
            }
        }

        val routeNodes = route.nodeIds.mapNotNull { nodeId -> nodePoint(nodeId) }
        drawAnimatedRoute(graph, route.nodeIds, routeNodes, routeReveal, routeHaloColor, routeColor)

        destinationId?.let(::nodePoint)?.let { point ->
            drawDestinationPin(point, destinationColor)
        }

        val estimatedPoint = positionEstimate?.let { estimate ->
            val pixel = MapCalibration.toPixel(
                estimate.xMetres,
                estimate.yMetres,
                floorplan.width,
                floorplan.height,
            )
            transformPoint(pixel)
        }
        val positionPoint = estimatedPoint ?: currentPositionId?.let(::nodePoint)
        positionPoint?.let { point ->
            positionEstimate?.let { estimate ->
                val uncertaintyRadius = (
                    estimate.uncertaintyMetres.coerceAtMost(MAX_DRAWN_UNCERTAINTY_METRES) *
                        floorplan.width / MapCalibration.VENUE_WIDTH_METRES *
                        baseScale * zoom
                ).toFloat()
                if (uncertaintyRadius > 0f) {
                    drawCircle(
                        color = positionColor.copy(alpha = UNCERTAINTY_RING_ALPHA),
                        radius = uncertaintyRadius,
                        center = point,
                        style = Stroke(width = UNCERTAINTY_RING_STROKE_DP.dp.toPx()),
                    )
                }
            }
            drawHeadingCone(
                position = point,
                positionColor = positionColor,
                headingDegrees = positionEstimate?.headingDegrees?.toFloat() ?: DEFAULT_HEADING_DEGREES,
            )
            drawCircle(
                color = positionColor.copy(alpha = MAX_PULSE_ALPHA - pulse * PULSE_ALPHA_DELTA),
                radius = POSITION_DOT_RADIUS_DP.dp.toPx() + pulse * PULSE_RADIUS_DELTA_DP.dp.toPx(),
                center = point,
                style = Stroke(width = POSITION_PULSE_STROKE_DP.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = (POSITION_DOT_RADIUS_DP + POSITION_WHITE_RING_DP).dp.toPx(),
                center = point,
            )
            drawCircle(
                color = positionColor,
                radius = POSITION_DOT_RADIUS_DP.dp.toPx(),
                center = point,
            )
        }
    }
}

@Composable
private fun RouteInstructionSheet(
    modifier: Modifier,
    destinationName: String,
    route: PathResult,
    guidance: RouteGuidance,
    activeStepIndex: Int,
    useMetricUnits: Boolean,
    positioningMode: PositioningMode,
    wifiChecking: Boolean,
    wifiNotice: Pair<NoticeTone, String>?,
    motionNotice: String?,
    ttsNotice: String?,
    arrived: Boolean,
    expanded: Boolean,
    arrivalScale: Float,
    onToggleExpanded: () -> Unit,
    onCheckWifi: () -> Unit,
    onChangeDestination: () -> Unit,
    onRescanQr: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(
        modifier = modifier.animateContentSize(),
        shape = RoundedCornerShape(topStart = SHEET_CORNER_DP.dp, topEnd = SHEET_CORNER_DP.dp),
        tonalElevation = SHEET_ELEVATION_DP.dp,
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = DishaSetuTokens.spacing.xl)
                .padding(top = 10.dp, bottom = 14.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.outline),
                )
            }

            val activeStep = guidance.steps.getOrNull(activeStepIndex) ?: guidance.steps.firstOrNull()
            val formattedActiveInstruction = activeStep
                ?.let { DistanceFormatter.formatStepInstruction(it, useMetricUnits) }
                .orEmpty()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = stringResource(R.string.map_mode_label, positioningMode.title()),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!arrived && positioningMode.allowsWifiCorrections) {
                    FilledTonalButton(
                        onClick = onCheckWifi,
                        enabled = !wifiChecking,
                        modifier = Modifier.heightIn(min = MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                        shape = RoundedCornerShape(percent = 50),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_wifi),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (wifiChecking) R.string.map_checking_wifi else R.string.map_check_wifi,
                            ),
                        )
                    }
                }
            }

            motionNotice?.let {
                InlineNoticeBanner(text = it, tone = NoticeTone.WARNING)
            }
            wifiNotice?.let { (tone, text) ->
                InlineNoticeBanner(text = text, tone = tone)
            }
            ttsNotice?.let {
                InlineNoticeBanner(text = it, tone = NoticeTone.INFO)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    color = if (arrived) {
                        DishaSetuTokens.colors.successContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Box(
                        modifier = Modifier.size(DIRECTION_CONTAINER_SIZE_DP.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (arrived) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check_circle),
                                contentDescription = stringResource(R.string.arrived_at_destination),
                                tint = DishaSetuTokens.colors.success,
                                modifier = Modifier.size(30.dp),
                            )
                        } else {
                            DirectionArrow(
                                maneuver = activeStep?.maneuver ?: Maneuver.ARRIVE,
                                description = formattedActiveInstruction,
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (arrived) stringResource(R.string.arrived_at_destination) else destinationName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(
                                stringResource(
                                    if (useMetricUnits) R.string.route_distance_m else R.string.route_distance_ft,
                                    DistanceFormatter.toDisplayDistance(route.distanceMetres, useMetricUnits),
                                ),
                            )
                            append(" • ")
                            append(stringResource(R.string.route_eta, route.estimatedWalkingSeconds.toMinutes()))
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.heightIn(min = MIN_OVERLAY_TOUCH_TARGET_DP.dp),
                ) {
                    Text(stringResource(if (expanded) R.string.hide_route_steps else R.string.show_route_steps))
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        painter = painterResource(
                            if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (arrived) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsScale(arrivalScale),
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    color = DishaSetuTokens.colors.successContainer,
                ) {
                    Text(
                        text = stringResource(R.string.arrival_confirmation, destinationName),
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = DishaSetuTokens.colors.onSuccessContainer,
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.next_instruction),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = formattedActiveInstruction,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!expanded) {
                            Text(
                                text = stringResource(R.string.map_next_step_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.map_rescan_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (positioningMode.allowsAutomaticWifiUpdates) {
                InlineNoticeBanner(
                    text = stringResource(R.string.map_live_wifi_active),
                    tone = NoticeTone.INFO,
                    iconRes = R.drawable.ic_wifi,
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = EXPANDED_STEPS_MAX_HEIGHT_DP.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    guidance.steps.forEachIndexed { index, step ->
                        val stepText = DistanceFormatter.formatStepInstruction(step, useMetricUnits)
                        val isCurrent = index == activeStepIndex && !arrived
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            ),
                            border = if (isCurrent) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DirectionArrow(step.maneuver, stepText)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.step_number, index + 1),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = stepText,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (arrived) {
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                ) {
                    Text(stringResource(R.string.done))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onChangeDestination,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(
                            text = stringResource(R.string.change_destination),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onRescanQr,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code_scanner),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.rescan_to_correct_position),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionArrow(maneuver: Maneuver, description: String) {
    val contentDescription = description.ifBlank { stringResource(R.string.route_direction_icon) }
    val arrowColor = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .size(DIRECTION_ICON_SIZE_DP.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val center = Offset(size.width / MAP_CENTER_DIVISOR, size.height / MAP_CENTER_DIVISOR)
        val strokeWidth = DIRECTION_ICON_STROKE_DP.dp.toPx()
        val rotation = when (maneuver) {
            Maneuver.LEFT -> LEFT_ARROW_ROTATION_DEGREES
            Maneuver.RIGHT -> RIGHT_ARROW_ROTATION_DEGREES
            Maneuver.U_TURN -> U_TURN_ARROW_ROTATION_DEGREES
            Maneuver.STRAIGHT, Maneuver.ARRIVE -> NO_ARROW_ROTATION_DEGREES
        }
        rotate(rotation, center) {
            val tip = Offset(center.x, center.y - size.height * ARROW_TIP_OFFSET_RATIO)
            val shaftStart = Offset(center.x, center.y + size.height * ARROW_SHAFT_OFFSET_RATIO)
            drawLine(
                color = arrowColor,
                start = shaftStart,
                end = tip,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = arrowColor,
                start = tip,
                end = Offset(tip.x - size.width * ARROW_HEAD_RATIO, tip.y + size.height * ARROW_HEAD_RATIO),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = arrowColor,
                start = tip,
                end = Offset(tip.x + size.width * ARROW_HEAD_RATIO, tip.y + size.height * ARROW_HEAD_RATIO),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeadingCone(
    position: Offset,
    positionColor: Color,
    headingDegrees: Float,
) {
    val conePath = Path().apply {
        moveTo(position.x, position.y)
        lineTo(position.x - HEADING_CONE_HALF_WIDTH_DP.dp.toPx(), position.y - HEADING_CONE_LENGTH_DP.dp.toPx())
        lineTo(position.x + HEADING_CONE_HALF_WIDTH_DP.dp.toPx(), position.y - HEADING_CONE_LENGTH_DP.dp.toPx())
        close()
    }
    rotate(headingDegrees, position) {
        drawPath(conePath, positionColor.copy(alpha = HEADING_CONE_ALPHA))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAnimatedRoute(
    graph: VenueGraph,
    routeNodeIds: List<String>,
    points: List<Offset>,
    progress: Float,
    haloColor: Color,
    routeColor: Color,
) {
    if (points.size < MIN_ROUTE_POINTS) return
    val segmentDistances = routeNodeIds.zipWithNext().map { (fromId, toId) ->
        graph.adjacency.getValue(fromId).first { it.nodeId == toId }.distanceMetres
    }
    val totalDistance = segmentDistances.sum()
    val segments = mutableListOf<Pair<Offset, Offset>>()
    var distanceBeforeSegment = 0.0
    segmentDistances.forEachIndexed { index, segmentDistance ->
        val visibleDistance = (totalDistance * progress - distanceBeforeSegment).coerceIn(0.0, segmentDistance)
        if (visibleDistance > 0.0 && segmentDistance > 0.0) {
            val fraction = (visibleDistance / segmentDistance).toFloat()
            val start = points[index]
            val end = points[index + 1]
            val partialEnd = Offset(
                x = start.x + (end.x - start.x) * fraction,
                y = start.y + (end.y - start.y) * fraction,
            )
            segments += start to partialEnd
        }
        distanceBeforeSegment += segmentDistance
    }
    segments.forEach { (start, end) ->
        drawLine(
            color = haloColor,
            start = start,
            end = end,
            strokeWidth = ROUTE_HALO_WIDTH_DP.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
    segments.forEach { (start, end) ->
        drawLine(
            color = routeColor,
            start = start,
            end = end,
            strokeWidth = ROUTE_LINE_WIDTH_DP.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDestinationPin(
    position: Offset,
    destinationColor: Color,
) {
    val pin = Path().apply {
        moveTo(position.x, position.y + DESTINATION_PIN_HEIGHT_DP.dp.toPx())
        cubicTo(
            position.x - DESTINATION_PIN_HALF_WIDTH_DP.dp.toPx(),
            position.y,
            position.x - DESTINATION_PIN_HALF_WIDTH_DP.dp.toPx(),
            position.y - DESTINATION_PIN_HEIGHT_DP.dp.toPx(),
            position.x,
            position.y - DESTINATION_PIN_HEIGHT_DP.dp.toPx(),
        )
        cubicTo(
            position.x + DESTINATION_PIN_HALF_WIDTH_DP.dp.toPx(),
            position.y - DESTINATION_PIN_HEIGHT_DP.dp.toPx(),
            position.x + DESTINATION_PIN_HALF_WIDTH_DP.dp.toPx(),
            position.y,
            position.x,
            position.y + DESTINATION_PIN_HEIGHT_DP.dp.toPx(),
        )
        close()
    }
    drawPath(
        path = pin,
        color = Color.White,
        style = Stroke(width = 3.dp.toPx()),
    )
    drawPath(pin, destinationColor)
    drawCircle(color = Color.White, radius = DESTINATION_PIN_CENTER_RADIUS_DP.dp.toPx(), center = position)
}

private sealed interface FloorplanState {
    data object Loading : FloorplanState
    data class Ready(val images: FloorplanImages) : FloorplanState
    data class Failed(val message: String) : FloorplanState
}

private data class FloorplanImages(val original: ImageBitmap, val visitor: ImageBitmap)

@Composable
private fun MapLoadingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DishaSetuTokens.colors.mapBackdrop),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.map_loading),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MapErrorScreen(message: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DishaSetuTokens.colors.mapBackdrop)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        DishaSetuTopBar(
            title = stringResource(R.string.map_error_title),
            onBack = onBack,
        )
        Spacer(Modifier.height(12.dp))
        DishaSetuSectionCard {
            Text(
                text = stringResource(R.string.map_error_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            InlineNoticeBanner(text = message, tone = NoticeTone.ERROR)
            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Text(stringResource(R.string.navigate_back))
            }
        }
    }
}

private fun Double.toMinutes(): Int = kotlin.math.ceil(this / SECONDS_PER_MINUTE).toInt()

private fun Modifier.graphicsScale(scale: Float) = graphicsLayer {
    scaleX = scale
    scaleY = scale
}

private const val FLOORPLAN_ASSET = "floorplan.png"
private const val DEFAULT_MAP_ZOOM = 1f
private const val MIN_MAP_ZOOM = 1f
private const val MAX_MAP_ZOOM = 5f
private const val ZOOM_BUTTON_STEP = 1.4f
private const val FLOATING_SURFACE_ALPHA = 0.94f
private const val MAP_CENTER_DIVISOR = 2f
private const val MIN_IMAGE_DIMENSION_PX = 1
private const val ROUTE_REVEAL_DURATION_MS = 850
private const val COMPLETE_ROUTE_REVEAL = 1f
private const val PULSE_DURATION_MS = 1_100
private const val MIN_PULSE_PROGRESS = 0f
private const val MAX_PULSE_PROGRESS = 1f
private const val POSITION_DOT_RADIUS_DP = 8f
private const val POSITION_WHITE_RING_DP = 2.5f
private const val POSITION_PULSE_STROKE_DP = 2f
private const val PULSE_RADIUS_DELTA_DP = 14f
private const val MAX_PULSE_ALPHA = 0.45f
private const val PULSE_ALPHA_DELTA = 0.35f
private const val DEBUG_NODE_ALPHA = 0.4f
private const val DEBUG_NODE_RADIUS_DP = 3f
private const val DEVELOPER_BLUE_MINIMUM = 120
private const val DEVELOPER_BLUE_COLOR_MARGIN = 4
private const val ROOM_INK_MAXIMUM = 80
private const val WALL_COLOR_MINIMUM = 100
private const val MAGENTA_SUPPRESSION_FACTOR = 2
private const val PRIMARY_WALL_DOMINANCE = 2
private const val ORANGE_RED_MINIMUM = 150
private const val ORANGE_GREEN_MINIMUM = 65
private const val ORANGE_COLOR_MARGIN = 20
private const val GREEN_DETAIL_MINIMUM = 110
private const val GREEN_COLOR_MARGIN = 25
private const val RED_CHANNEL_SHIFT = 16
private const val GREEN_CHANNEL_SHIFT = 8
private const val COLOR_CHANNEL_MASK = 0xFF
private const val OPAQUE_WHITE = -0x1
private val MUTED_ROOM_INK = 0xFF27364B.toInt()
private val MUTED_WALL_PLUM = 0xFF7A78B8.toInt()
private val MUTED_WALL_CORAL = 0xFFD16F75.toInt()
private val MUTED_WALL_AMBER = 0xFFD19A63.toInt()
private val MUTED_PLAN_SAGE = 0xFF71A68E.toInt()
private const val ROUTE_HALO_WIDTH_DP = 10.5f
private const val ROUTE_LINE_WIDTH_DP = 6.5f
private const val DIRECTION_CONTAINER_SIZE_DP = 52
private const val DIRECTION_ICON_SIZE_DP = 36
private const val DIRECTION_ICON_STROKE_DP = 3.5f
private const val LEFT_ARROW_ROTATION_DEGREES = -90f
private const val RIGHT_ARROW_ROTATION_DEGREES = 90f
private const val U_TURN_ARROW_ROTATION_DEGREES = 180f
private const val NO_ARROW_ROTATION_DEGREES = 0f
private const val ARROW_TIP_OFFSET_RATIO = 0.36f
private const val ARROW_SHAFT_OFFSET_RATIO = 0.28f
private const val ARROW_HEAD_RATIO = 0.22f
private const val HEADING_CONE_HALF_WIDTH_DP = 16f
private const val HEADING_CONE_LENGTH_DP = 34f
private const val HEADING_CONE_ALPHA = 0.18f
private const val UNCERTAINTY_RING_ALPHA = 0.35f
private const val UNCERTAINTY_RING_STROKE_DP = 2f
private const val DEFAULT_HEADING_DEGREES = 0f
private const val ARRIVAL_RADIUS_METRES = 0.5
private const val ARRIVAL_MIN_CONFIDENCE = 0.65
private const val MAX_DRAWN_UNCERTAINTY_METRES = 8.0
private const val DESTINATION_PIN_HEIGHT_DP = 16f
private const val DESTINATION_PIN_HALF_WIDTH_DP = 9f
private const val DESTINATION_PIN_CENTER_RADIUS_DP = 4f
private const val SHEET_CORNER_DP = 24
private const val SHEET_ELEVATION_DP = 8
private const val EXPANDED_STEPS_MAX_HEIGHT_DP = 220
private const val ARRIVAL_CARD_SCALE = 1.02f
private const val NORMAL_CARD_SCALE = 1f
private const val ARRIVAL_ANIMATION_DURATION_MS = 260
private const val MIN_ROUTE_POINTS = 2
private const val MIN_OVERLAY_TOUCH_TARGET_DP = 48
private const val MIN_TOUCH_TARGET_DP = 52
private const val SECONDS_PER_MINUTE = 60.0
