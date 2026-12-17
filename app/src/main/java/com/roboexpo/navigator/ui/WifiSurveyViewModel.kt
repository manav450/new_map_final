package com.roboexpo.navigator.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roboexpo.navigator.data.GraphRepository
import com.roboexpo.navigator.data.VenueDataException
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.domain.positioning.PositionEstimator
import com.roboexpo.navigator.domain.positioning.PositioningEngine
import com.roboexpo.navigator.domain.positioning.WifiFingerprintAverager
import com.roboexpo.navigator.domain.positioning.WifiFingerprintFormatException
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStorageException
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStore
import com.roboexpo.navigator.domain.positioning.WifiPositionEstimate
import com.roboexpo.navigator.domain.positioning.WifiScanException
import com.roboexpo.navigator.domain.positioning.WifiScanProvider
import com.roboexpo.navigator.domain.positioning.WifiScanReading
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Coordinates on-device Wi-Fi surveys, position trials, and JSON data transfer. */
@HiltViewModel
class WifiSurveyViewModel @Inject constructor(
    private val graphRepository: GraphRepository,
    private val fingerprintStore: WifiFingerprintStore,
    private val scanProvider: WifiScanProvider,
    private val positionEstimator: PositionEstimator,
    private val positioningEngine: PositioningEngine,
) : ViewModel() {
    private val mutableState = MutableStateFlow(WifiSurveyUiState())
    val state: StateFlow<WifiSurveyUiState> = mutableState.asStateFlow()
    private var scanSamples = mutableListOf<List<WifiScanReading>>()

    init {
        viewModelScope.launch {
            try {
                val graph = withContext(Dispatchers.IO) { graphRepository.loadGraph() }
                mutableState.update { it.copy(graph = graph, isLoading = false) }
                refreshFingerprintCount()
            } catch (error: VenueDataException) {
                Log.e(TAG, "Venue graph failed to load for Wi-Fi survey: ${error.message}", error)
                mutableState.update {
                    it.copy(isLoading = false, graphError = WifiSurveyGraphError.LOAD_FAILED)
                }
            } catch (error: WifiFingerprintStorageException) {
                Log.e(TAG, "Could not read local Wi-Fi fingerprints: ${error.message}", error)
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        storageError = WifiSurveyStorageError.STORAGE_FAILED,
                    )
                }
            }
        }
    }

    fun selectNode(nodeId: String) {
        if (mutableState.value.isScanning) return
        if (nodeId !in mutableState.value.graph?.nodes.orEmpty()) return
        if (nodeId !in ANCHOR_NODE_IDS) return
        if (mutableState.value.selectedNodeId != nodeId) scanSamples.clear()
        mutableState.update {
            it.copy(
                selectedNodeId = nodeId,
                capturedScanCount = 0,
                message = null,
                scanError = null,
            )
        }
    }

    fun captureSurveyScan() {
        val current = mutableState.value
        val nodeId = current.selectedNodeId ?: return
        if (current.isScanning) return
        viewModelScope.launch {
            mutableState.update { it.copy(isScanning = true, message = null, scanError = null) }
            try {
                val batch = scanProvider.scan()
                if (!batch.isFresh) {
                    mutableState.update {
                        it.copy(isScanning = false, message = WifiSurveyMessage.SCAN_THROTTLED)
                    }
                    return@launch
                }
                if (batch.accessPoints.isEmpty()) {
                    mutableState.update {
                        it.copy(isScanning = false, scanError = WifiSurveyScanError.NO_ACCESS_POINTS)
                    }
                    return@launch
                }

                scanSamples += batch.accessPoints
                if (scanSamples.size < SURVEY_SCAN_COUNT) {
                    mutableState.update {
                        it.copy(
                            isScanning = false,
                            capturedScanCount = scanSamples.size,
                            message = WifiSurveyMessage.SCAN_RECORDED,
                        )
                    }
                    return@launch
                }

                val fingerprint = WifiFingerprintAverager.average(nodeId, scanSamples)
                fingerprintStore.save(fingerprint)
                scanSamples.clear()
                refreshFingerprintCount()
                mutableState.update {
                    it.copy(
                        isScanning = false,
                        capturedScanCount = 0,
                        message = WifiSurveyMessage.FINGERPRINT_SAVED,
                        scanError = null,
                    )
                }
            } catch (error: WifiScanException) {
                mutableState.update {
                    it.copy(isScanning = false, scanError = error.reason.toSurveyScanError())
                }
            } catch (error: WifiFingerprintStorageException) {
                Log.e(TAG, "Could not save Wi-Fi survey: ${error.message}", error)
                mutableState.update {
                    it.copy(isScanning = false, storageError = WifiSurveyStorageError.STORAGE_FAILED)
                }
            } catch (error: WifiFingerprintFormatException) {
                Log.e(TAG, "Wi-Fi survey data could not be validated: ${error.message}", error)
                mutableState.update {
                    it.copy(isScanning = false, scanError = WifiSurveyScanError.INVALID_DATA)
                }
            } catch (error: IllegalArgumentException) {
                Log.e(TAG, "Wi-Fi survey data was invalid: ${error.message}", error)
                mutableState.update {
                    it.copy(isScanning = false, scanError = WifiSurveyScanError.NO_ACCESS_POINTS)
                }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    fun estimateCurrentPosition() {
        val current = mutableState.value
        val graph = current.graph ?: return
        if (current.isScanning) return
        viewModelScope.launch {
            mutableState.update {
                it.copy(isScanning = true, message = null, scanError = null, estimate = null)
            }
            try {
                val scan = scanProvider.scan()
                if (!scan.isFresh) {
                    mutableState.update {
                        it.copy(isScanning = false, message = WifiSurveyMessage.SCAN_THROTTLED)
                    }
                    return@launch
                }
                val fingerprints = fingerprintStore.getAll()
                val estimate = positionEstimator.estimate(graph, scan.accessPoints, fingerprints)
                estimate?.let(positioningEngine::correctWithWifi)
                mutableState.update {
                    it.copy(
                        isScanning = false,
                        estimate = estimate,
                        message = if (estimate == null) {
                            WifiSurveyMessage.ESTIMATE_UNAVAILABLE
                        } else {
                            WifiSurveyMessage.ESTIMATE_READY
                        },
                    )
                }
            } catch (error: WifiScanException) {
                mutableState.update {
                    it.copy(isScanning = false, scanError = error.reason.toSurveyScanError())
                }
            } catch (error: WifiFingerprintStorageException) {
                Log.e(TAG, "Could not read Wi-Fi fingerprints for estimation: ${error.message}", error)
                mutableState.update {
                    it.copy(isScanning = false, storageError = WifiSurveyStorageError.STORAGE_FAILED)
                }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    fun importJson(json: String) {
        viewModelScope.launch {
            try {
                fingerprintStore.importJson(json)
                refreshFingerprintCount()
                mutableState.update {
                    it.copy(
                        message = WifiSurveyMessage.IMPORT_COMPLETE,
                        storageError = null,
                    )
                }
            } catch (error: WifiFingerprintFormatException) {
                mutableState.update { it.copy(storageError = WifiSurveyStorageError.INVALID_IMPORT) }
            } catch (error: WifiFingerprintStorageException) {
                Log.e(TAG, "Could not import Wi-Fi fingerprints: ${error.message}", error)
                mutableState.update { it.copy(storageError = WifiSurveyStorageError.STORAGE_FAILED) }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    suspend fun exportJson(): String = fingerprintStore.exportJson()

    fun reportExportComplete(success: Boolean) {
        mutableState.update {
            it.copy(
                message = if (success) WifiSurveyMessage.EXPORT_COMPLETE else null,
                storageError = if (success) null else WifiSurveyStorageError.TRANSFER_FAILED,
            )
        }
    }

    fun reportImportFailure() {
        mutableState.update { it.copy(storageError = WifiSurveyStorageError.TRANSFER_FAILED) }
    }

    fun reportStorageFailure() {
        mutableState.update { it.copy(storageError = WifiSurveyStorageError.STORAGE_FAILED) }
    }

    private suspend fun refreshFingerprintCount() {
        val count = fingerprintStore.getAll().size
        mutableState.update { it.copy(fingerprintCount = count, storageError = null) }
    }

    private fun WifiScanException.Reason.toSurveyScanError(): WifiSurveyScanError = when (this) {
        WifiScanException.Reason.PERMISSION_REQUIRED -> WifiSurveyScanError.PERMISSION_REQUIRED
        WifiScanException.Reason.WIFI_DISABLED -> WifiSurveyScanError.WIFI_DISABLED
        WifiScanException.Reason.LOCATION_DISABLED -> WifiSurveyScanError.LOCATION_DISABLED
        WifiScanException.Reason.NO_ACCESS_POINTS -> WifiSurveyScanError.NO_ACCESS_POINTS
        WifiScanException.Reason.SCAN_TIMEOUT -> WifiSurveyScanError.SCAN_TIMEOUT
        WifiScanException.Reason.SCAN_FAILED -> WifiSurveyScanError.SCAN_FAILED
    }

    private companion object {
        const val TAG = "WifiSurveyViewModel"
        const val SURVEY_SCAN_COUNT = 3
        val ANCHOR_NODE_IDS = setOf(
            "J01", "J02", "J05", "J08", "J12", "J15", "J17", "J20", "J23", "J26",
        )
    }
}

/** Data shown by the hidden Wi-Fi survey and position-test screen. */
data class WifiSurveyUiState(
    val graph: VenueGraph? = null,
    val isLoading: Boolean = true,
    val graphError: WifiSurveyGraphError? = null,
    val selectedNodeId: String? = null,
    val capturedScanCount: Int = 0,
    val surveyScanGoal: Int = SURVEY_SCAN_COUNT,
    val isScanning: Boolean = false,
    val fingerprintCount: Int = 0,
    val message: WifiSurveyMessage? = null,
    val scanError: WifiSurveyScanError? = null,
    val storageError: WifiSurveyStorageError? = null,
    val estimate: WifiPositionEstimate? = null,
)

enum class WifiSurveyGraphError {
    LOAD_FAILED,
}

enum class WifiSurveyScanError {
    PERMISSION_REQUIRED,
    WIFI_DISABLED,
    LOCATION_DISABLED,
    NO_ACCESS_POINTS,
    SCAN_TIMEOUT,
    SCAN_FAILED,
    INVALID_DATA,
}

enum class WifiSurveyStorageError {
    STORAGE_FAILED,
    INVALID_IMPORT,
    TRANSFER_FAILED,
}

enum class WifiSurveyMessage {
    SCAN_RECORDED,
    SCAN_THROTTLED,
    FINGERPRINT_SAVED,
    ESTIMATE_READY,
    ESTIMATE_UNAVAILABLE,
    IMPORT_COMPLETE,
    EXPORT_COMPLETE,
}

private const val SURVEY_SCAN_COUNT = 3
