package com.roboexpo.navigator.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import com.roboexpo.navigator.ui.components.CampusBackdropContainer
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.DishaSetuTopBar
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.theme.DishaSetuTokens

/** Accessible user preferences screen for voice, units, positioning mode, step length, and diagnostics. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDataStatus: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var sliderStepLength by remember(settings.stepLengthMetres) {
        mutableFloatStateOf(settings.stepLengthMetres)
    }

    CampusBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                DishaSetuTopBar(
                    title = stringResource(R.string.settings_title),
                    subtitle = stringResource(R.string.settings_subtitle),
                    onBack = onBack,
                    backContentDescription = stringResource(R.string.settings_back),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DishaSetuTokens.spacing.xl,
                        vertical = DishaSetuTokens.spacing.lg,
                    ),
                verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.lg),
            ) {
                if (settings.recoveredInvalidPreferences) {
                    Card(
                        shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(DishaSetuTokens.spacing.lg),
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

                DishaSetuSectionCard {
                    Text(
                        text = stringResource(R.string.settings_section_visitor),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_voice),
                        summary = stringResource(R.string.settings_voice_summary),
                        checked = settings.voiceEnabled,
                        iconRes = R.drawable.ic_volume_up,
                        onCheckedChange = viewModel::setVoiceEnabled,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                }

                DishaSetuSectionCard {
                    Text(
                        text = stringResource(R.string.settings_mode),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
                    ) {
                        PositioningMode.entries.forEach { mode ->
                            PositioningModeOption(
                                mode = mode,
                                selected = settings.positioningMode == mode,
                                onSelect = { viewModel.setPositioningMode(mode) },
                            )
                        }
                    }
                }

                DishaSetuSectionCard {
                    val stepLabel = stringResource(R.string.settings_step_length, sliderStepLength)
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.titleLarge,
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
                    val minStep = PdrEngine.MIN_STEP_LENGTH_METRES.toFloat()
                    val maxStep = PdrEngine.MAX_STEP_LENGTH_METRES.toFloat()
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
                        valueRange = minStep..maxStep,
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
                            .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(stringResource(R.string.settings_step_length_reset))
                    }
                }

                DishaSetuSectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = stringResource(R.string.settings_section_diagnostics),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    InlineNoticeBanner(
                        text = stringResource(R.string.settings_diagnostics_note),
                        tone = NoticeTone.INFO,
                    )
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_debug_nodes),
                        summary = stringResource(R.string.settings_debug_nodes_summary),
                        checked = settings.showDebugNodes,
                        onCheckedChange = viewModel::setShowDebugNodes,
                    )
                    OutlinedButton(
                        onClick = onOpenDataStatus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(stringResource(R.string.home_graph_action))
                    }
                }

                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                    shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                ) {
                    Text(stringResource(R.string.settings_back))
                }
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
    iconRes: Int? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DishaSetuTokens.radii.sm))
            .heightIn(min = MIN_SETTING_ROW_HEIGHT_DP.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = summary,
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
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DishaSetuTokens.radii.md))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            ),
        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_SETTING_ROW_HEIGHT_DP.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(mode.title(), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = mode.description(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

private const val MIN_SETTING_ROW_HEIGHT_DP = 56
