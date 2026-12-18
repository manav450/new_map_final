package com.roboexpo.navigator.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roboexpo.navigator.R
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStorageException
import com.roboexpo.navigator.domain.positioning.WifiPositionEstimate
import com.roboexpo.navigator.ui.components.CampusBackdropContainer
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.DishaSetuTopBar
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.components.StatusPill
import com.roboexpo.navigator.ui.theme.DishaSetuTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/** Hidden developer tool for collecting, transferring, and testing venue Wi-Fi surveys. */
@Composable
fun WifiSurveyScreen(
    onBack: () -> Unit,
    viewModel: WifiSurveyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val graph = state.graph
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var permissionsChanged by remember { mutableIntStateOf(0) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var nodeMenuExpanded by remember { mutableStateOf(false) }
    val requestedPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.toTypedArray()
    }
    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        permissionDenied = results.values.any { !it }
        permissionsChanged += 1
    }
    fun shareExport() {
        coroutineScope.launch {
            try {
                val json = viewModel.exportJson()
                val uri = withContext(Dispatchers.IO) {
                    val exportDirectory = File(context.cacheDir, "wifi_exports").apply { mkdirs() }
                    val exportFile = File(exportDirectory, EXPO_WIFI_EXPORT_FILE)
                    exportFile.writeText(json, StandardCharsets.UTF_8)
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        exportFile,
                    )
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, EXPO_WIFI_EXPORT_FILE)
                    clipData = ClipData.newRawUri(EXPO_WIFI_EXPORT_FILE, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Share Wi-Fi fingerprints"),
                )
                viewModel.reportExportComplete(success = true)
            } catch (error: IOException) {
                viewModel.reportExportComplete(success = false)
            } catch (error: SecurityException) {
                viewModel.reportExportComplete(success = false)
            } catch (error: WifiFingerprintStorageException) {
                viewModel.reportStorageFailure()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val json = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IOException("Could not open the selected import file.")
                        input.use { it.readUtf8Limited(MAX_IMPORT_BYTES) }
                    }
                    viewModel.importJson(json)
                } catch (error: IOException) {
                    viewModel.reportImportFailure()
                } catch (error: SecurityException) {
                    viewModel.reportImportFailure()
                }
            }
        }
    }
    val hasPermissions = remember(permissionsChanged) {
        requestedPermissions.all { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionsChanged += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val activity = context.findActivity()
    val shouldShowRationale = requestedPermissions.any { permission ->
        activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } == true
    }

    CampusBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                DishaSetuTopBar(
                    title = stringResource(R.string.wifi_survey_title),
                    subtitle = stringResource(R.string.wifi_survey_subtitle),
                    onBack = onBack,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DishaSetuTokens.spacing.xl,
                        vertical = DishaSetuTokens.spacing.lg,
                    ),
                verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.lg),
            ) {
                DishaSetuSectionCard {
                    Text(
                        text = stringResource(R.string.wifi_survey_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when {
                        state.isLoading -> Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Text(stringResource(R.string.graph_loading))
                        }
                        state.graphError != null -> InlineNoticeBanner(
                            text = stringResource(R.string.wifi_survey_graph_error),
                            tone = NoticeTone.ERROR,
                        )
                        graph != null -> {
                            StatusPill(
                                label = stringResource(R.string.wifi_fingerprint_count, state.fingerprintCount),
                                iconRes = R.drawable.ic_wifi,
                            )
                            PermissionPanel(
                                hasPermissions = hasPermissions,
                                permissionDenied = permissionDenied,
                                shouldShowRationale = shouldShowRationale,
                                onRequest = { permissionsLauncher.launch(requestedPermissions) },
                                onOpenSettings = {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null),
                                    )
                                    context.startActivity(intent)
                                },
                            )
                        }
                    }
                }

                if (!state.isLoading && state.graphError == null && graph != null) {
                    DishaSetuSectionCard {
                        NodeSelector(
                            nodeNames = graph.nodes.values
                                .filter { it.id in ANCHOR_NODE_IDS }
                                .sortedBy { it.id }
                                .associate { it.id to it.name },
                            selectedNodeId = state.selectedNodeId,
                            expanded = nodeMenuExpanded,
                            enabled = !state.isScanning,
                            onExpandedChange = { nodeMenuExpanded = it },
                            onSelect = viewModel::selectNode,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.wifi_survey_progress,
                                    state.capturedScanCount,
                                    state.surveyScanGoal,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            LinearProgressIndicator(
                                progress = {
                                    if (state.surveyScanGoal > 0) {
                                        state.capturedScanCount.toFloat() / state.surveyScanGoal.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Button(
                            onClick = viewModel::captureSurveyScan,
                            enabled = hasPermissions && state.selectedNodeId != null && !state.isScanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_wifi),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.wifi_capture_scan))
                        }
                        OutlinedButton(
                            onClick = viewModel::estimateCurrentPosition,
                            enabled = hasPermissions && state.fingerprintCount > 0 && !state.isScanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                        ) {
                            Text(stringResource(R.string.wifi_try_estimate))
                        }
                        if (state.isScanning) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = stringResource(R.string.wifi_scanning),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        state.scanError?.let { error ->
                            InlineNoticeBanner(
                                text = stringResource(error.toStringResource()),
                                tone = NoticeTone.ERROR,
                            )
                        }
                        state.storageError?.let { error ->
                            InlineNoticeBanner(
                                text = stringResource(error.toStringResource()),
                                tone = NoticeTone.ERROR,
                            )
                        }
                        state.message?.let { message ->
                            InlineNoticeBanner(
                                text = stringResource(message.toStringResource()),
                                tone = if (message == WifiSurveyMessage.SCAN_THROTTLED ||
                                    message == WifiSurveyMessage.ESTIMATE_UNAVAILABLE
                                ) {
                                    NoticeTone.WARNING
                                } else {
                                    NoticeTone.SUCCESS
                                },
                            )
                        }
                        state.estimate?.let { estimate ->
                            EstimateSummary(estimate, graph.nodes)
                        }
                    }

                    DishaSetuSectionCard {
                        Text(
                            text = stringResource(R.string.wifi_export),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = { shareExport() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                            ) {
                                Text(stringResource(R.string.wifi_export))
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                            ) {
                                Text(stringResource(R.string.wifi_import))
                            }
                        }
                        Text(
                            text = stringResource(R.string.wifi_import_merge_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPanel(
    hasPermissions: Boolean,
    permissionDenied: Boolean,
    shouldShowRationale: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (hasPermissions) {
        InlineNoticeBanner(
            text = stringResource(R.string.wifi_permissions_granted),
            tone = NoticeTone.SUCCESS,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InlineNoticeBanner(
            text = stringResource(R.string.wifi_permission_rationale),
            tone = NoticeTone.WARNING,
        )
        if (permissionDenied && !shouldShowRationale) {
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Text(stringResource(R.string.open_app_settings))
            }
        } else {
            Button(
                onClick = onRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Text(stringResource(R.string.wifi_allow_permissions))
            }
        }
    }
}

@Composable
private fun NodeSelector(
    nodeNames: Map<String, String>,
    selectedNodeId: String?,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
) {
    val selectedName = selectedNodeId?.let(nodeNames::get)
    Box {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.wifi_survey_node_label), style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = { onExpandedChange(!expanded) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Text(
                    selectedName?.let { stringResource(R.string.wifi_node_option, it, selectedNodeId.orEmpty()) }
                        ?: stringResource(R.string.wifi_choose_node),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            nodeNames.forEach { (nodeId, name) ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.wifi_node_option, name, nodeId)) },
                    onClick = {
                        onSelect(nodeId)
                        onExpandedChange(false)
                    },
                )
            }
        }
    }
}

@Composable
private fun EstimateSummary(
    estimate: WifiPositionEstimate,
    nodes: Map<String, com.roboexpo.navigator.data.model.VenueNode>,
) {
    val location = estimate.snap.nodeId?.let { nodeId ->
        nodes[nodeId]?.name ?: nodeId
    } ?: run {
        val from = nodes[estimate.snap.edgeFromNodeId]?.name ?: estimate.snap.edgeFromNodeId
        val to = nodes[estimate.snap.edgeToNodeId]?.name ?: estimate.snap.edgeToNodeId
        stringResource(R.string.wifi_edge_location, from, to)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.wifi_estimate_location,
                    location,
                    (estimate.confidence * 100).roundToInt(),
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.wifi_estimate_coordinates, estimate.xMetres, estimate.yMetres),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.wifi_estimate_snap_distance, estimate.snap.distanceMetres),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun WifiSurveyScanError.toStringResource(): Int = when (this) {
    WifiSurveyScanError.PERMISSION_REQUIRED -> R.string.wifi_error_permission
    WifiSurveyScanError.WIFI_DISABLED -> R.string.wifi_error_wifi_disabled
    WifiSurveyScanError.LOCATION_DISABLED -> R.string.wifi_error_location_disabled
    WifiSurveyScanError.NO_ACCESS_POINTS -> R.string.wifi_error_no_access_points
    WifiSurveyScanError.SCAN_TIMEOUT -> R.string.wifi_error_scan_timeout
    WifiSurveyScanError.SCAN_FAILED -> R.string.wifi_error_scan_failed
    WifiSurveyScanError.INVALID_DATA -> R.string.wifi_error_invalid_scan
}

private fun WifiSurveyStorageError.toStringResource(): Int = when (this) {
    WifiSurveyStorageError.STORAGE_FAILED -> R.string.wifi_error_storage
    WifiSurveyStorageError.INVALID_IMPORT -> R.string.wifi_error_invalid_import
    WifiSurveyStorageError.TRANSFER_FAILED -> R.string.wifi_error_transfer
}

private fun WifiSurveyMessage.toStringResource(): Int = when (this) {
    WifiSurveyMessage.SCAN_RECORDED -> R.string.wifi_scan_recorded
    WifiSurveyMessage.SCAN_THROTTLED -> R.string.wifi_scan_throttled
    WifiSurveyMessage.FINGERPRINT_SAVED -> R.string.wifi_fingerprint_saved
    WifiSurveyMessage.ESTIMATE_READY -> R.string.wifi_estimate_ready
    WifiSurveyMessage.ESTIMATE_UNAVAILABLE -> R.string.wifi_estimate_unavailable
    WifiSurveyMessage.IMPORT_COMPLETE -> R.string.wifi_import_complete
    WifiSurveyMessage.EXPORT_COMPLETE -> R.string.wifi_export_complete
}

private val ANCHOR_NODE_IDS = setOf(
    "J01", "J02", "J05", "J08", "J12", "J15", "J17", "J20", "J23", "J26",
)

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return context as? Activity
}

private fun InputStream.readUtf8Limited(maxBytes: Int): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        if (bytes.size() + count > maxBytes) throw IOException("The selected file is too large.")
        bytes.write(buffer, 0, count)
    }
    return bytes.toByteArray().toString(StandardCharsets.UTF_8)
}

private const val MAX_IMPORT_BYTES = 2 * 1024 * 1024
private const val EXPO_WIFI_EXPORT_FILE = "expo_wifi_fingerprints.json"
