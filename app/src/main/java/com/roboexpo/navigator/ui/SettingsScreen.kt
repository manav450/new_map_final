package com.roboexpo.navigator.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roboexpo.navigator.R
import com.roboexpo.navigator.data.settings.PositioningMode
import com.roboexpo.navigator.data.settings.SharedPreferencesSettingsRepository
import com.roboexpo.navigator.domain.positioning.PdrEngine

/** Accessible user preferences screen for voice, units, map debug overlay, positioning mode, and step length. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var sliderStepLength by remember(settings.stepLengthMetres) {
        mutableFloatStateOf(settings.stepLengthMetres)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                    ) {
                        Text(stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (settings.recoveredInvalidPreferences) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_recovered_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        TextButton(
                            onClick = viewModel::dismissRecoveryNotice,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(stringResource(R.string.settings_dismiss))
                        }
                    }
                }
            }

            SettingSwitchRow(
                title = stringResource(R.string.settings_voice),
                summary = stringResource(R.string.settings_voice_summary),
                checked = settings.voiceEnabled,
                onCheckedChange = viewModel::setVoiceEnabled,
            )

            SettingSwitchRow(
                title = stringResource(R.string.settings_units),
                summary = stringResource(
                    if (settings.useMetricUnits) {
                        R.string.settings_units_summary_metric
                    } else {
                        R.string.settings_units_summary_imperial
                    },
                ),
                checked = settings.useMetricUnits,
                onCheckedChange = viewModel::setUseMetricUnits,
            )

            SettingSwitchRow(
                title = stringResource(R.string.settings_debug_nodes),
                summary = stringResource(R.string.settings_debug_nodes_summary),
                checked = settings.showDebugNodes,
                onCheckedChange = viewModel::setShowDebugNodes,
            )

            HorizontalDivider()

            Text(
                text = stringResource(R.string.settings_mode),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PositioningMode.entries.forEach { mode ->
                    PositioningModeOption(
                        mode = mode,
                        selected = settings.positioningMode == mode,
                        onSelect = { viewModel.setPositioningMode(mode) },
                    )
                }
            }

            HorizontalDivider()

            val stepLabel = stringResource(R.string.settings_step_length, sliderStepLength)
            Text(
                text = stepLabel,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(
                    R.string.settings_step_length_range,
                    PdrEngine.MIN_STEP_LENGTH_METRES,
                    PdrEngine.MAX_STEP_LENGTH_METRES,
                    PdrEngine.DEFAULT_STEP_LENGTH_METRES,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = sliderStepLength,
                onValueChange = { raw ->
                    sliderStepLength = SharedPreferencesSettingsRepository.clampStepLength(raw)
                },
                onValueChangeFinished = {
                    val clamped = SharedPreferencesSettingsRepository.clampStepLength(sliderStepLength)
                    sliderStepLength = clamped
                    viewModel.setStepLengthMetres(clamped)
                },
                valueRange = PdrEngine.MIN_STEP_LENGTH_METRES.toFloat()..PdrEngine.MAX_STEP_LENGTH_METRES.toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = stepLabel
                        stateDescription = stepLabel
                    },
            )
            OutlinedButton(
                onClick = {
                    viewModel.resetStepLengthToDefault()
                    sliderStepLength = PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
            ) {
                Text(stringResource(R.string.settings_step_length_reset))
            }

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MIN_TOUCH_TARGET_DP.dp),
            ) {
                Text(stringResource(R.string.settings_back))
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET_DP.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun PositioningModeOption(
    mode: PositioningMode,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET_DP.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(mode.title(), style = MaterialTheme.typography.titleSmall)
            Text(
                mode.description(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PositioningMode.title(): String = stringResource(
    when (this) {
        PositioningMode.QR_ONLY -> R.string.settings_mode_qr_title
        PositioningMode.WIFI_ASSISTED -> R.string.settings_mode_wifi_title
        PositioningMode.WIFI_AND_MOTION -> R.string.settings_mode_motion_title
        PositioningMode.LIVE_WIFI -> R.string.settings_mode_live_wifi_title
    },
)

@Composable
private fun PositioningMode.description(): String = stringResource(
    when (this) {
        PositioningMode.QR_ONLY -> R.string.settings_mode_qr_desc
        PositioningMode.WIFI_ASSISTED -> R.string.settings_mode_wifi_desc
        PositioningMode.WIFI_AND_MOTION -> R.string.settings_mode_motion_desc
        PositioningMode.LIVE_WIFI -> R.string.settings_mode_live_wifi_desc
    },
)

private const val MIN_TOUCH_TARGET_DP = 56
